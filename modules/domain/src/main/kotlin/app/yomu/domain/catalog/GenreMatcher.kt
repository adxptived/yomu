package app.yomu.domain.catalog

/** Thematic grouping for canonical catalog genres. */
enum class CanonicalGenreGroup { CORE, THEMES, AUDIENCE }

/** Bilingual canonical genre definition used for cross-source genre filtering and matching. */
data class CanonicalGenre(
    val key: String,
    val en: String,
    val ru: String,
    val aliases: List<String>,
)

/**
 * Pure JVM bilingual (EN/RU) genre catalog and matcher.
 *
 * Bridges source-specific filter labels and item genre strings (e.g. "Sci-Fi", "Science Fiction",
 * "Научная фантастика", "Фантастика") through normalized canonical aliases.
 */
object GenreMatcher {
    // Keep saved tag sets backwards compatible. Only negative selections carry a prefix.
    const val EXCLUDE = "− "
    fun isExcluded(key: String) = key.startsWith(EXCLUDE)
    fun tagName(key: String) = key.removePrefix(EXCLUDE)

    private val WHITESPACE = Regex("\\s+")
    private val COMPOUND_SPLIT = Regex("""(?:\s*--\s*|\s+-\s+|\s*:\s+|\s*[—–;,/|]\s*|\s*&\s*|\s+and\s+|\s+и\s+)""", RegexOption.IGNORE_CASE)
    private val TRAILING_NOISE_SUFFIX = Regex(
        """\s+(?:fiction|stories|tales|literature|novels?|books?|aspects?|readings?|themes?|genre)$""",
        RegexOption.IGNORE_CASE,
    )
    private val LCSH_NOISE_PATTERN = Regex(
        """\((?:fictitious character|imaginary place|manhwa|manhua|manga)\b|history and criticism|early works to \d+""",
        RegexOption.IGNORE_CASE,
    )

    val NON_MEANINGFUL_TAGS = setOf(
        "none", "unknown", "без жанра", "нет жанра", "no genre", "n/a", "-", "—",
        "manga", "novel", "book", "audio", "манга", "новелла", "книга", "аудио",
        "en", "ru", "ja", "ko", "zh", "all", "multi", "general", "misc", "other",
        "english", "russian", "german", "french", "spanish", "japanese", "korean", "chinese",
        "literature", "fiction", "ongoing", "completed", "hiatus", "cancelled", "canceled", "cancelado",
        "webtoon", "manhwa", "manhua", "oneshot", "one shot",
    )

