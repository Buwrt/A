package com.lineflash.pro.adb

import com.lineflash.pro.usb.UsbTransport
import java.io.Closeable
import java.io.IOException

class AdbClient(
    private val transport: UsbTransport,
    private val key: AdbKey,
    private val onLog: (String) -> Unit = {},
) : Closeable {
    var connected: Boolean = false
        private set
    private var localId = 1

    @JvmOverloads
    fun connect(timeoutMs: Int = 10_000): Boolean {
        if (connected) return true
        var authAttempts = 0
        try {
            writeMessage(AdbProtocol.A_CNXN, AdbProtocol.VERSION, AdbProtocol.MAX_PAYLOAD, AdbProtocol.SYSTEM_IDENTITY)
            while (true) {
                val message = readMessage(timeoutMs)
                if (message == null) {
                    onLog("✗ ADB 握手超时或 USB 读取失败")
                    return false
                }
                when (message.command) {
                    AdbProtocol.A_CNXN -> {
                        val identity = message.payload.decodeToString().trim()
                        onLog("✓ ADB 连接成功 $identity")
                        connected = true
                        return true
                    }
                    AdbProtocol.A_AUTH -> {
                        if (message.arg0 != AdbProtocol.AUTH_TOKEN) {
                            onLog("✗ ADB AUTH 未知类型 ${message.arg0}")
                            return false
                        }
                        if (authAttempts >= 4) {
                            onLog("✗ ADB 认证失败，请确认设备已允许 USB 调试")
                            return false
                        }
                        if (authAttempts == 0) {
                            onLog("→ 签名 AUTH token")
                            writeMessage(
                                AdbProtocol.A_AUTH,
                                AdbProtocol.AUTH_SIGNATURE,
                                0,
                                key.signToken(message.payload),
                            )
                        } else {
                            onLog("→ 发送 RSA 公钥，请在目标设备上允许 USB 调试")
                            writeMessage(AdbProtocol.A_AUTH, AdbProtocol.AUTH_RSAPUBLICKEY, 0, key.publicKey)
                        }
                        authAttempts += 1
                    }
                    else -> {
                        onLog("✗ ADB 握手异常 0x${message.command.toString(16)}")
                        return false
                    }
                }
            }
        } catch (error: Exception) {
            onLog("✗ ADB 连接失败: ${error.message ?: error.javaClass.simpleName}")
            return false
        }
    }

    @JvmOverloads
    fun shell(command: String, timeoutMs: Int = 30_000): String {
        if (!connected && !connect()) return ""
        val id = localId++
        val output = StringBuilder()
        return try {
            writeMessage(AdbProtocol.A_OPEN, id, 0, "shell:$command\u0000".toByteArray())
            while (true) {
                val message = readMessage(timeoutMs)
                if (message == null) {
                    onLog("✗ ADB shell 读取超时或连接中断")
                    break
                }
                when (message.command) {
                    AdbProtocol.A_WRTE -> {
                        if (message.arg1 == id) {
                            output.append(message.payload.decodeToString())
                            writeMessage(AdbProtocol.A_OKAY, id, message.arg0, ByteArray(0))
                        }
                    }
                    AdbProtocol.A_CLSE -> {
                        if (message.arg1 == id) {
                            runCatching { writeMessage(AdbProtocol.A_CLSE, id, message.arg0, ByteArray(0)) }
                            break
                        }
                    }
                    AdbProtocol.A_OKAY -> Unit
                    else -> onLog("ADB shell 收到未知消息 0x${message.command.toString(16)}")
                }
            }
            output.toString()
        } catch (error: Exception) {
            onLog("✗ ADB shell 失败: ${error.message ?: error.javaClass.simpleName}")
            ""
        }
    }

    fun reboot(target: String): Boolean {
        if (!connected && !connect()) return false
        val id = localId++
        return try {
            writeMessage(AdbProtocol.A_OPEN, id, 0, "reboot:$target\u0000".toByteArray())
            readMessage(5_000)
            onLog("✓ ADB reboot 命令已发送")
            true
        } catch (error: Exception) {
            onLog("✗ ADB reboot 发送失败: ${error.message ?: error.javaClass.simpleName}")
            false
        }
    }

    fun rebootBootloader(): Boolean = reboot("bootloader")
    fun rebootFastbootd(): Boolean = reboot("fastboot")
    fun rebootSystem(): Boolean = reboot("")

    override fun close() {
        if (!connected) return
        runCatching { writeMessage(AdbProtocol.A_CLSE, 0, 0, ByteArray(0)) }
        connected = false
    }

    private fun writeMessage(command: Int, arg0: Int, arg1: Int, payload: ByteArray) {
        val bytes = AdbProtocol.Message(command, arg0, arg1, payload).toBytes()
        if (!transport.send(bytes)) throw IOException("ADB USB 写入失败或超时")
    }

    private fun readMessage(timeoutMs: Int): AdbProtocol.Message? {
        val header = transport.receiveExact(AdbProtocol.HEADER_SIZE, timeoutMs)
        if (header.size != AdbProtocol.HEADER_SIZE) return null
        val message = AdbProtocol.parseHeader(header) ?: return null
        if (message.payload.isEmpty()) return message
        val payload = transport.receiveExact(message.payload.size, timeoutMs)
        if (payload.size != message.payload.size) return null
        return AdbProtocol.Message(message.command, message.arg0, message.arg1, payload)
    }
}
