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

    val CANONICAL_GENRES: List<CanonicalGenre> = listOf(
        CanonicalGenre("action", "Action", "Экшен", listOf("action", "экшен", "экшн", "боевик")),
        CanonicalGenre("adventure", "Adventure", "Приключения", listOf("adventure", "adventures", "приключения")),
        CanonicalGenre("comedy", "Comedy", "Комедия", listOf("comedy", "комедия", "юмор", "humor")),
        CanonicalGenre("drama", "Drama", "Драма", listOf("drama", "драма")),
        CanonicalGenre("fantasy", "Fantasy", "Фэнтези", listOf("fantasy", "фэнтези")),
        CanonicalGenre("horror", "Horror", "Ужасы", listOf("horror", "ужасы", "хоррор")),
        CanonicalGenre(
            "isekai",
            "Isekai",
            "Исекай",
            listOf("isekai", "исекай", "попаданцы", "другой мир", "reincarnation"),
        ),
        CanonicalGenre("mystery", "Mystery", "Мистика", listOf("mystery", "мистика", "детектив", "detective", "загадка", "тайна")),
        CanonicalGenre("psychological", "Psychological", "Психология", listOf("psychological", "психология", "психологическое")),
        CanonicalGenre("romance", "Romance", "Романтика", listOf("romance", "романтика", "любовь")),
        CanonicalGenre(
            "sci_fi",
            "Sci-Fi",
            "Фантастика",
            listOf("sci-fi", "scifi", "sci fi", "science fiction", "science-fiction", "фантастика", "научная фантастика"),
        ),
        CanonicalGenre("slice_of_life", "Slice of Life", "Повседневность", listOf("slice of life", "slice-of-life", "повседневность")),
        CanonicalGenre("sports", "Sports", "Спорт", listOf("sports", "sport", "спорт")),
        CanonicalGenre("supernatural", "Supernatural", "Сверхъестественное", listOf("supernatural", "сверхъестественное")),
        CanonicalGenre("thriller", "Thriller", "Триллер", listOf("thriller", "триллер")),
        CanonicalGenre("tragedy", "Tragedy", "Трагедия", listOf("tragedy", "трагедия")),
        CanonicalGenre("historical", "Historical", "История", listOf("historical", "history", "история", "исторический")),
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
        CanonicalGenre("magic", "Magic", "Магия", listOf("magic", "магия")),
        CanonicalGenre("detective", "Detective", "Детектив", listOf("detective", "детектив", "mystery", "мистика")),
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
    )

    private val AUDIENCE_GENRE_KEYS = setOf(
        "shounen",
        "seinen",
        "shoujo",
        "josei",
        "boys_love",
        "girls_love",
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
        return genresByAlias[normalize(raw)]
    }

    fun displayName(key: String, russian: Boolean): String {
        if (isExcluded(key)) return EXCLUDE + displayName(tagName(key), russian)
        val genre = findGenre(key) ?: return key
        return if (russian) genre.ru else genre.en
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
        return norm in aliasesFor(selectedKey)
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
                for (part in raw.split(',', '/', '|')) {
                    val token = normalize(part)
                    if (token.isNotEmpty()) tokens.add(token)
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
