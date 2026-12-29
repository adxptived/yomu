package app.yomu.domain.export

/** Note types of the Anki decks Yomu writes; [id] is fixed so that a new export updates the cards of an older one. */
enum class AnkiNoteType(val id: Long, val title: String, val fields: List<String>, val front: String, val back: String) {
    WORD(
        1_712_000_000_101, "Yomu word", listOf("Word", "Meaning", "Context", "Source"),
        front = "<div class=word>{{Word}}</div>",
        back = "{{FrontSide}}<hr id=answer>{{Meaning}}{{#Context}}<div class=context>{{Context}}</div>{{/Context}}{{#Source}}<div class=source>{{Source}}</div>{{/Source}}",
    ),
    HIGHLIGHT(
        1_712_000_000_102, "Yomu highlight", listOf("Text", "Note", "Source"),
        front = "<div class=context>{{Text}}</div>",
        back = "{{FrontSide}}<hr id=answer>{{Note}}{{#Source}}<div class=source>{{Source}}</div>{{/Source}}",
    ),
    ;

    companion object {
        const val CSS = ".card{font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;font-size:20px;line-height:1.45;text-align:center;color:#1c1b1f;background-color:#fdfbff;padding:16px}" +
            ".nightMode,.night_mode,.nightMode .card,.night_mode .card{color:#e6e1e5;background-color:#141218}" +
            ".word{font-size:30px;font-weight:600;margin-bottom:8px}" +
            ".context{font-style:italic;font-size:17px;opacity:.88;margin-top:14px}" +
            ".context b{font-style:normal;color:#6750a4}" +
            ".nightMode .context b,.night_mode .context b{color:#d0bcff}" +
            ".source{font-size:13px;opacity:.6;margin-top:14px}" +
            ".img img{max-width:100%;max-height:260px;border-radius:10px;margin-top:12px}"
    }
}

/** One note: [fields] follow its note type; [key] identifies it across exports (Anki updates instead of duplicating). */
data class AnkiNote(val key: String, val fields: List<String>, val tags: List<String>)

data class AnkiDeck(
    val name: String,
    val type: AnkiNoteType,
    val notes: List<AnkiNote>,
    /** Media filename inside the .apkg -> absolute local file path. */
    val media: Map<String, String> = emptyMap(),
)

internal object AnkiText {
    fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")

    /** Anki tags cannot contain spaces. */
    fun tags(tags: List<String>) = (tags + "yomu").map { it.trim().replace(Regex("\\s+"), "_") }.filter { it.isNotEmpty() }.distinct()

    /** Escaped [context] with every occurrence of [term] in bold. */
    fun withBold(context: String, term: String): String {
        if (term.isBlank()) return esc(context)
        val out = StringBuilder()
        var i = 0
        while (true) {
            val at = context.indexOf(term, i, ignoreCase = true)
            if (at < 0) break
            out.append(esc(context.substring(i, at))).append("<b>").append(esc(context.substring(at, at + term.length))).append("</b>")
            i = at + term.length
        }
        return out.append(esc(context.substring(i))).toString()
    }
}
