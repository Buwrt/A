package com.lineflash.pro.flash

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.lineflash.pro.adb.AdbClient
import com.lineflash.pro.adb.AdbKey
import com.lineflash.pro.fastboot.FastbootClient
import com.lineflash.pro.fastboot.FbResult
import com.lineflash.pro.fastboot.Partition
import com.lineflash.pro.usb.DeviceType
import com.lineflash.pro.usb.UsbHelper
import com.lineflash.pro.usb.UsbTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipInputStream

class FlashManager(
    private val context: Context,
    private val usb: UsbHelper,
) {
    private val adbKey by lazy { AdbKey(context) }
    var onLog: (LogEntry) -> Unit = {}
    var onProgress: (Float) -> Unit = {}

    enum class RebootTarget {
        BOOTLOADER,
        FASTBOOTD,
        SYSTEM,
    }

    val deviceType: DeviceType get() = usb.currentType()
    val isReady: Boolean get() = usb.transport != null

    private fun log(text: String, level: LogEntry.Level = LogEntry.Level.INFO) {
        onLog(LogEntry(text, level))
    }

    private fun ensureConnected(): Boolean {
        usb.refresh()
        return usb.transport != null && usb.currentType() != DeviceType.UNKNOWN
    }

    private fun transportOrLog(): UsbTransport? {
        val transport = usb.transport
        if (transport == null) log("设备未连接", LogEntry.Level.ERROR)
        return transport
    }

    fun checkIsUserspace(): Boolean {
        val transport = usb.transport ?: return false
        val client = FastbootClient(transport)
        return client.getvar("is-userspace")?.equals("yes", ignoreCase = true) == true
    }

    private fun detectSlot(): String? {
        val transport = usb.transport ?: return null
        val client = FastbootClient(transport)
        val slot = client.getvar("current-slot")?.trim()?.removePrefix("_")
        val slotCount = client.getvar("slot-count")?.trim()
        if (!slot.isNullOrBlank() && slot != "_") return slot
        return if ((slotCount?.toIntOrNull() ?: 0) >= 2) "a" else null
    }

    private fun resolvePartitionName(partition: String, slot: String?): String {
        if (slot == null || partition in NO_SUFFIX_PARTITIONS ||
            partition.endsWith("_a") || partition.endsWith("_b")
        ) return partition
        return "${partition}_$slot"
    }

    suspend fun adbShell(command: String): String = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("ADB: 设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext ""
        }
        if (deviceType != DeviceType.ADB) {
            log("ADB shell 仅在 ADB 模式可用", LogEntry.Level.ERROR)
            return@withContext ""
        }
        val transport = transportOrLog() ?: return@withContext ""
        log("$ adb shell $command", LogEntry.Level.COMMAND)
        val client = AdbClient(transport, adbKey) { log(it) }
        try {
            if (!client.connect()) return@withContext ""
            val output = client.shell(command)
            if (output.isNotBlank()) log(output.trim())
            output
        } catch (error: Exception) {
            log("ADB 异常: ${error.message ?: error.javaClass.simpleName}", LogEntry.Level.ERROR)
            ""
        } finally {
            client.close()
        }
    }

    suspend fun rebootTo(target: RebootTarget): Boolean = withContext(Dispatchers.IO) {
        ensureConnected()
        when (deviceType) {
            DeviceType.ADB -> {
                val transport = transportOrLog() ?: return@withContext false
                val client = AdbClient(transport, adbKey) { log(it) }
                try {
                    if (!client.connect()) return@withContext false
                    when (target) {
                        RebootTarget.BOOTLOADER -> {
                            log("→ reboot bootloader")
                            client.rebootBootloader()
                        }
                        RebootTarget.FASTBOOTD -> {
                            log("→ reboot fastboot")
                            client.rebootFastbootd()
                        }
                        RebootTarget.SYSTEM -> {
                            log("→ reboot")
                            client.rebootSystem()
                        }
                    }
                } catch (error: Exception) {
                    log("ADB reboot 异常: ${error.message ?: error.javaClass.simpleName}", LogEntry.Level.ERROR)
                    false
                } finally {
                    client.close()
                }
            }
            DeviceType.FASTBOOT -> {
                val transport = transportOrLog() ?: return@withContext false
                val client = FastbootClient(transport, { log(it) })
                val result = when (target) {
                    RebootTarget.BOOTLOADER -> client.rebootBootloader()
                    RebootTarget.FASTBOOTD -> client.rebootFastbootd()
                    RebootTarget.SYSTEM -> client.reboot()
                }
                if (result is FbResult.Fail) log("✗ 重启命令失败: ${result.reason}", LogEntry.Level.ERROR)
                result is FbResult.Ok
            }
            DeviceType.UNKNOWN -> {
                log("无设备，无法重启", LogEntry.Level.ERROR)
                false
            }
        }
    }

    suspend fun getDeviceInfo(): Map<String, String> = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext emptyMap()
        }
        when (deviceType) {
            DeviceType.FASTBOOT -> {
                val transport = transportOrLog() ?: return@withContext emptyMap()
                val client = FastbootClient(transport, { log(it) })
                log("getvar all", LogEntry.Level.COMMAND)
                val all = client.getvarAll()
                if (all.isNotEmpty()) all else client.getDeviceInfo()
            }
            DeviceType.ADB -> {
                val output = adbShell(
                    "getprop ro.product.model; getprop ro.bootloader; getprop ro.boot.slot_suffix",
                )
                if (output.isEmpty()) emptyMap() else mapOf("adb-output" to output)
            }
            DeviceType.UNKNOWN -> emptyMap()
        }
    }

    suspend fun flashingUnlock(): Boolean = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (deviceType != DeviceType.FASTBOOT) {
            log("解锁需在 Bootloader/Fastboot 模式下操作", LogEntry.Level.WARN)
            return@withContext false
        }
        val transport = transportOrLog() ?: return@withContext false
        val client = FastbootClient(transport, { log(it) })
        var result = client.flashingUnlock()
        if (result is FbResult.Fail) {
            log("flashing unlock 失败，尝试 oem unlock…", LogEntry.Level.WARN)
            result = client.oemUnlock()
        }
        if (result is FbResult.Fail) log("✗ Bootloader 解锁失败: ${result.reason}", LogEntry.Level.ERROR)
        result is FbResult.Ok
    }

    suspend fun flashFromUri(partition: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (deviceType != DeviceType.FASTBOOT) {
            log("刷写需在 Fastboot 模式下进行，请先重启到 Bootloader", LogEntry.Level.ERROR)
            return@withContext false
        }
        val transport = transportOrLog() ?: return@withContext false
        val size = querySize(uri)
        if (size == null || size <= 0) {
            log("无法读取文件大小", LogEntry.Level.ERROR)
            return@withContext false
        }
        val slot = detectSlot()
        if (slot != null) log("设备为 A/B 槽位方案，当前槽位: $slot")
        val actualPartition = resolvePartitionName(partition, slot)
        if (actualPartition != partition) log("分区名映射: $partition → $actualPartition")
        if (partition == Partition.INIT_BOOT) {
            val client = FastbootClient(transport, { log(it) })
            val type = client.getvar("partition-type:init_boot")
            if (type.isNullOrBlank()) {
                log("⚠ 该设备可能不支持 init_boot 分区（Android 13 以下），继续将可能报错", LogEntry.Level.WARN)
            }
        }
        if (partition == Partition.VBMETA) {
            log("提示: 刷 vbmeta 后通常需执行 fastboot flash vbmeta --disable-verity --disable-verification", LogEntry.Level.WARN)
        }
        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        if (input == null) {
            log("无法打开镜像文件", LogEntry.Level.ERROR)
            return@withContext false
        }
        val client = FastbootClient(transport, { log(it) }, { onProgress(it) })
        log("▶ 开始刷写 $actualPartition", LogEntry.Level.COMMAND)
        return@withContext try {
            val result = input.use { client.flashStream(actualPartition, it, size) }
            when (result) {
                is FbResult.Ok -> {
                    log("✓ $actualPartition 刷写完成", LogEntry.Level.SUCCESS)
                    true
                }
                is FbResult.Fail -> {
                    log("✗ 刷写失败: ${result.reason}", LogEntry.Level.ERROR)
                    false
                }
            }
        } catch (error: Exception) {
            log("✗ 刷写异常: ${error.message ?: error.javaClass.simpleName}", LogEntry.Level.ERROR)
            false
        }
    }

    suspend fun bootTemporary(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (deviceType != DeviceType.FASTBOOT) {
            log("临时引导需在 Fastboot 模式下进行", LogEntry.Level.ERROR)
            return@withContext false
        }
        val transport = transportOrLog() ?: return@withContext false
        val bytes = try {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (error: Exception) {
            log("✗ 读取临时引导镜像失败: ${error.message}", LogEntry.Level.ERROR)
            null
        }
        if (bytes == null || bytes.isEmpty()) {
            log("无法读取镜像", LogEntry.Level.ERROR)
            return@withContext false
        }
        val client = FastbootClient(transport, { log(it) }, { onProgress(it) })
        return@withContext try {
            when (val result = client.boot(bytes)) {
                is FbResult.Ok -> {
                    log("✓ 临时引导命令已获设备确认", LogEntry.Level.SUCCESS)
                    true
                }
                is FbResult.Fail -> {
                    log("✗ 临时引导失败: ${result.reason}", LogEntry.Level.ERROR)
                    false
                }
            }
        } catch (error: Exception) {
            log("✗ 临时引导异常: ${error.message}", LogEntry.Level.ERROR)
            false
        }
    }

    suspend fun erase(partition: String): Boolean = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (deviceType != DeviceType.FASTBOOT) {
            log("擦除需在 Fastboot 模式", LogEntry.Level.ERROR)
            return@withContext false
        }
        val transport = transportOrLog() ?: return@withContext false
        val actualPartition = resolvePartitionName(partition, detectSlot())
        val client = FastbootClient(transport, { log(it) })
        log("erase $actualPartition", LogEntry.Level.COMMAND)
        val result = client.erase(actualPartition)
        if (result is FbResult.Fail) log("✗ 擦除失败: ${result.reason}", LogEntry.Level.ERROR)
        result is FbResult.Ok
    }

    fun scanPackage(folderUri: Uri): List<PartitionImage> {
        val resolver = context.contentResolver
        val treeId = DocumentsContract.getTreeDocumentId(folderUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(folderUri, treeId)
        val results = mutableListOf<PartitionImage>()
        resolver.query(
            childrenUri,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val documentId = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val lower = name.lowercase(Locale.ROOT)
                if (!lower.endsWith(".img") && !lower.endsWith(".bin")) continue
                val partition = lower.substringBeforeLast('.')
                if (partition.isBlank()) continue
                val size = cursor.getLong(2)
                val uri = DocumentsContract.buildDocumentUriUsingTree(folderUri, documentId)
                results += PartitionImage(partition, name, size, uri)
            }
        }
        return sortImages(results)
    }

    @JvmOverloads
    suspend fun scanZipPackage(
        zipUri: Uri,
        onProgress: (extracted: Long, total: Long) -> Unit = { _, _ -> },
        onLog: (String) -> Unit = {},
    ): List<PartitionImage> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val results = mutableListOf<PartitionImage>()
        val extractDir = File(context.cacheDir, "aiea")
        if (extractDir.exists()) extractDir.deleteRecursively()
        if (!extractDir.mkdirs()) throw IOException("无法创建 ZIP 解压目录")
        val totalSize = querySize(zipUri) ?: 0L
        var extractedBytes = 0L
        var payloadFile: File? = null

        val input = resolver.openInputStream(zipUri) ?: throw IOException("无法打开 ZIP 固件包")
        input.use { source ->
            ZipInputStream(source).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    val rawName = entry.name
                    val name = rawName.substringAfterLast('/').substringAfterLast('\\')
                    val lower = name.lowercase(Locale.ROOT)
                    if (!entry.isDirectory && name.isNotBlank() && name != "." && name != ".." &&
                        (lower.endsWith(".img") || lower.endsWith(".bin"))
                    ) {
                        val outputFile = File(extractDir, name)
                        FileOutputStream(outputFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                if (count == 0) continue
                                output.write(buffer, 0, count)
                                extractedBytes += count
                                if (totalSize > 0) onProgress(extractedBytes, totalSize)
                            }
                        }
                        if (lower == "payload.bin") {
                            payloadFile = outputFile
                            onLog("发现 payload.bin (${outputFile.length() / 1024 / 1024}MB)，将解析提取分区镜像")
                        } else {
                            val partition = lower.substringBeforeLast('.')
                            results.removeAll { it.partition == partition }
                            results += PartitionImage(partition, name, outputFile.length(), Uri.fromFile(outputFile))
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }

        payloadFile?.let { payload ->
            onLog("开始解析 payload.bin 提取分区镜像…")
            val outputDir = File(context.cacheDir, "aleat")
            if (outputDir.exists()) outputDir.deleteRecursively()
            if (!outputDir.mkdirs()) throw IOException("无法创建 payload 输出目录")
            try {
                val extracted = PayloadDumper.extract(
                    payload,
                    outputDir,
                    { done, total, partName ->
                        if (partName.isNotEmpty()) onLog("提取分区 [$done/$total]: $partName")
                        onProgress(done.toLong(), total.toLong())
                    },
                )
                for ((partition, file) in extracted) {
                    results.removeAll { it.partition == partition }
                    results += PartitionImage(
                        partition,
                        "$partition.img (from payload.bin)",
                        file.length(),
                        Uri.fromFile(file),
                    )
                }
                onLog("payload.bin 解析完成，提取了 ${extracted.size} 个分区镜像")
            } finally {
                payload.delete()
            }
        }
        sortImages(results)
    }

    @JvmOverloads
    suspend fun flashFullPackage(
        images: List<PartitionImage>,
        onPartition: (current: Int, total: Int, partition: String) -> Unit = { _, _, _ -> },
    ): Boolean = withContext(Dispatchers.IO) {
        if (!ensureConnected()) {
            log("设备未连接，请先在首页授权 USB 权限", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (deviceType != DeviceType.FASTBOOT) {
            log("线刷需在 Fastboot 模式下进行，请先重启到 Bootloader", LogEntry.Level.ERROR)
            return@withContext false
        }
        if (images.isEmpty()) {
            log("固件包中未发现 .img 镜像文件", LogEntry.Level.ERROR)
            return@withContext false
        }
        val slot = detectSlot()
        if (slot != null) log("设备为 A/B 槽位方案，当前槽位: $slot，分区将自动添加后缀")
        log("══════════════════════════════", LogEntry.Level.COMMAND)
        log("▶ 开始线刷全量包，共 ${images.size} 个分区", LogEntry.Level.COMMAND)
        if (slot != null) log("当前槽位: $slot")
        log("══════════════════════════════", LogEntry.Level.COMMAND)

        var succeeded = 0
        var failed = 0
        images.forEachIndexed { index, image ->
            val current = index + 1
            if (!ensureConnected()) {
                log("✗ 设备连接丢失，线刷中止", LogEntry.Level.ERROR)
                return@withContext false
            }
            val actualPartition = resolvePartitionName(image.partition, slot)
            onPartition(current, images.size, actualPartition)
            log("──── [$current/${images.size}] 刷写 $actualPartition (${formatSize(image.size)}) ────", LogEntry.Level.COMMAND)
            try {
                val transport = usb.transport
                if (transport == null) {
                    log("✗ 设备连接丢失", LogEntry.Level.ERROR)
                    return@withContext false
                }
                val size = querySize(image.uri)?.takeIf { it > 0 } ?: image.size
                if (size <= 0) {
                    log("✗ 无法确定 ${image.name} 的文件大小", LogEntry.Level.ERROR)
                    failed++
                    return@forEachIndexed
                }
                val input = context.contentResolver.openInputStream(image.uri)
                if (input == null) {
                    log("✗ 无法打开 ${image.name}", LogEntry.Level.ERROR)
                    failed++
                    return@forEachIndexed
                }
                val client = FastbootClient(
                    transport,
                    { log(it) },
                    { progress -> onProgress(((index + progress) / images.size).coerceIn(0f, 1f)) },
                )
                val result = input.use { client.flashStream(actualPartition, it, size) }
                when (result) {
                    is FbResult.Ok -> {
                        log("✓ $actualPartition 刷写成功 [$current/${images.size}]", LogEntry.Level.SUCCESS)
                        succeeded++
                    }
                    is FbResult.Fail -> {
                        log("✗ $actualPartition 刷写失败: ${result.reason}", LogEntry.Level.ERROR)
                        log("⚠ 该分区失败，继续刷写下一个分区", LogEntry.Level.WARN)
                        failed++
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                log("✗ $actualPartition 刷写异常: ${error.message ?: error.javaClass.simpleName}", LogEntry.Level.ERROR)
                failed++
            }
        }
        log("══════════════════════════════", LogEntry.Level.COMMAND)
        log("线刷完成：成功 $succeeded / 失败 $failed / 总计 ${images.size}", LogEntry.Level.COMMAND)
        if (failed == 0) log("✓ 全量包线刷成功！可重启系统", LogEntry.Level.SUCCESS)
        else log("⚠ 有 $failed 个分区刷写失败，请检查日志", LogEntry.Level.WARN)
        onProgress(1f)
        failed == 0
    }

    private fun querySize(uri: Uri): Long? {
        if (uri.scheme == "file") return uri.path?.let(::File)?.takeIf { it.isFile }?.length()
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { descriptor ->
                if (descriptor.length > 0) return descriptor.length
            }
        }
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
                    return cursor.getLong(index).takeIf { it > 0 }
                }
            }
        }
        return null
    }

    private fun sortImages(images: List<PartitionImage>): List<PartitionImage> = images.sortedWith(
        compareBy<PartitionImage> { FLASH_ORDER.indexOf(it.partition).let { index -> if (index < 0) 999 else index } }
            .thenBy { it.partition },
    )

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024 * 1024 -> String.format(Locale.ROOT, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0)
        bytes >= 1024L * 1024 -> String.format(Locale.ROOT, "%.2f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    companion object {
        private val FLASH_ORDER = listOf(
            Partition.VBMETA,
            Partition.VBMETA_SYSTEM,
            "vbmeta_vendor",
            Partition.BOOT,
            Partition.INIT_BOOT,
            Partition.VENDOR_BOOT,
            Partition.DTBO,
            Partition.RECOVERY,
            Partition.SUPER,
            Partition.SYSTEM,
            "vendor",
            Partition.PRODUCT,
            "system_ext",
            "odm",
            "vendor_dlkm",
            "odm_dlkm",
            Partition.MODEM,
            "radio",
            "bluetooth",
            "dsp",
            "keymaster",
            "cmnlib",
            "cmnlib64",
            Partition.LOGO,
            "splash",
            "misc",
        )

        private val NO_SUFFIX_PARTITIONS = setOf(
            Partition.VBMETA,
            Partition.VBMETA_SYSTEM,
            "vbmeta_vendor",
            Partition.SUPER,
            "misc",
            Partition.LOGO,
            "splash",
        )
    }
}
