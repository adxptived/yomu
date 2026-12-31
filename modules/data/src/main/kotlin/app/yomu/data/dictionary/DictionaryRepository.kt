package app.yomu.data.dictionary

import app.yomu.source.boundedText
import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import app.yomu.core.common.AppError
import app.yomu.core.common.Files
import app.yomu.core.database.DictionaryEntity
import app.yomu.core.database.DictionaryEntryEntity
import app.yomu.core.database.YomuDatabase
import app.yomu.core.datastore.AppSettings
import app.yomu.core.network.NetworkMonitor
import app.yomu.data.importing.ImportBudget
import app.yomu.data.importing.ImportLimits
import app.yomu.data.importing.copyToBudgeted
import app.yomu.domain.model.DictEntry
import app.yomu.domain.model.DictFormat
import app.yomu.domain.model.DictionaryInfo
import app.yomu.domain.model.LookupResult
import app.yomu.domain.text.JapaneseDeinflector
import app.yomu.domain.text.Lemmatizer
import app.yomu.domain.text.TextTools
import app.yomu.source.await
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.jsoup.Jsoup
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class DictImportProgress(val name: String, val entries: Int, val done: Boolean = false)

sealed interface DictImportResult {
    val name: String

    data class Imported(override val name: String, val entries: Int) : DictImportResult
    data class Failed(override val name: String, val error: AppError) : DictImportResult
}

