package com.example.photosync.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import java.io.BufferedInputStream
import java.io.IOException

class FtpUploadRepository {

    /**
     * 建立一次 FTP 连接并依次上传；单文件失败通过 [onFileDone] 返回，连接级错误返回 [Result.failure]。
     */
    suspend fun uploadItems(
        context: Context,
        config: FtpConfig,
        items: List<MediaItem>,
        onFileDone: suspend (MediaItem, Result<Unit>) -> Unit,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val client = FTPClient()
        val appCtx = context.applicationContext
        try {
            client.connectTimeout = 30_000
            client.defaultTimeout = 120_000
            client.connect(config.host, config.port)
            if (!client.login(
                    config.username.ifBlank { "anonymous" },
                    config.password.ifBlank { "anonymous@" },
                )
            ) {
                return@withContext Result.failure(IOException("FTP 登录失败: ${client.replyString}"))
            }
            client.setFileType(FTP.BINARY_FILE_TYPE)
            if (config.passiveMode) {
                client.enterLocalPassiveMode()
            }
            ensureRemotePath(client, config.remotePath)
            for (item in items) {
                val name = remoteNameFor(item)
                val fileResult = runCatching {
                    appCtx.contentResolver.openInputStream(item.uri)?.use { raw ->
                        BufferedInputStream(raw).use { input ->
                            if (!client.storeFile(name, input)) {
                                throw IOException("上传失败: ${client.replyString}")
                            }
                        }
                    } ?: throw IOException("无法打开本地文件")
                }.fold(
                    onSuccess = { Result.success(Unit) },
                    onFailure = { Result.failure(it) },
                )
                onFileDone(item, fileResult)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching {
                if (client.isConnected) {
                    client.logout()
                    client.disconnect()
                }
            }
        }
    }

    private fun ensureRemotePath(client: FTPClient, remotePath: String) {
        if (remotePath.isBlank()) return
        val parts = remotePath.split('/').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in parts) {
            val cwdOk = client.changeWorkingDirectory(part)
            if (!cwdOk) {
                val mkOk = client.makeDirectory(part)
                if (!mkOk) throw IOException("无法创建远程目录: $part (${client.replyString})")
                if (!client.changeWorkingDirectory(part)) {
                    throw IOException("无法进入远程目录: $part (${client.replyString})")
                }
            }
        }
    }

    companion object {
        fun remoteNameFor(item: MediaItem): String {
            val safe = item.displayName.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim('.')
            val base = if (safe.isNotBlank()) safe else "media_${item.id}"
            return "${item.id}_$base"
        }
    }
}
