package app.yomu.feature.audio

/**
 * Where the currently selected track is being read from.
 *
 * A remote audiobook is intentionally playable before it is downloaded.  Keeping this small state in the
 * controller makes that distinction visible to the UI without making the screen inspect Media3 internals.
 */
enum class AudioPlaybackSource {
    LOCAL,
    STREAMING,
    CACHED,
    DOWNLOADED,
    ;

    companion object {
        fun parse(value: String?): AudioPlaybackSource = value
            ?.let { raw -> entries.firstOrNull { it.name == raw } }
            ?: LOCAL
    }
}