    val CANONICAL_GENRES: List<CanonicalGenre> = listOf(
        CanonicalGenre("action", "Action", "Экшен", listOf("action", "экшен", "экшн", "боевик", "action fiction", "action adventure", "accion", "acción", "acao", "ação")),
        CanonicalGenre("adventure", "Adventure", "Приключения", listOf("adventure", "adventures", "приключения", "adventure stories", "adventure fiction", "aventura", "aventuras", "abenteuer", "aventure", "aventures")),
        CanonicalGenre("comedy", "Comedy", "Комедия", listOf("comedy", "комедия", "юмор", "humor", "humour", "humorous", "humorous stories", "humorous fiction", "юмористическое", "comedia", "comédie", "komödie", "komodie")),
        CanonicalGenre("drama", "Drama", "Драма", listOf("drama", "драма", "dramatic", "dramatic readings", "drame")),
        CanonicalGenre("fantasy", "Fantasy", "Фэнтези", listOf("fantasy", "фэнтези", "fantasy fiction", "fantasia", "fantasía", "fantastique", "fantasie")),
        CanonicalGenre("horror", "Horror", "Ужасы", listOf("horror", "ужасы", "хоррор", "horror tales", "horror fiction", "ghost stories", "ghosts", "terror", "horreur")),
        CanonicalGenre(
            "isekai",
            "Isekai",
            "Исекай",
            listOf("isekai", "исекай", "попаданцы", "другой мир", "reincarnation", "перерождение", "transported to another world"),
        ),
        CanonicalGenre("mystery", "Mystery", "Мистика", listOf("mystery", "мистика", "загадка", "тайна", "mystery fiction", "mystery stories", "misterio", "mystère", "mystere")),
        CanonicalGenre("psychological", "Psychological", "Психология", listOf("psychological", "психология", "психологическое", "психологический", "psychological aspects", "psychological fiction", "psicológico", "psicologico", "psychologique", "psychologisch")),
        CanonicalGenre("romance", "Romance", "Романтика", listOf("romance", "романтика", "любовь", "love stories", "romantic", "любовный роман", "romántico", "romantico", "romantik")),
        CanonicalGenre(
            "sci_fi",
            "Sci-Fi",
            "Фантастика",
            listOf("sci-fi", "scifi", "sci fi", "science fiction", "science-fiction", "science fiction stories", "фантастика", "научная фантастика", "нф", "ciencia ficción", "ciencia ficcion", "ficção científica"),
        ),
        CanonicalGenre("slice_of_life", "Slice of Life", "Повседневность", listOf("slice of life", "slice-of-life", "повседневность", "recuentos de la vida", "tranche de vie")),
        CanonicalGenre("sports", "Sports", "Спорт", listOf("sports", "sport", "спорт", "deportes")),
        CanonicalGenre("supernatural", "Supernatural", "Сверхъестественное", listOf("supernatural", "сверхъестественное", "supernatural fiction", "paranormal", "sobrenatural", "surnaturel")),
        CanonicalGenre("thriller", "Thriller", "Триллер", listOf("thriller", "триллер", "suspense", "саспенс")),
        CanonicalGenre("tragedy", "Tragedy", "Трагедия", listOf("tragedy", "трагедия", "tragedia", "tragédie")),
        CanonicalGenre("historical", "Historical", "История", listOf("historical", "history", "история", "исторический", "историческое", "historical fiction", "историческая проза", "histórico", "historico", "historique", "historisch")),
        CanonicalGenre(
            "martial_arts",
            "Martial Arts",
            "Боевые искусства",
            listOf("martial arts", "martial-arts", "боевые искусства", "wuxia", "xianxia", "уся", "сянься"),
        ),
        CanonicalGenre("school_life", "School Life", "Школа", listOf("school life", "school-life", "school", "школа", "школьная жизнь")),
        CanonicalGenre("shounen", "Shounen", "Сёнен", listOf("shounen", "shonen", "сёнен", "сенен")),
        CanonicalGenre("seinen", "Seinen", "Сэйнэн", listOf("seinen", "сэйнэн", "сейнен")),
        CanonicalGenre("shoujo", "Shoujo", "Сёдзё", listOf("shoujo", "shojo", "сёдзё", "седзе")),
        CanonicalGenre("josei", "Josei", "Дзёсэй", listOf("josei", "дзёсэй", "дзесэй")),
        CanonicalGenre("mecha", "Mecha", "Меха", listOf("mecha", "меха")),
        CanonicalGenre("magic", "Magic", "Магия", listOf("magic", "магия", "witchcraft", "wizards")),
        CanonicalGenre("detective", "Detective", "Детектив", listOf("detective", "детектив", "detective fiction", "detective stories", "расследование")),
        CanonicalGenre("crime", "Crime", "Криминал", listOf("crime", "криминал", "crime fiction", "murder", "убийство", "преступление", "мафия", "mafia")),
        CanonicalGenre("classics", "Classics", "Классика", listOf("classics", "classic", "классика", "classic literature", "классическая литература")),
        CanonicalGenre("biography", "Biography", "Биография", listOf("biography", "autobiography", "memoir", "memoirs", "биография", "автобиография", "мемуары")),
        CanonicalGenre("philosophy", "Philosophy", "Философия", listOf("philosophy", "философия", "philosophical", "философское")),
        CanonicalGenre("poetry", "Poetry", "Поэзия", listOf("poetry", "poems", "verse", "поэзия", "стихи")),
        CanonicalGenre("cyberpunk", "Cyberpunk", "Киберпанк", listOf("cyberpunk", "киберпанк")),
        CanonicalGenre("dystopia", "Dystopia", "Антиутопия", listOf("dystopia", "dystopian", "антиутопия")),
        CanonicalGenre("post_apocalyptic", "Post-Apocalyptic", "Постапокалипсис", listOf("post-apocalyptic", "post apocalyptic", "apocalypse", "постапокалипсис", "апокалипсис")),
        CanonicalGenre("litrpg", "LitRPG", "ЛитРПГ", listOf("litrpg", "lit rpg", "литрипг", "литрпг", "gamelit", "game elements", "system", "система", "игровые элементы")),
        CanonicalGenre("cultivation", "Cultivation", "Культивация", listOf("cultivation", "культивация", "xuanhuan", "сюаньхуань", "immortality")),
        CanonicalGenre("dark_fantasy", "Dark Fantasy", "Тёмное фэнтези", listOf("dark fantasy", "темное фэнтези", "тёмное фэнтези")),
        CanonicalGenre("urban_fantasy", "Urban Fantasy", "Городское фэнтези", listOf("urban fantasy", "городское фэнтези")),
        CanonicalGenre("military", "Military", "Военное", listOf("military", "war", "war stories", "военное", "война")),
        CanonicalGenre("music", "Music", "Музыка", listOf("music", "musical", "музыка")),
        CanonicalGenre("vampires", "Vampires", "Вампиры", listOf("vampires", "vampire", "вампиры")),
        CanonicalGenre("demons", "Demons", "Демоны", listOf("demons", "demon", "демоны")),
        CanonicalGenre("mythology", "Mythology", "Мифология", listOf("mythology", "myths", "folklore", "мифология", "фольклор")),
        CanonicalGenre("harem", "Harem", "Гарем", listOf("harem", "гарем")),
        CanonicalGenre("satire", "Satire", "Сатира", listOf("satire", "satirical", "сатира")),
        CanonicalGenre("young_adult", "Young Adult", "Подростковое", listOf("young adult", "ya", "teen", "подростковое", "молодежное")),
        CanonicalGenre("children", "Children's", "Детское", listOf("children", "children's", "childrens", "children's fiction", "juvenile", "juvenile fiction", "juvenile literature", "детское", "детская литература", "сказки", "fairy tales")),
        CanonicalGenre("science", "Science", "Наука", listOf("science", "наука", "popular science", "научпоп")),
        CanonicalGenre("short_stories", "Short Stories", "Рассказы", listOf("short stories", "anthology", "рассказы", "новеллы", "сборник рассказов")),
        CanonicalGenre("non_fiction", "Non-Fiction", "Нон-фикшн", listOf("non-fiction", "nonfiction", "non fiction", "нон-фикшн", "документальная литература")),
        CanonicalGenre(
            "boys_love",
            "Boys' Love",
            "Яой",
            listOf(
                "boys' love",
                "boys love",
                "boy's love",
                "boy love",
                "bl",
                "yaoi",
                "shounen ai",
                "shounen-ai",
                "яой",
                "сёнэн-ай",
                "сёнэн ай",
                "сенен ай",
            ),
        ),
        CanonicalGenre(
            "girls_love",
            "Girls' Love",
            "Юри",
            listOf(
                "girls' love",
                "girls love",
                "girl's love",
                "girl love",
                "gl",
                "yuri",
                "shoujo ai",
                "shoujo-ai",
                "юри",
                "сёдзё-ай",
                "сёдзё ай",
                "седзе ай",
            ),
        ),
    )

