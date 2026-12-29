package app.yomu.data.download

/** What a download index repair / offline readiness check found. Orphans are reported, never deleted. */
data class DownloadRepairReport(
    val restored: Int,
    val missing: Int,
    val orphans: Int,
    val checkedChapters: Int = 0,
    val healthyChapters: Int = 0,
    val checkedPages: Int = 0,
    val checkedAtMs: Long = 0L,
) {
    val changed: Boolean get() = restored > 0 || missing > 0
}

/** Pre-download free-space assessment including temporary file / CBZ packing headroom (§4.2). */
data class DownloadSpaceCheck(
    val availableBytes: Long,
    val requiredBytes: Long,
    val hasEnoughSpace: Boolean,
)
