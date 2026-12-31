package com.lineflash.pro.adb

import java.nio.ByteBuffer
import java.nio.ByteOrder

object AdbProtocol {
    const val A_CNXN = 0x4E584E43
    const val A_AUTH = 0x48545541
    const val A_OPEN = 0x4E45504F
    const val A_OKAY = 0x59414B4F
    const val A_CLSE = 0x45534C43
    const val A_WRTE = 0x45545257
    const val A_SYNC = 0x434E5953

    const val AUTH_TOKEN = 1
    const val AUTH_SIGNATURE = 2
    const val AUTH_RSAPUBLICKEY = 3

    const val VERSION = 0x01000001
    const val MAX_PAYLOAD = 1024 * 1024
    const val HEADER_SIZE = 24

    val SYSTEM_IDENTITY: ByteArray = "host::\u0000".toByteArray(Charsets.UTF_8)

    data class Message(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray,
    ) {
        fun toBytes(): ByteArray {
            val checksum = payload.fold(0) { sum, byte -> (sum + (byte.toInt() and 0xFF)) }
            return ByteBuffer.allocate(HEADER_SIZE + payload.size)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(command)
                .putInt(arg0)
                .putInt(arg1)
                .putInt(payload.size)
                .putInt(checksum)
                .putInt(command.inv())
                .put(payload)
                .array()
        }

        override fun equals(other: Any?): Boolean = other is Message &&
            command == other.command && arg0 == other.arg0 && arg1 == other.arg1 &&
            payload.contentEquals(other.payload)

        override fun hashCode(): Int {
            var result = command
            result = 31 * result + arg0
            result = 31 * result + arg1
            result = 31 * result + payload.contentHashCode()
            return result
        }
    }

    fun parseHeader(header: ByteArray): Message? {
        if (header.size < HEADER_SIZE) return null
        val buffer = ByteBuffer.wrap(header, 0, HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val length = buffer.int
        buffer.int
        val magic = buffer.int
        if (magic != command.inv() || length < 0 || length > MAX_PAYLOAD) return null
        return Message(command, arg0, arg1, ByteArray(length))
    }
}