    private val CORE_GENRE_KEYS = setOf(
        "action",
        "adventure",
        "comedy",
        "drama",
        "fantasy",
        "isekai",
        "romance",
        "sci_fi",
        "mystery",
        "detective",
        "thriller",
        "horror",
        "historical",
        "classics",
        "crime",
        "non_fiction",
    )

    private val AUDIENCE_GENRE_KEYS = setOf(
        "shounen",
        "seinen",
        "shoujo",
        "josei",
        "boys_love",
        "girls_love",
        "young_adult",
        "children",
    )

    fun groupOf(genreKey: String): CanonicalGenreGroup {
        val canonicalKey = findGenre(genreKey)?.key ?: genreKey.trim().lowercase()
        return when (canonicalKey) {
            in CORE_GENRE_KEYS -> CanonicalGenreGroup.CORE
            in AUDIENCE_GENRE_KEYS -> CanonicalGenreGroup.AUDIENCE
            else -> CanonicalGenreGroup.THEMES
        }
    }

    private val genresByKey: Map<String, CanonicalGenre> = CANONICAL_GENRES.associateBy { it.key.lowercase() }

    private val normalizedAliasesByKey: Map<String, Set<String>> = CANONICAL_GENRES.associate { genre ->
        val set = buildSet {
            add(normalize(genre.key))
            add(normalize(genre.en))
            add(normalize(genre.ru))
            genre.aliases.forEach { add(normalize(it)) }
        }
        genre.key to set
    }

    private val genresByAlias = buildMap<String, CanonicalGenre> {
        for (genre in CANONICAL_GENRES) {
            for (alias in normalizedAliasesByKey.getValue(genre.key)) putIfAbsent(alias, genre)
        }
    }

    fun findGenre(keyOrAlias: String): CanonicalGenre? {
        val raw = keyOrAlias.trim()
        if (raw.isEmpty()) return null
        genresByKey[raw.lowercase()]?.let { return it }
        val norm = normalize(raw)
        if (norm.isEmpty()) return null
        genresByAlias[norm]?.let { return it }
        val stripped = TRAILING_NOISE_SUFFIX.replace(norm, "").trim()
        if (stripped.isNotEmpty() && stripped != norm) {
            genresByAlias[stripped]?.let { return it }
        }
        return null
    }

