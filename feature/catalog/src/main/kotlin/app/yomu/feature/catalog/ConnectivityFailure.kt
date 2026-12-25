package app.yomu.feature.catalog

import app.yomu.core.common.AppError

internal fun Throwable?.isConnectivityFailure(): Boolean {
    if (this == null) return false
    return when (AppError.from(this)) {
        is AppError.NoNetwork, is AppError.DnsFailure, is AppError.ConnectionBlocked, is AppError.SslError, is AppError.Timeout -> true
        else -> this is java.net.NoRouteToHostException || this is java.net.SocketException
    }
}
