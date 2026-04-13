package com.example.photosync.data

data class FtpFormState(
    val host: String = "",
    val port: String = "21",
    val username: String = "",
    val password: String = "",
    val remotePath: String = "",
    val passiveMode: Boolean = true,
)

data class FtpConfig(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val remotePath: String,
    val passiveMode: Boolean,
)

fun FtpFormState.toFtpConfigOrNull(): FtpConfig? {
    val hostTrim = host.trim()
    if (hostTrim.isEmpty()) return null
    val portInt = port.trim().toIntOrNull() ?: return null
    return FtpConfig(
        host = hostTrim,
        port = portInt,
        username = username.trim(),
        password = password,
        remotePath = remotePath.trim().trim('/'),
        passiveMode = passiveMode,
    )
}