class DictionaryRepository(
    private val context: Context,
    private val db: YomuDatabase,
    private val settings: AppSettings,
    private val monitor: NetworkMonitor,
    private val client: () -> OkHttpClient,
    /** Budgets for the picked archives; a test can pass a tiny one to exercise the refusal paths. */
    private val importLimits: ImportLimits = ImportLimits(),
) {
    private val dao = db.dictionaries()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val _importProgress = MutableStateFlow<DictImportProgress?>(null)
    val importProgress: StateFlow<DictImportProgress?> = _importProgress

    fun observeDictionaries(): Flow<List<DictionaryInfo>> = dao.observe().map { l ->
        l.map { DictionaryInfo(it.id, it.name, runCatching { DictFormat.valueOf(it.format) }.getOrDefault(DictFormat.STARDICT), it.sourceLang, it.targetLang, it.entryCount, it.enabled, it.sortOrder) }
    }

    fun observeHistory(): Flow<List<String>> = dao.observeHistory().map { l -> l.map { it.query } }
    suspend fun clearHistory() = dao.clearHistory()
    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun reorder(ids: List<Long>) = db.withTransaction { ids.forEachIndexed { i, id -> dao.setOrder(id, i) } }

    /** Imports dictionaries and returns the count, or throws the first failure. */
    suspend fun import(uris: List<Uri>): Int {
        val results = importReport(uris)
        results.filterIsInstance<DictImportResult.Failed>().firstOrNull()?.let { throw it.error }
        return results.size
    }

    /** Stages the selection, then reports the outcome of each dictionary in it. */
    suspend fun importReport(uris: List<Uri>): List<DictImportResult> = withContext(Dispatchers.IO) {
        val work = File(context.cacheDir, "dict_import_${System.nanoTime()}").also { it.mkdirs() }
        val budget = ImportBudget(importLimits)
        val looseNames = HashSet<String>()
        try {
            uris.forEachIndexed { index, uri ->
                val name = Files.sanitize(Files.displayName(context, uri) ?: "dict")
                // Loose StarDict parts need to share a directory. Each archive keeps a separate extraction root.
                val looseStarDict = STAR_DICT_SUFFIXES.any { name.endsWith(it, ignoreCase = true) }
                if (looseStarDict && !looseNames.add(pathKey(name))) duplicateEntry(name)
                val into = File(work, if (looseStarDict) "stardict" else "$index-$name").apply { mkdirs() }
                Files.open(context, uri).use { input -> unpack(input, name, into, budget) }
            }
            val importers = DictionaryDetector.find(work, budget)
            if (importers.isEmpty()) throw AppError.UnsupportedFormat("dictionary")
            importers.map { importer ->
                var name = importer.sourceName
                try {
                    val header = importer.header
                    name = header.name
                    DictImportResult.Imported(name, importOne(importer, header))
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    DictImportResult.Failed(name, AppError.from(e))
                }
            }
        } finally {
            work.deleteRecursively()
            _importProgress.value = null
        }
    }

    private fun unpack(input: InputStream, name: String, dir: File, budget: ImportBudget) {
        val lower = name.lowercase()
        when {
            lower.endsWith(".zip") -> ZipInputStream(input.buffered()).use { zip ->
                val names = HashSet<String>()
                while (true) {
                    val e = zip.nextEntry ?: break
                    budget.nextEntry()
                    if (e.isDirectory) {
                        if (zip.read() >= 0) throw AppError.CorruptedFile("ZIP directory contains file data")
                    } else {
                        writeArchiveEntry(zip, dir, e.name, names, budget)
                    }
                }
            }
            lower.endsWith(".tar.gz") || lower.endsWith(".tgz") -> untar(GZIPInputStream(input.buffered()), dir, budget)
            lower.endsWith(".tar.bz2") || lower.endsWith(".tbz2") -> untar(BZip2CompressorInputStream(input.buffered()), dir, budget)
            lower.endsWith(".tar.xz") -> untar(XZCompressorInputStream(input.buffered()), dir, budget)
            lower.endsWith(".tar") -> untar(input, dir, budget)
            else -> {
                budget.nextEntry()
                val out = safeEntry(dir, name)
                if (!out.createNewFile()) duplicateEntry(name)
                out.outputStream().use { input.copyToBudgeted(it, budget) }
            }
        }
    }

    private fun untar(input: InputStream, dir: File, budget: ImportBudget) {
        TarArchiveInputStream(input).use { tar ->
            val names = HashSet<String>()
            while (true) {
                val e = tar.nextEntry ?: break
                budget.nextEntry()
                if (e.isDirectory) {
                    if (e.size != 0L) throw AppError.CorruptedFile("TAR directory contains file data")
                } else {
                    if (!e.isFile || e.isLink || e.isSymbolicLink || !tar.canReadEntryData(e)) {
                        throw AppError.CorruptedFile("Unsupported TAR dictionary entry")
                    }
                    writeArchiveEntry(tar, dir, e.name, names, budget)
                }
            }
        }
    }

    private fun writeArchiveEntry(input: InputStream, dir: File, name: String, names: MutableSet<String>, budget: ImportBudget) {
        val out = safeEntry(dir, name)
        val key = pathKey(out.relativeTo(dir.canonicalFile).invariantSeparatorsPath)
        if (!names.add(key)) duplicateEntry(name)
        out.parentFile?.mkdirs()
        if (!out.createNewFile()) duplicateEntry(name)
        out.outputStream().use { input.copyToBudgeted(it, budget) }
    }

    private fun pathKey(name: String): String = Normalizer.normalize(name, Normalizer.Form.NFC).lowercase()

    private fun duplicateEntry(name: String): Nothing = throw AppError.CorruptedFile("Duplicate dictionary part: $name")

    /**
     * The entry path inside [dir], with the archive's folders kept and every segment sanitized. A path that would
     * escape the working directory (a `..` segment, an absolute path) is refused.
     */
    private fun safeEntry(dir: File, name: String): File {
        val segments = name.split('/', '\\')
        if (name.startsWith('/') || name.startsWith('\\') || name.getOrNull(1) == ':' || ".." in segments) {
            throw AppError.CorruptedFile("Unsafe path in the dictionary archive")
        }
        val root = dir.canonicalFile
        var out = root
        for (segment in segments) {
            if (segment.isEmpty() || segment == ".") continue
            out = File(out, Files.sanitize(segment))
        }
        val canonical = out.canonicalFile
        if (canonical == root || !canonical.toPath().startsWith(root.toPath())) throw IOException("Unsafe path in the archive: $name")
        return canonical
    }

    private suspend fun importOne(importer: DictImporter, h: DictHeader): Int {
        val id = dao.insert(
            DictionaryEntity(
                name = h.name, format = h.format.name, sourceLang = h.sourceLang, targetLang = h.targetLang,
                entryCount = 0, enabled = false, sortOrder = (System.currentTimeMillis() / 1000 % 100000).toInt(), importedAt = System.currentTimeMillis(),
            ),
        )
        val batch = ArrayList<DictionaryEntryEntity>(BATCH)
        var count = 0
        try {
            val pending = mutableListOf<List<DictionaryEntryEntity>>()
            importer.read { raw ->
                if (raw.headword.isBlank() || raw.definitions.isEmpty()) return@read
                batch += raw.toEntity(id)
                count++
                if (batch.size >= BATCH) {
                    pending += batch.toList()
                    batch.clear()
                }
                if (pending.size >= 4) {
                    val chunk = pending.toList()
                    pending.clear()
                    db.withTransaction { chunk.forEach { dao.insertEntries(it) } }
                    _importProgress.value = DictImportProgress(h.name, count)
                }
            }
            if (count == 0) throw AppError.CorruptedFile("Dictionary contains no usable entries")
            if (batch.isNotEmpty()) pending += batch.toList()
            db.withTransaction { pending.forEach { dao.insertEntries(it) } }
            dao.finishImport(id, count)
            _importProgress.value = DictImportProgress(h.name, count, done = true)
            return count
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Cancelled (the screen was left): the half-imported dictionary must not stay in the list.
            withContext(NonCancellable) { dao.delete(id) }
            throw e
        } catch (e: Throwable) {
            withContext(NonCancellable) { dao.delete(id) }
            throw (e as? AppError ?: AppError.CorruptedFile(e.message, e))
        }
    }

    /**
     * Removes dictionaries left half-imported by a killed process. When [cutoffMs] is supplied (e.g. cold-start
     * process start time), imports started in the current process are never touched (E1).
     */
    suspend fun removeUnfinished(cutoffMs: Long? = null) = withContext(Dispatchers.IO) {
        if (cutoffMs == null) dao.deleteUnfinished() else dao.deleteUnfinishedBefore(cutoffMs)
    }

    suspend fun suggest(prefix: String): List<String> = if (prefix.isBlank()) emptyList() else dao.suggest(Lemmatizer.normalize(prefix))

    /**
     * Looks a word up in the enabled offline dictionaries, using lemmatisation and Japanese deinflection.
     * Falls back to online dictionaries when allowed.
     */
    suspend fun lookup(query: String, lang: String? = null, allowOnline: Boolean = true, record: Boolean = true): LookupResult = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext LookupResult(query, null, emptyList())
        // Incognito: a looked-up word must not become a permanent search history entry.
        if (record && !settings.incognito.get()) dao.addHistory(q, System.currentTimeMillis())
        val effectiveLang = lang?.takeIf { it.isNotBlank() } ?: settings.dictionaryLang.get().takeIf { it.isNotBlank() }
        val japanese = q.any { TextTools.isCjk(it) }
        val offline = if (japanese) lookupJapanese(q) else lookupWord(q, effectiveLang)
        if (offline != null) return@withContext offline
        if (allowOnline && !settings.incognito.get() && settings.onlineDictionary.get() && monitor.isOnline) {
            runCatching { online(q, effectiveLang ?: Lemmatizer.guessLang(q)) }.getOrNull()?.let { return@withContext it }
        }
        LookupResult(q, null, emptyList())
    }

    private suspend fun lookupWord(q: String, lang: String?): LookupResult? {
        val candidates = Lemmatizer.candidates(q, lang)
        if (candidates.isEmpty()) return null
        val rows = dao.lookup(candidates)
        if (rows.isEmpty()) return null
        val names = dao.enabled().associate { it.id to it.name }
        val sorted = rows.sortedBy { r -> candidates.indexOf(r.normalized).let { if (it < 0) 99 else it } }
        return LookupResult(q, sorted.first().headword, sorted.map { it.toEntry(names[it.dictId].orEmpty()) }.distinct())
    }

    /** Longest-prefix lookup for Japanese text starting at the tapped character. */
    private suspend fun lookupJapanese(text: String): LookupResult? {
        val names = dao.enabled().associate { it.id to it.name }
        for (prefix in JapaneseDeinflector.prefixes(text)) {
            val candidates = (listOf(prefix) + JapaneseDeinflector.deinflect(prefix)).distinct()
            val rows = dao.lookup(candidates)
            if (rows.isNotEmpty()) return LookupResult(text, prefix, rows.map { it.toEntry(names[it.dictId].orEmpty()) }.distinct())
        }
        return null
    }

    private fun DictionaryEntryEntity.toEntry(dict: String): DictEntry {
        val defs = body.substringBefore(RawEntry.SEP_EX).split(RawEntry.SEP_DEF).filter { it.isNotBlank() }
        val ex = if (RawEntry.SEP_EX in body) body.substringAfter(RawEntry.SEP_EX).split(RawEntry.SEP_DEF).filter { it.isNotBlank() } else emptyList()
        return DictEntry(headword, reading, pos, ipa, defs, ex, dict)
    }

    private data class CachedOnlineLookup(val result: LookupResult?, val storedAtMs: Long)
    private val onlineCache = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedOnlineLookup>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedOnlineLookup>?): Boolean =
                size > MAX_ONLINE_CACHE_ENTRIES
        },
    )

    private fun onlineCacheFile(key: String): java.io.File {
        val dir = java.io.File(context.cacheDir, "dict-online").apply { mkdirs() }
        val hash = java.security.MessageDigest.getInstance("SHA-1").digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return java.io.File(dir, "$hash.json")
    }

    private fun readDiskOnlineCache(key: String, now: Long): CachedOnlineLookup? = runCatching {
        val f = onlineCacheFile(key)
        if (!f.isFile) return null
        val root = json.parseToJsonElement(f.readText()).jsonObject
        val storedAt = root["storedAt"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: return null
        val miss = root["miss"]?.jsonPrimitive?.contentOrNull == "true"
        val ttl = if (miss) ONLINE_NEGATIVE_TTL_MS else ONLINE_CACHE_TTL_MS
        if (now - storedAt >= ttl) {
            f.delete()
            return null
        }
        if (miss) return CachedOnlineLookup(null, storedAt)
        val head = root["headword"]?.jsonPrimitive?.contentOrNull
        val query = root["query"]?.jsonPrimitive?.contentOrNull ?: ""
        val entries = (root["entries"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            DictEntry(
                headword = o["headword"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                partOfSpeech = o["pos"]?.jsonPrimitive?.contentOrNull,
                ipa = o["ipa"]?.jsonPrimitive?.contentOrNull,
                definitions = (o["defs"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                examples = (o["ex"] as? JsonArray).orEmpty().mapNotNull { it.jsonPrimitive.contentOrNull },
                dictionary = o["dict"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            )
        }
        CachedOnlineLookup(LookupResult(query, head, entries, online = true), storedAt)
    }.getOrNull()

    private fun writeDiskOnlineCache(key: String, result: LookupResult?, now: Long) = runCatching {
        val f = onlineCacheFile(key)
        val payload = kotlinx.serialization.json.buildJsonObject {
            put("storedAt", kotlinx.serialization.json.JsonPrimitive(now))
            put("miss", kotlinx.serialization.json.JsonPrimitive(result == null))
            if (result != null) {
                put("query", kotlinx.serialization.json.JsonPrimitive(result.query))
                result.matched?.let { put("headword", kotlinx.serialization.json.JsonPrimitive(it)) }
                put("entries", kotlinx.serialization.json.buildJsonArray {
                    result.entries.forEach { e ->
                        add(kotlinx.serialization.json.buildJsonObject {
                            put("headword", kotlinx.serialization.json.JsonPrimitive(e.headword))
                            e.partOfSpeech?.let { put("pos", kotlinx.serialization.json.JsonPrimitive(it)) }
                            e.ipa?.let { put("ipa", kotlinx.serialization.json.JsonPrimitive(it)) }
                            put("dict", kotlinx.serialization.json.JsonPrimitive(e.dictionary))
                            put("defs", kotlinx.serialization.json.buildJsonArray { e.definitions.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                            put("ex", kotlinx.serialization.json.buildJsonArray { e.examples.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } })
                        })
                    }
                })
            }
        }.toString()
        f.writeText(payload)
    }

    private suspend fun online(word: String, lang: String): LookupResult? {
        val w = word.trim().lowercase()
        val key = "$lang|$w"
        val now = System.currentTimeMillis()
        onlineCache[key]?.let { cached ->
            val ttl = if (cached.result == null) ONLINE_NEGATIVE_TTL_MS else ONLINE_CACHE_TTL_MS
            if (now - cached.storedAtMs < ttl) return cached.result
            onlineCache.remove(key)
        }
        readDiskOnlineCache(key, now)?.let { cached ->
            onlineCache[key] = cached
            return cached.result
        }
        val found = (if (lang == "en") freeDictionary(w) else null) ?: wiktionary(w, lang)
        onlineCache[key] = CachedOnlineLookup(found, now)
        writeDiskOnlineCache(key, found, now)
        return found
    }

    private suspend fun freeDictionary(word: String): LookupResult? {
        val url = "https://api.dictionaryapi.dev/api/v2/entries/en/".toHttpUrl().newBuilder().addPathSegment(word).build()
        val response = client().newCall(Request.Builder().url(url).build()).await()
        response.use { r ->
            if (!r.isSuccessful) return null
            val root = json.parseToJsonElement(r.body.boundedText()) as? JsonArray ?: return null
            val entries = root.flatMap { el ->
                val o = el.jsonObject
                val head = o["word"]?.jsonPrimitive?.contentOrNull ?: word
                val ipa = o["phonetic"]?.jsonPrimitive?.contentOrNull
                    ?: (o["phonetics"] as? JsonArray)?.firstNotNullOfOrNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
                (o["meanings"] as? JsonArray).orEmpty().map { m ->
                    val mo = m.jsonObject
                    val defs = mo["definitions"]?.jsonArray.orEmpty().map { it.jsonObject }
                    DictEntry(
                        headword = head,
                        partOfSpeech = mo["partOfSpeech"]?.jsonPrimitive?.contentOrNull,
                        ipa = ipa,
                        definitions = defs.mapNotNull { it["definition"]?.jsonPrimitive?.contentOrNull }.take(8),
                        examples = defs.mapNotNull { it["example"]?.jsonPrimitive?.contentOrNull }.take(4),
                        dictionary = "Free Dictionary",
                    )
                }
            }
            return if (entries.isEmpty()) null else LookupResult(word, word, entries, online = true)
        }
    }

    private suspend fun wiktionary(word: String, lang: String): LookupResult? {
        val url = "https://en.wiktionary.org/api/rest_v1/page/definition/".toHttpUrl().newBuilder().addPathSegment(word).build()
        val response = client().newCall(Request.Builder().url(url).header("Accept", "application/json").build()).await()
        response.use { r ->
            if (!r.isSuccessful) return null
            val root = json.parseToJsonElement(r.body.boundedText()).jsonObject
            val list = (root[lang] ?: root.values.firstOrNull()) as? JsonArray ?: return null
            val entries = list.map { el ->
                val o = el.jsonObject
                val defs = o["definitions"]?.jsonArray.orEmpty().map { it.jsonObject }
                DictEntry(
                    headword = word,
                    partOfSpeech = o["partOfSpeech"]?.jsonPrimitive?.contentOrNull,
                    definitions = defs.mapNotNull { d -> d["definition"]?.jsonPrimitive?.contentOrNull?.let { Jsoup.parse(it).text() } }.filter { it.isNotBlank() }.take(8),
                    examples = defs.flatMap { d -> (d["examples"] as? JsonArray).orEmpty().mapNotNull { e -> e.jsonPrimitive.contentOrNull?.let { Jsoup.parse(it).text() } } }.take(4),
                    dictionary = "Wiktionary",
                )
            }.filter { it.definitions.isNotEmpty() }
            return if (entries.isEmpty()) null else LookupResult(word, word, entries, online = true)
        }
    }

    companion object {
        const val BATCH = 2000
        private val STAR_DICT_SUFFIXES = listOf(".ifo", ".idx", ".idx.gz", ".dict", ".dict.dz", ".dict.gz")
        private const val MAX_ONLINE_CACHE_ENTRIES = 256
        private const val ONLINE_CACHE_TTL_MS = 30L * 24 * 60 * 60 * 1000
        private const val ONLINE_NEGATIVE_TTL_MS = 24L * 60 * 60 * 1000
    }
}