    /**
     * Splits compound source tags/subjects (e.g. Gutenberg `"Crime -- Psychological aspects -- Fiction"`,
     * LibriVox `"Crime & Mystery Fiction"`, Google Books `"Fiction / Mystery & Detective / General"`,
     * MangaDex/RanobeLib `"Экшен, Фэнтези"`) into clean atomic tokens while preserving exact canonical phrases.
     */
    fun splitRawTag(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (findGenre(trimmed) != null) return listOf(trimmed)
        val parts = COMPOUND_SPLIT.split(trimmed)
            .map { it.trim().trim('(', ')', '[', ']', '.') }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return emptyList()
        val result = ArrayList<String>(parts.size)
        for (part in parts) {
            val norm = normalize(part)
            if (norm.isEmpty() || norm in NON_MEANINGFUL_TAGS) continue
            if (findGenre(part) == null && LCSH_NOISE_PATTERN.containsMatchIn(part)) continue
            // Drop standalone generic "fiction" when compound subject has specific genres alongside it.
            if (norm == "fiction" && parts.size > 1) continue
            val stripped = TRAILING_NOISE_SUFFIX.replace(part, "").trim()
            if (stripped.isNotEmpty() && findGenre(part) == null && findGenre(stripped) != null) {
                result.add(stripped)
            } else {
                result.add(part)
            }
        }
        return result.ifEmpty {
            val norm = normalize(trimmed)
            if (norm.isNotEmpty() && norm !in NON_MEANINGFUL_TAGS && norm != "fiction" && !LCSH_NOISE_PATTERN.containsMatchIn(trimmed)) {
                listOf(trimmed)
            } else {
                emptyList()
            }
        }
    }

    /** Expands and canonicalizes a list of raw source genre strings into deduplicated canonical/normalized keys. */
    fun extractCanonicalKeys(rawGenres: Collection<String>): List<String> {
        if (rawGenres.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        for (raw in rawGenres) {
            for (part in splitRawTag(raw)) {
                val key = findGenre(part)?.key ?: normalize(part)
                if (key.isNotEmpty() && key !in NON_MEANINGFUL_TAGS) out.add(key)
            }
        }
        return out.toList()
    }

    fun displayName(key: String, russian: Boolean): String {
        if (isExcluded(key)) return EXCLUDE + displayName(tagName(key), russian)
        val genre = findGenre(key)
        if (genre != null) return if (russian) genre.ru else genre.en
        val trimmed = key.trim()
        // Keep explicitly cased or hyphenated custom identifiers intact (e.g. "custom-tag"); title-case plain lowercase words.
        if (trimmed.isEmpty() || trimmed.any { it.isUpperCase() } || '-' in trimmed || '_' in trimmed) return trimmed
        return trimmed.replaceFirstChar { it.titlecase() }
    }

    fun aliasesFor(key: String): Set<String> {
        val genre = findGenre(key)
        return if (genre != null) {
            normalizedAliasesByKey.getValue(genre.key)
        } else {
            setOfNotNull(normalize(key).takeIf { it.isNotEmpty() })
        }
    }

    fun matchesToken(token: String, selectedKey: String): Boolean {
        val norm = normalize(token)
        if (norm.isEmpty()) return false
        val aliases = aliasesFor(selectedKey)
        if (norm in aliases) return true
        val stripped = TRAILING_NOISE_SUFFIX.replace(norm, "").trim()
        return stripped.isNotEmpty() && stripped in aliases
    }

    fun matchesItem(itemGenres: List<String>, selectedKeys: List<String>): Boolean =
        Selection(selectedKeys).matches(itemGenres)

    /** Resolve aliases once per search, shared by all results in the batch. */
    class Selection(keys: Collection<String>) {
        private val rules = keys.map { aliasesFor(tagName(it)) to isExcluded(it) }

        fun matches(itemGenres: List<String>): Boolean {
            if (rules.isEmpty()) return true
            if (itemGenres.isEmpty()) return false
            val tokens = HashSet<String>()
            for (raw in itemGenres) {
                val parts = splitRawTag(raw)
                if (parts.none { part -> part.any(Char::isLetterOrDigit) }) continue
                val fullNorm = normalize(raw)
                if (fullNorm.isNotEmpty()) tokens.add(fullNorm)
                for (part in parts) {
                    val token = normalize(part)
                    if (token.isNotEmpty()) {
                        tokens.add(token)
                        findGenre(part)?.let { tokens.add(normalize(it.key)) }
                    }
                }
            }
            return tokens.isNotEmpty() && rules.all { (aliases, excluded) ->
                aliases.any(tokens::contains) != excluded
            }
        }
    }

    fun normalize(raw: String): String = raw
        .trim()
        .lowercase()
        .replace('ё', 'е')
        .replace('-', ' ')
        .replace('_', ' ')
        .replace('\'', ' ')
        .replace('’', ' ')
        .replace(WHITESPACE, " ")
        .trim()
}
