package app.yomu.data.backup

/** Build-time GitHub OAuth configuration. Empty client id means the legacy PAT flow remains available. */
data class GitHubOAuthConfig(val clientId: String) {
    val deviceFlowAvailable: Boolean get() = clientId.isNotBlank()
}
