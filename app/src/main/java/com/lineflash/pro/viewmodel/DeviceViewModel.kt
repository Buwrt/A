package com.lineflash.pro.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lineflash.pro.fastboot.Partition
import com.lineflash.pro.flash.FlashManager
import com.lineflash.pro.flash.LogEntry
import com.lineflash.pro.flash.PartitionImage
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.usb.UsbHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class DeviceViewModel(app: Application) : AndroidViewModel(app) {
    private val usb = UsbHelper(app)
    private val flash = FlashManager(app, usb)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()
    private val _selectedImage = MutableStateFlow<Uri?>(null)
    val selectedImage: StateFlow<Uri?> = _selectedImage.asStateFlow()
    private val _selectedPartition = MutableStateFlow(Partition.BOOT)
    val selectedPartition: StateFlow<String> = _selectedPartition.asStateFlow()
    private val _shellOutput = MutableStateFlow("")
    val shellOutput: StateFlow<String> = _shellOutput.asStateFlow()

    init {
        flash.onLog = ::appendLog
        flash.onProgress = { progress ->
            _state.update { it.copy(progress = progress.coerceIn(0f, 1f)) }
        }
        usb.start()
        refreshState()
        startPolling()
    }

    private fun startPolling() {
        viewModelScope.launch {
            while (true) {
                delay(1_500)
                if (!_state.value.busy) refreshState()
            }
        }
    }

    fun refreshState() {
        usb.refresh()
        _state.update {
            it.copy(
                devices = usb.devices.value,
                deviceType = usb.currentType(),
                attached = usb.attached.value,
                permissionGranted = usb.permissionGranted.value,
            )
        }
    }

    fun requestPermission() {
        usb.requestPermission()
        refreshState()
    }

    fun selectImage(uri: Uri?) {
        _selectedImage.value = uri
    }

    fun selectPartition(p: String) {
        _selectedPartition.value = p
    }

    private fun appendLog(entry: LogEntry) {
        _state.update { it.copy(logs = (it.logs + entry).takeLast(500)) }
    }

    private fun appendLog(text: String, level: LogEntry.Level = LogEntry.Level.INFO) {
        appendLog(LogEntry(text, level))
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    private fun runTask(block: suspend () -> Boolean) {
        if (_state.value.busy) {
            appendLog("已有任务执行中，请稍候", LogEntry.Level.WARN)
            return
        }
        _state.update { it.copy(busy = true, progress = 0f) }
        viewModelScope.launch {
            var succeeded = false
            try {
                succeeded = block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                appendLog("异常: ${error.message ?: error.javaClass.simpleName}", LogEntry.Level.ERROR)
            } finally {
                refreshState()
                _state.update {
                    it.copy(
                        busy = false,
                        progress = if (succeeded) 1f else 0f,
                    )
                }
            }
        }
    }

    fun flashSelected() {
        val uri = _selectedImage.value
        if (uri == null) {
            appendLog("请先选择镜像文件", LogEntry.Level.WARN)
            return
        }
        val partition = _selectedPartition.value
        runTask { flash.flashFromUri(partition, uri) }
    }

    fun bootTemporary() {
        val uri = _selectedImage.value
        if (uri == null) {
            appendLog("请先选择镜像文件", LogEntry.Level.WARN)
            return
        }
        runTask { flash.bootTemporary(uri) }
    }

    fun reboot(target: FlashManager.RebootTarget) {
        runTask { flash.rebootTo(target) }
    }

    fun rebootToFastbootd() {
        runTask {
            appendLog("═══ 智能重启到 FastbootD ═══", LogEntry.Level.COMMAND)
            ensureFastbootd()
        }
    }

    fun visualFlash(partition: String, uri: Uri) {
        runTask {
            appendLog("═══ 可视化刷写 $partition ═══", LogEntry.Level.COMMAND)
            refreshState()
            if (_state.value.deviceType == DeviceType.ADB) {
                appendLog("设备在 ADB 模式，先重启到 fastbootd…")
                if (!ensureFastbootd()) {
                    appendLog("无法进入 fastbootd，刷写中止", LogEntry.Level.ERROR)
                    return@runTask false
                }
            }
            flash.flashFromUri(partition, uri)
        }
    }

    fun unlockBootloader() {
        runTask { flash.flashingUnlock() }
    }

    fun loadDeviceInfo() {
        runTask {
            val info = flash.getDeviceInfo()
            _state.update { it.copy(deviceInfo = info) }
            info.isNotEmpty()
        }
    }

    fun eraseCurrent() {
        val partition = _selectedPartition.value
        runTask { flash.erase(partition) }
    }

    fun runAdbShell(command: String) {
        if (command.isBlank()) {
            appendLog("请输入 ADB shell 命令", LogEntry.Level.WARN)
            return
        }
        runTask {
            val output = flash.adbShell(command)
            _shellOutput.value = output
            output.isNotEmpty()
        }
    }

    fun scanPackage(folderUri: Uri) {
        runTask {
            val images = withContext(Dispatchers.IO) { flash.scanPackage(folderUri) }
            if (images.isEmpty()) appendLog("该文件夹未发现 .img 镜像文件", LogEntry.Level.WARN)
            else appendLog("扫描到 ${images.size} 个分区镜像", LogEntry.Level.SUCCESS)
            _state.update {
                it.copy(
                    packageImages = images,
                    packageFolderUri = folderUri,
                    currentPartition = "",
                    currentPartitionIndex = 0,
                    totalPartitions = 0,
                )
            }
            images.isNotEmpty()
        }
    }

    fun scanZipPackage(zipUri: Uri) {
        appendLog("开始解压 ZIP 固件包…")
        runTask {
            val images = flash.scanZipPackage(
                zipUri,
                { extracted, total ->
                    val progress = if (total > 0) extracted.toFloat() / total.toFloat() else 0f
                    _state.update { it.copy(progress = progress.coerceIn(0f, 1f)) }
                },
                { message -> appendLog(message) },
            )
            if (images.isEmpty()) {
                appendLog("ZIP 包中未发现 .img 镜像文件", LogEntry.Level.WARN)
            } else {
                appendLog("解压完成，提取到 ${images.size} 个分区镜像", LogEntry.Level.SUCCESS)
            }
            _state.update {
                it.copy(
                    packageImages = images,
                    packageFolderUri = zipUri,
                    currentPartition = "",
                    currentPartitionIndex = 0,
                    totalPartitions = 0,
                )
            }
            if (images.isNotEmpty()) autoRebootToFastbootd()
            images.isNotEmpty()
        }
    }

    private suspend fun ensureFastbootd(): Boolean {
        refreshState()
        return when (_state.value.deviceType) {
            DeviceType.FASTBOOT -> {
                val userspace = withContext(Dispatchers.IO) { flash.checkIsUserspace() }
                appendLog("is-userspace = $userspace")
                if (userspace) {
                    appendLog("✓ 设备已在 fastbootd 模式", LogEntry.Level.SUCCESS)
                    true
                } else {
                    appendLog("设备在 Bootloader 模式，正在重启到 fastbootd…")
                    appendLog("发送 reboot fastboot 命令…", LogEntry.Level.COMMAND)
                    if (!flash.rebootTo(FlashManager.RebootTarget.FASTBOOTD)) {
                        appendLog("重启命令发送失败", LogEntry.Level.ERROR)
                        false
                    } else {
                        waitForFastbootd()
                    }
                }
            }
            DeviceType.ADB -> {
                appendLog("设备在 ADB 模式，正在重启到 fastbootd…")
                appendLog("发送 reboot fastboot 命令…", LogEntry.Level.COMMAND)
                if (!flash.rebootTo(FlashManager.RebootTarget.FASTBOOTD)) {
                    appendLog("重启命令发送失败", LogEntry.Level.ERROR)
                    false
                } else {
                    waitForFastbootd()
                }
            }
            DeviceType.UNKNOWN -> {
                if (_state.value.attached) {
                    appendLog("设备已连接但未授权 USB 权限，请在首页授权", LogEntry.Level.ERROR)
                } else {
                    appendLog("设备未连接，请先连接被刷设备并授权 USB 权限", LogEntry.Level.ERROR)
                }
                false
            }
        }
    }

    private suspend fun waitForFastbootd(): Boolean {
        appendLog("等待设备进入 fastbootd 模式（最多 60 秒）…", LogEntry.Level.WARN)
        val maxAttempts = 20
        for (attempt in 1..maxAttempts) {
            delay(3_000)
            refreshState()
            val type = _state.value.deviceType
            appendLog("检测 [$attempt/$maxAttempts]: 设备类型=$type")
            when (type) {
                DeviceType.FASTBOOT -> {
                    val userspace = withContext(Dispatchers.IO) { flash.checkIsUserspace() }
                    appendLog("  is-userspace=$userspace")
                    if (userspace) {
                        appendLog("✓ 设备已进入 fastbootd 模式，开始刷写", LogEntry.Level.SUCCESS)
                        return true
                    }
                    if (attempt <= 3) {
                        appendLog("设备在 Bootloader 模式，再次尝试 reboot fastboot…", LogEntry.Level.WARN)
                        flash.rebootTo(FlashManager.RebootTarget.FASTBOOTD)
                    }
                }
                DeviceType.ADB -> {
                    if (attempt <= 3) {
                        appendLog("设备重启到了系统，再次尝试重启到 fastbootd…", LogEntry.Level.WARN)
                        flash.rebootTo(FlashManager.RebootTarget.FASTBOOTD)
                    }
                }
                DeviceType.UNKNOWN -> Unit
            }
        }
        appendLog("等待 fastbootd 超时（60秒），请手动确认设备状态", LogEntry.Level.ERROR)
        appendLog("提示：请确保设备已解锁 Bootloader，且支持 fastbootd 模式", LogEntry.Level.WARN)
        return false
    }

    private suspend fun autoRebootToFastbootd() {
        refreshState()
        when (_state.value.deviceType) {
            DeviceType.FASTBOOT, DeviceType.ADB -> {
                appendLog("检测到已连接设备，自动确认 fastbootd 模式…")
                ensureFastbootd()
            }
            DeviceType.UNKNOWN -> {
                if (_state.value.attached) {
                    appendLog("设备已连接但未授权，请在首页授权 USB 权限", LogEntry.Level.WARN)
                } else {
                    appendLog("解压完成！请连接被刷设备（USB OTG）后在首页授权", LogEntry.Level.WARN)
                }
            }
        }
    }

    fun clearPackage() {
        _state.update {
            it.copy(
                packageImages = emptyList(),
                packageFolderUri = null,
                currentPartition = "",
                currentPartitionIndex = 0,
                totalPartitions = 0,
                progress = 0f,
            )
        }
    }

    fun setSkipDataPartitions(skip: Boolean) {
        _state.update { it.copy(skipDataPartitions = skip) }
    }

    fun flashFullPackage() {
        val allImages = _state.value.packageImages
        if (allImages.isEmpty()) {
            appendLog("请先选择固件文件夹", LogEntry.Level.WARN)
            return
        }
        val images = if (_state.value.skipDataPartitions) {
            allImages.filterNot { image ->
                val partition = image.partition.lowercase(Locale.ROOT)
                val base = partition.removeSuffix("_a").removeSuffix("_b")
                base in DATA_PARTITIONS
            }
        } else {
            allImages
        }
        val skipped = allImages.size - images.size
        if (skipped > 0) appendLog("已跳过 $skipped 个数据分区（userdata/cache/metadata）", LogEntry.Level.WARN)
        if (images.isEmpty()) {
            appendLog("过滤后无可刷写的分区", LogEntry.Level.WARN)
            return
        }
        runTask {
            if (!ensureFastbootd()) {
                appendLog("无法进入 fastbootd 模式，线刷中止", LogEntry.Level.ERROR)
                return@runTask false
            }
            flash.flashFullPackage(images) { current, total, partition ->
                _state.update {
                    it.copy(
                        currentPartition = partition,
                        currentPartitionIndex = current,
                        totalPartitions = total,
                    )
                }
            }
        }
    }

    fun clearShell() {
        _shellOutput.value = ""
    }

    override fun onCleared() {
        usb.stop()
        super.onCleared()
    }

    companion object {
        private val DATA_PARTITIONS = setOf(
            "userdata",
            "userdata_a",
            "userdata_b",
            "cache",
            "cache_a",
            "cache_b",
            "metadata",
            "metadata_a",
            "metadata_b",
        )
    }
}
