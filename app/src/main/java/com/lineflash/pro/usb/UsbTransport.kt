package com.lineflash.pro.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import java.io.Closeable
import java.util.Arrays

class UsbTransport private constructor(
    private val connection: UsbDeviceConnection,
    private val iface: UsbInterface,
    private val inEp: UsbEndpoint,
    private val outEp: UsbEndpoint,
) : Closeable {
    private var pending = ByteArray(0)
    private var pendingOffset = 0
    @Volatile
    private var closed = false

    val maxPacketIn: Int get() = inEp.maxPacketSize.coerceAtLeast(512)
    val maxPacketOut: Int get() = outEp.maxPacketSize.coerceAtLeast(512)

    @Synchronized
    fun send(data: ByteArray, timeoutMs: Int = 30_000): Boolean {
        if (closed) return false
        var offset = 0
        while (offset < data.size) {
            val length = minOf(maxPacketOut, data.size - offset)
            val written = connection.bulkTransfer(outEp, data, offset, length, timeoutMs)
            if (written <= 0) return false
            offset += written
        }
        return true
    }

    fun rawBulkOut(buf: ByteArray, length: Int, timeoutMs: Int): Int {
        if (closed || length < 0 || length > buf.size) return -1
        return connection.bulkTransfer(outEp, buf, 0, length, timeoutMs)
    }

    @Synchronized
    fun receive(max: Int = 1024, timeoutMs: Int = 30_000): ByteArray {
        if (closed || max <= 0) return ByteArray(0)
        takePending(max)?.let { return it }
        val buffer = ByteArray(max.coerceAtLeast(maxPacketIn))
        val read = connection.bulkTransfer(inEp, buffer, 0, buffer.size, timeoutMs)
        if (read <= 0) return ByteArray(0)
        return if (read <= max) {
            buffer.copyOf(read)
        } else {
            pending = buffer.copyOf(read)
            pendingOffset = max
            buffer.copyOf(max)
        }
    }

    @Synchronized
    fun receiveExact(count: Int, timeoutMs: Int = 30_000): ByteArray {
        require(count >= 0) { "count must be non-negative" }
        if (closed || count == 0) return ByteArray(0)
        val output = ByteArray(count)
        var offset = takePending(output, 0, count)
        while (offset < count) {
            val buffer = ByteArray(maxPacketIn)
            val read = connection.bulkTransfer(inEp, buffer, 0, buffer.size, timeoutMs)
            if (read <= 0) return output.copyOf(offset)
            val copied = minOf(read, count - offset)
            System.arraycopy(buffer, 0, output, offset, copied)
            offset += copied
            if (copied < read) {
                pending = buffer.copyOf(read)
                pendingOffset = copied
            }
        }
        return output
    }

    private fun takePending(max: Int): ByteArray? {
        val available = pending.size - pendingOffset
        if (available <= 0) return null
        val count = minOf(max, available)
        val result = pending.copyOfRange(pendingOffset, pendingOffset + count)
        pendingOffset += count
        if (pendingOffset == pending.size) {
            pending = ByteArray(0)
            pendingOffset = 0
        }
        return result
    }

    private fun takePending(destination: ByteArray, offset: Int, length: Int): Int {
        val count = minOf(length, pending.size - pendingOffset)
        if (count <= 0) return 0
        System.arraycopy(pending, pendingOffset, destination, offset, count)
        pendingOffset += count
        if (pendingOffset == pending.size) {
            pending = ByteArray(0)
            pendingOffset = 0
        }
        return count
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        runCatching { connection.releaseInterface(iface) }
        runCatching { connection.close() }
        pending = ByteArray(0)
    }

    companion object {
        private const val CLASS_VENDOR = 0xFF
        private const val SUBCLASS_ADB = 0x42
        private const val PROTO_ADB = 1
        private const val PROTO_FASTBOOT = 3

        fun classify(device: UsbDevice): DeviceType {
            for (index in 0 until device.interfaceCount) {
                val iface = device.getInterface(index)
                if (iface.interfaceClass == CLASS_VENDOR && iface.interfaceSubclass == SUBCLASS_ADB) {
                    when (iface.interfaceProtocol) {
                        PROTO_ADB -> return DeviceType.ADB
                        PROTO_FASTBOOT -> return DeviceType.FASTBOOT
                    }
                }
            }
            return DeviceType.UNKNOWN
        }

        fun open(connection: UsbDeviceConnection, device: UsbDevice): UsbTransport? {
            for (index in 0 until device.interfaceCount) {
                val iface = device.getInterface(index)
                if (iface.interfaceClass != CLASS_VENDOR || iface.interfaceSubclass != SUBCLASS_ADB) continue
                if (iface.interfaceProtocol != PROTO_ADB && iface.interfaceProtocol != PROTO_FASTBOOT) continue
                var input: UsbEndpoint? = null
                var output: UsbEndpoint? = null
                for (endpointIndex in 0 until iface.endpointCount) {
                    val endpoint = iface.getEndpoint(endpointIndex)
                    if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                    when (endpoint.direction) {
                        UsbConstants.USB_DIR_IN -> input = endpoint
                        UsbConstants.USB_DIR_OUT -> output = endpoint
                    }
                }
                if (input != null && output != null && connection.claimInterface(iface, true)) {
                    return UsbTransport(connection, iface, input, output)
                }
            }
            return null
        }
    }
}
