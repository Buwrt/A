package com.lineflash.pro.fastboot

import com.lineflash.pro.usb.UsbTransport
import java.io.ByteArrayInputStream
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.util.Locale

class FastbootClient(
    private val transport: UsbTransport,
    private val onLog: (String) -> Unit = {},
    private val onProgress: (Float) -> Unit = {},
) : Closeable {
    private val maxOut: Int get() = transport.maxPacketOut

    private fun command(cmd: String, timeoutMs: Int = 30_000): FbResult {
        onLog("→ 发送命令: $cmd")
        if (!transport.send(cmd.toByteArray(Charsets.US_ASCII), timeoutMs)) {
            return FbResult.Fail("发送命令失败 (USB写超时)").also { onLog("✗ ${it.reason}") }
        }
        while (true) {
            val reply = transport.receive(transport.maxPacketIn, timeoutMs)
            if (reply.size < 4) return FbResult.Fail("设备无响应").also { onLog("✗ 设备无响应") }
            val status = String(reply, 0, 4, Charsets.US_ASCII)
            val payload = if (reply.size > 4) {
                String(reply, 4, reply.size - 4, Charsets.US_ASCII).trim()
            } else {
                ""
            }
            when (status) {
                FastbootResponse.INFO, FastbootResponse.TEXT -> if (payload.isNotEmpty()) onLog(payload)
                FastbootResponse.OKAY -> return FbResult.Ok(payload)
                FastbootResponse.FAIL -> {
                    val reason = payload.ifEmpty { "未知错误" }
                    onLog("✗ Fastboot 返回 FAIL: $reason")
                    return FbResult.Fail(reason)
                }
                else -> {
                    onLog("✗ Fastboot 未知响应: $status $payload")
                    return FbResult.Fail("未知设备响应: $status $payload")
                }
            }
        }
    }

    fun getvar(name: String): String? = when (val result = command("getvar:$name")) {
        is FbResult.Ok -> result.msg.ifEmpty { null }
        is FbResult.Fail -> {
            onLog("getvar $name 失败: ${result.reason}")
            null
        }
    }

    fun getDeviceInfo(): Map<String, String> {
        val keys = listOf(
            Partition.PRODUCT,
            "serialno",
            "secure",
            "unlocked",
            "max-download-size",
            "current-slot",
            "slot-count",
            "battery-soc-ok",
            "partition-type:boot",
            "partition-type:init_boot",
            "os-version",
            "is-logical:boot",
            "is-userspace",
            "is-fastbootd",
            "partition-type:system",
            "partition-type:vendor",
        )
        val result = linkedMapOf<String, String>()
        for (key in keys) getvar(key)?.let { result[key] = it }
        return result
    }

    fun flash(partition: String, data: ByteArray): FbResult =
        flashStream(partition, ByteArrayInputStream(data), data.size.toLong())

    @Throws(IOException::class)
    fun flashStream(partition: String, input: InputStream, size: Long): FbResult {
        onLog("▶ 准备刷入 $partition (${formatSize(size)})")
        val downloaded = downloadStream(input, size)
        if (downloaded is FbResult.Fail) {
            onLog("✗ 下载阶段失败: ${downloaded.reason}")
            return downloaded
        }
        onLog("✓ 镜像已下载到设备内存")
        drainInputBuffer()
        onLog("▶ 执行 flash:$partition")
        val result = command("flash:$partition", 120_000)
        when (result) {
            is FbResult.Ok -> onLog("✓ $partition 刷入成功")
            is FbResult.Fail -> onLog("✗ $partition 刷入失败: ${result.reason}")
        }
        onProgress(1f)
        return result
    }

    @Throws(IOException::class)
    private fun downloadStream(input: InputStream, size: Long): FbResult {
        if (size <= 0L || size > 0xFFFFFFFFL) return FbResult.Fail("无效的镜像大小: $size")
        val sizeHex = String.format(Locale.ROOT, "%08x", size)
        onLog("→ download:$sizeHex ($size bytes)")
        if (!transport.send("download:$sizeHex".toByteArray(Charsets.US_ASCII))) {
            return FbResult.Fail("发送 download 命令失败")
        }
        val reply = transport.receive(transport.maxPacketIn, 30_000)
        if (reply.size < 4) return FbResult.Fail("download 无响应")
        val status = String(reply, 0, 4, Charsets.US_ASCII)
        val payload = if (reply.size > 4) String(reply, 4, reply.size - 4, Charsets.US_ASCII).trim() else ""
        if (status != FastbootResponse.DATA) return FbResult.Fail("设备拒绝 download: $status $payload")
        if (payload.isNotEmpty() && !payload.equals(sizeHex, ignoreCase = true)) {
            return FbResult.Fail("设备 DATA 大小不匹配: $payload，预期 $sizeHex")
        }
        onLog("← DATA (设备就绪，开始传输)")

        val chunk = ByteArray(maxOut)
        var sent = 0L
        var lastProgress = 0L
        while (sent < size) {
            val wanted = minOf(chunk.size.toLong(), size - sent).toInt()
            var count = input.read(chunk, 0, wanted)
            if (count == 0) {
                val byte = input.read()
                if (byte < 0) return FbResult.Fail("镜像读取不完整 ($sent/$size)")
                chunk[0] = byte.toByte()
                count = 1
            }
            if (count < 0) return FbResult.Fail("镜像读取不完整 ($sent/$size)")
            val slice = if (count == chunk.size) chunk else chunk.copyOf(count)
            if (!transport.send(slice)) return FbResult.Fail("数据传输中断 ($sent/$size)")
            sent += count
            if (sent - lastProgress >= 1024 * 1024 || sent == size) {
                onProgress((sent.toDouble() / size).toFloat().coerceIn(0f, 0.95f))
                lastProgress = sent
            }
        }
        onProgress(0.96f)
        onLog("→ 数据传输完成 ($sent/$size)，发送 ZLP")
        sendZeroLengthPacket()
        return waitDownloadAck()
    }

    private fun sendZeroLengthPacket() {
        val result = transport.rawBulkOut(ByteArray(1), 0, 5_000)
        onLog("ZLP 结果: $result")
    }

    private fun waitDownloadAck(): FbResult {
        while (true) {
            val reply = transport.receive(transport.maxPacketIn, 60_000)
            if (reply.size < 4) return FbResult.Fail("download 后无确认 (超时)")
            val status = String(reply, 0, 4, Charsets.US_ASCII)
            val payload = if (reply.size > 4) String(reply, 4, reply.size - 4, Charsets.US_ASCII).trim() else ""
            when (status) {
                FastbootResponse.INFO, FastbootResponse.TEXT -> if (payload.isNotEmpty()) onLog("  $payload")
                FastbootResponse.OKAY -> {
                    onLog("← OKAY (下载确认)")
                    return FbResult.Ok()
                }
                FastbootResponse.FAIL -> return FbResult.Fail("download 失败: $payload")
                else -> return FbResult.Fail("download 确认异常: $status $payload")
            }
        }
    }

    private fun drainInputBuffer() {
        var drained = 0
        while (drained <= 10) {
            val leftover = transport.receive(transport.maxPacketIn, 200)
            if (leftover.isEmpty()) return
            drained++
            val text = leftover.decodeToString().trim()
            if (text.isNotEmpty()) onLog("  (清理缓冲: $text)")
        }
    }

    @Throws(IOException::class)
    fun boot(data: ByteArray): FbResult {
        onLog("▶ 临时引导镜像 (${formatSize(data.size.toLong())})")
        val downloaded = downloadStream(ByteArrayInputStream(data), data.size.toLong())
        if (downloaded is FbResult.Fail) return downloaded
        drainInputBuffer()
        onLog("▶ 执行 boot")
        return command(Partition.BOOT, 60_000)
    }

    fun reboot(): FbResult = fireAndForget("reboot")
    fun rebootBootloader(): FbResult = fireAndForget("reboot-bootloader")
    fun rebootFastbootd(): FbResult = fireAndForget("reboot fastboot")
    fun continueBoot(): FbResult = fireAndForget("continue")

    private fun fireAndForget(cmd: String): FbResult {
        onLog("→ 发送命令: $cmd (不等响应)")
        return if (transport.send(cmd.toByteArray(Charsets.US_ASCII), 5_000)) {
            onLog("✓ 命令已发送，设备将重启")
            FbResult.Ok()
        } else {
            FbResult.Fail("发送命令失败").also { onLog("✗ 发送命令失败") }
        }
    }

    fun erase(partition: String): FbResult = command("erase:$partition")

    fun getvarAll(): Map<String, String> {
        val output = linkedMapOf<String, String>()
        if (!transport.send("getvar:all".toByteArray(Charsets.US_ASCII))) {
            onLog("✗ getvar all 发送失败")
            return output
        }
        while (true) {
            val reply = transport.receive(transport.maxPacketIn, 10_000)
            if (reply.size < 4) {
                onLog("✗ getvar all 设备无响应")
                return output
            }
            val status = String(reply, 0, 4, Charsets.US_ASCII)
            val payload = if (reply.size > 4) String(reply, 4, reply.size - 4, Charsets.US_ASCII).trim() else ""
            when (status) {
                FastbootResponse.INFO, FastbootResponse.TEXT -> {
                    if (payload.isNotEmpty()) onLog(payload)
                    val normalized = payload.removePrefix("(bootloader)").trim()
                    val colon = normalized.indexOf(':')
                    if (colon > 0) {
                        output[normalized.substring(0, colon).trim()] = normalized.substring(colon + 1).trim()
                    }
                }
                FastbootResponse.OKAY -> return output
                FastbootResponse.FAIL -> {
                    onLog("✗ getvar all 失败: $payload")
                    return output
                }
                else -> {
                    onLog("✗ getvar all 未知响应: $status $payload")
                    return output
                }
            }
        }
    }

    fun flashingUnlock(): FbResult {
        onLog("▶ 请求解锁 Bootloader (flashing unlock)")
        return command("flashing unlock", 60_000)
    }

    fun flashingLock(): FbResult = command("flashing lock")
    fun oemUnlock(): FbResult = command("oem unlock", 60_000)
    fun setActiveSlot(slot: String): FbResult = command("set_active:$slot")

    override fun close() = Unit

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024 * 1024 -> String.format(Locale.ROOT, "%.2f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
