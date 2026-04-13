package com.example.photosync.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.photosync.R
import com.example.photosync.data.FtpFormState
import com.example.photosync.data.FtpUploadRepository
import com.example.photosync.data.MediaItem
import com.example.photosync.data.MediaRepository
import com.example.photosync.data.SettingsRepository
import com.example.photosync.data.toFtpConfigOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class SyncUiState {
    data object Idle : SyncUiState()
    data class Running(val current: Int, val total: Int, val fileLabel: String) : SyncUiState()
    data class Finished(val uploaded: Int, val skipped: Int, val failed: Int) : SyncUiState()
    data class Error(val message: String) : SyncUiState()
}

class SyncViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)
    private val mediaRepository = MediaRepository(application)
    private val ftpUploadRepository = FtpUploadRepository()

    private val _form = MutableStateFlow(FtpFormState())
    val form: StateFlow<FtpFormState> = _form.asStateFlow()

    private val _selectedUris = MutableStateFlow<List<Uri>>(emptyList())
    val selectedUris: StateFlow<List<Uri>> = _selectedUris.asStateFlow()

    private val _syncState = MutableStateFlow<SyncUiState>(SyncUiState.Idle)
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    init {
        viewModelScope.launch {
            _form.value = settingsRepository.loadForm()
        }
    }

    fun updateForm(transform: (FtpFormState) -> FtpFormState) {
        _form.update(transform)
    }

    /** 将新选择结果与已有选择合并（同一文件不会重复）。 */
    fun addPickedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _selectedUris.value = (_selectedUris.value + uris).distinct()
    }

    fun clearSelection() {
        _selectedUris.value = emptyList()
    }

    /** 仅将选中列表设为这一张/一段。 */
    fun selectOnlyThis(uri: Uri) {
        _selectedUris.value = listOf(uri)
    }

    /**
     * 根据参考媒体的拍摄时间（无 EXIF 时用修改时间），选中「时间不早于参考项」的全部图片与视频。
     * 需已持有读取媒体权限。
     */
    suspend fun selectSinceCaptureTimeInclusive(anchorUri: Uri) {
        val anchor = withContext(Dispatchers.IO) {
            mediaRepository.resolveMediaItem(anchorUri)
        }
        val threshold = anchor.captureTimeMsForSort()
        val items = withContext(Dispatchers.IO) {
            mediaRepository.queryImagesAndVideosSinceCaptureInclusive(threshold)
        }
        _selectedUris.value = items.map { it.uri }.distinct()
    }

    suspend fun selectAllMedia() {
        val all = withContext(Dispatchers.IO) {
            mediaRepository.queryImagesAndVideos()
        }
        _selectedUris.value = all.map { it.uri }.distinct()
    }

    fun saveSettings() {
        viewModelScope.launch {
            settingsRepository.saveForm(_form.value)
        }
    }

    fun resetSyncMessage() {
        if (_syncState.value is SyncUiState.Finished || _syncState.value is SyncUiState.Error) {
            _syncState.value = SyncUiState.Idle
        }
    }

    fun startSync() {
        val config = _form.value.toFtpConfigOrNull()
        if (config == null) {
            _syncState.value = SyncUiState.Error("请填写有效的主机地址与端口")
            return
        }
        val uris = _selectedUris.value
        if (uris.isEmpty()) {
            _syncState.value = SyncUiState.Error(
                getApplication<Application>().getString(R.string.error_no_selection),
            )
            return
        }
        viewModelScope.launch {
            settingsRepository.saveForm(_form.value)
            val items = withContext(Dispatchers.IO) {
                uris.map { mediaRepository.resolveMediaItem(it) }
            }
            syncItems(config, items)
        }
    }

    fun startSyncAll() {
        val config = _form.value.toFtpConfigOrNull()
        if (config == null) {
            _syncState.value = SyncUiState.Error("请填写有效的主机地址与端口")
            return
        }
        viewModelScope.launch {
            settingsRepository.saveForm(_form.value)
            val allItems = withContext(Dispatchers.IO) {
                mediaRepository.queryImagesAndVideos()
            }
            if (allItems.isEmpty()) {
                _syncState.value = SyncUiState.Finished(uploaded = 0, skipped = 0, failed = 0)
                return@launch
            }
            _selectedUris.value = allItems.map { it.uri }
            syncItems(config, allItems)
        }
    }

    private suspend fun syncItems(
        config: com.example.photosync.data.FtpConfig,
        items: List<MediaItem>,
    ) {
        if (items.isEmpty()) {
            _syncState.value = SyncUiState.Finished(uploaded = 0, skipped = 0, failed = 0)
            return
        }
        var successCount = 0
        var failCount = 0
        var index = 0
        _syncState.value = SyncUiState.Running(0, items.size, "")
        val session = ftpUploadRepository.uploadItems(
            getApplication(),
            config,
            items,
            onFileDone = { item, result ->
                index++
                if (result.isSuccess) {
                    successCount++
                } else {
                    failCount++
                }
                withContext(Dispatchers.Main.immediate) {
                    _syncState.value = SyncUiState.Running(
                        current = index,
                        total = items.size,
                        fileLabel = item.displayName,
                    )
                }
            },
        )
        if (session.isFailure) {
            val err = session.exceptionOrNull()?.message ?: "连接或会话失败"
            _syncState.value = SyncUiState.Error(err)
            return
        }
        _syncState.value = SyncUiState.Finished(
            uploaded = successCount,
            skipped = 0,
            failed = failCount,
        )
    }
}
