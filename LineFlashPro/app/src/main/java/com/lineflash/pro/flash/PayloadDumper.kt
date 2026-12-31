package com.lineflash.pro.flash

import com.github.luben.zstd.ZstdInputStream
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

object PayloadDumper {
    private const val MAGIC = "CrAU"
    private const val DEFAULT_BLOCK_SIZE = 4096L
    private const val COPY_BUF_SIZE = 1024 * 1024
    private const val MAX_MANIFEST_SIZE = 64 * 1024 * 1024

    private const val OP_REPLACE = 0
    private const val OP_REPLACE_BZ = 1
    private const val OP_ZERO = 6
    private const val OP_DISCARD = 7
    private const val OP_REPLACE_XZ = 8
    private const val OP_ZSTD = 14

    @JvmOverloads
    fun extract(
        payloadFile: File,
        outDir: File,
        onProgress: (done: Int, total: Int, partition: String) -> Unit = { _, _, _ -> },
        onPartitionProgress: (written: Long, total: Long) -> Unit = { _, _ -> },
    ): List<Pair<String, File>> {
        if (!payloadFile.isFile) throw IOException("payload.bin 不存在")
        if (!outDir.exists() && !outDir.mkdirs()) throw IOException("无法创建 payload 输出目录")
        val results = mutableListOf<Pair<String, File>>()
        RandomAccessFile(payloadFile, "r").use { input ->
            val channel = input.channel
            val header = ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN)
            readFully(channel, header)
            header.flip()
            val magicBytes = ByteArray(4)
            header.get(magicBytes)
            val magic = String(magicBytes, Charsets.US_ASCII)
            if (magic != MAGIC) throw IOException("无效的 payload.bin 魔数: $magic")
            val version = header.long
            val manifestSize = header.long
            val signatureSize = if (version >= 2) header.int.toLong() and 0xFFFFFFFFL else 0L
            if (version <= 0 || manifestSize <= 0 || manifestSize > MAX_MANIFEST_SIZE) {
                throw IOException("无效的 payload manifest: version=$version size=$manifestSize")
            }
            val manifestBytes = ByteArray(manifestSize.toInt())
            readFully(channel, ByteBuffer.wrap(manifestBytes))
            val dataOffset = checkedAdd(channel.position(), signatureSize, "payload 数据偏移")
            if (dataOffset > channel.size()) throw EOFException("payload manifest 超出文件末尾")
            channel.position(dataOffset)
            val manifest = parseManifest(manifestBytes)
            if (manifest.blockSize <= 0) throw IOException("无效的 payload 块大小")
            if (manifest.partitions.isEmpty()) throw IOException("payload 中没有分区")

            val copyBuffer = ByteArray(COPY_BUF_SIZE)
            manifest.partitions.forEachIndexed { index, partition ->
                validatePartitionName(partition.name)
                onProgress(index, manifest.partitions.size, partition.name)
                val outputFile = File(outDir, "${partition.name}.img")
                if (outputFile.exists() && !outputFile.delete()) {
                    throw IOException("无法覆盖旧镜像: ${outputFile.name}")
                }
                try {
                    extractPartition(
                        partition,
                        channel,
                        dataOffset,
                        manifest.blockSize,
                        outputFile,
                        copyBuffer,
                        onPartitionProgress,
                    )
                } catch (error: Throwable) {
                    outputFile.delete()
                    throw error
                }
                results += partition.name to outputFile
            }
            onProgress(manifest.partitions.size, manifest.partitions.size, "")
        }
        return results
    }

    private fun extractPartition(
        partition: PartitionUpdate,
        channel: FileChannel,
        dataOffset: Long,
        blockSize: Long,
        outputFile: File,
        copyBuffer: ByteArray,
        onPartitionProgress: (Long, Long) -> Unit,
    ) {
        RandomAccessFile(outputFile, "rw").use { output ->
            if (partition.newSize > 0) output.setLength(partition.newSize)
            var written = 0L
            for (operation in partition.operations) {
                if (operation.dstExtents.isEmpty()) {
                    if (operation.type == OP_DISCARD || operation.type == OP_ZERO) continue
                    throw IOException("${partition.name}: 操作 ${operation.type} 没有目标 extent")
                }
                when (operation.type) {
                    OP_REPLACE, OP_REPLACE_BZ, OP_REPLACE_XZ, OP_ZSTD -> {
                        val blobOffset = checkedAdd(dataOffset, operation.dataOffset, "payload 块偏移")
                        val blobEnd = checkedAdd(blobOffset, operation.dataLength, "payload 块长度")
                        if (blobOffset < dataOffset || blobEnd > channel.size()) {
                            throw IOException("${partition.name}: payload 数据超出文件范围")
                        }
                        channel.position(blobOffset)
                        val bounded = BoundedChannelInputStream(channel, operation.dataLength)
                        val decoded = decoderFor(operation.type, bounded)
                        decoded.use { stream ->
                            written = copyToExtents(
                                stream,
                                output,
                                operation.dstExtents,
                                blockSize,
                                copyBuffer,
                                written,
                                partition.newSize,
                                onPartitionProgress,
                            )
                            if (stream.read() != -1) {
                                throw IOException("${partition.name}: 解压数据长于目标 extents")
                            }
                        }
                    }
                    OP_ZERO -> {
                        written = writeZeros(
                            output,
                            operation.dstExtents,
                            blockSize,
                            copyBuffer,
                            written,
                            partition.newSize,
                            onPartitionProgress,
                        )
                    }
                    OP_DISCARD -> Unit
                    else -> throw IOException("${partition.name}: 不支持的 payload 操作类型 ${operation.type}")
                }
            }
            onPartitionProgress(partition.newSize.coerceAtLeast(written), partition.newSize)
        }
    }

    private fun decoderFor(type: Int, input: InputStream): InputStream {
        val buffered = BufferedInputStream(input, COPY_BUF_SIZE)
        return when (type) {
            OP_REPLACE -> buffered
            OP_ZSTD -> ZstdInputStream(buffered)
            OP_REPLACE_BZ -> optionalDecoder(
                "org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream",
                buffered,
                "BZIP2",
            )
            OP_REPLACE_XZ -> optionalDecoder("org.tukaani.xz.XZInputStream", buffered, "XZ")
            else -> throw IOException("未知压缩类型 $type")
        }
    }

    private fun optionalDecoder(className: String, input: InputStream, label: String): InputStream = try {
        Class.forName(className).getConstructor(InputStream::class.java).newInstance(input) as InputStream
    } catch (error: ReflectiveOperationException) {
        throw IOException("当前构建缺少 $label 解码器，无法安全提取该 payload", error)
    } catch (error: LinkageError) {
        throw IOException("当前构建缺少 $label 解码器，无法安全提取该 payload", error)
    }

    private fun copyToExtents(
        input: InputStream,
        output: RandomAccessFile,
        extents: List<Extent>,
        blockSize: Long,
        buffer: ByteArray,
        writtenBefore: Long,
        partitionSize: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        var written = writtenBefore
        for (extent in extents) {
            output.seek(checkedMultiply(extent.startBlock, blockSize, "extent 起始偏移"))
            var remaining = checkedMultiply(extent.numBlocks, blockSize, "extent 长度")
            while (remaining > 0) {
                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                if (count < 0) throw EOFException("payload 解压数据不完整")
                if (count == 0) continue
                output.write(buffer, 0, count)
                remaining -= count
                written += count
                onProgress(written, partitionSize)
            }
        }
        return written
    }

    private fun writeZeros(
        output: RandomAccessFile,
        extents: List<Extent>,
        blockSize: Long,
        buffer: ByteArray,
        writtenBefore: Long,
        partitionSize: Long,
        onProgress: (Long, Long) -> Unit,
    ): Long {
        buffer.fill(0)
        var written = writtenBefore
        for (extent in extents) {
            output.seek(checkedMultiply(extent.startBlock, blockSize, "extent 起始偏移"))
            var remaining = checkedMultiply(extent.numBlocks, blockSize, "extent 长度")
            while (remaining > 0) {
                val count = minOf(buffer.size.toLong(), remaining).toInt()
                output.write(buffer, 0, count)
                remaining -= count
                written += count
                onProgress(written, partitionSize)
            }
        }
        return written
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer) {
        while (buffer.hasRemaining()) {
            if (channel.read(buffer) < 0) throw EOFException("payload.bin 截断")
        }
    }

    private fun checkedAdd(first: Long, second: Long, label: String): Long = try {
        Math.addExact(first, second)
    } catch (error: ArithmeticException) {
        throw IOException("$label 溢出", error)
    }

    private fun checkedMultiply(first: Long, second: Long, label: String): Long {
        if (first < 0 || second < 0) throw IOException("$label 为负数")
        return try {
            Math.multiplyExact(first, second)
        } catch (error: ArithmeticException) {
            throw IOException("$label 溢出", error)
        }
    }

    private fun validatePartitionName(name: String) {
        if (name.isBlank() || name == "." || name == ".." || name.any { it == '/' || it == '\\' || it == '\u0000' }) {
            throw IOException("payload 包含不安全的分区名: $name")
        }
    }

    private data class Extent(val startBlock: Long, val numBlocks: Long)
    private data class Operation(
        val type: Int,
        val dataOffset: Long,
        val dataLength: Long,
        val dstExtents: List<Extent>,
    )
    private data class PartitionUpdate(val name: String, val operations: List<Operation>, val newSize: Long)
    private data class Manifest(val blockSize: Long, val partitions: List<PartitionUpdate>)

    private fun parseManifest(data: ByteArray): Manifest {
        val reader = ProtoReader(data)
        var blockSize = DEFAULT_BLOCK_SIZE
        val partitions = mutableListOf<PartitionUpdate>()
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            when (tag ushr 3) {
                3 -> if (tag and 7 == 0) blockSize = reader.readVarint() else reader.skipField(tag and 7)
                13 -> if (tag and 7 == 2) partitions += parsePartitionUpdate(reader.readLengthDelimited())
                    else reader.skipField(tag and 7)
                else -> reader.skipField(tag and 7)
            }
        }
        return Manifest(blockSize, partitions)
    }

    private fun parsePartitionUpdate(data: ByteArray): PartitionUpdate {
        val reader = ProtoReader(data)
        var name = ""
        var newSize = 0L
        val operations = mutableListOf<Operation>()
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            when (tag ushr 3) {
                1 -> if (tag and 7 == 2) name = reader.readString() else reader.skipField(tag and 7)
                7 -> if (tag and 7 == 2) newSize = parsePartitionInfoSize(reader.readLengthDelimited())
                    else reader.skipField(tag and 7)
                8 -> if (tag and 7 == 2) operations += parseOperation(reader.readLengthDelimited())
                    else reader.skipField(tag and 7)
                else -> reader.skipField(tag and 7)
            }
        }
        return PartitionUpdate(name, operations, newSize)
    }

    private fun parsePartitionInfoSize(data: ByteArray): Long {
        val reader = ProtoReader(data)
        var size = 0L
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            if (tag ushr 3 == 1 && tag and 7 == 0) size = reader.readVarint()
            else reader.skipField(tag and 7)
        }
        return size
    }

    private fun parseOperation(data: ByteArray): Operation {
        val reader = ProtoReader(data)
        var type = 0
        var offset = 0L
        var length = 0L
        val extents = mutableListOf<Extent>()
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            when (tag ushr 3) {
                1 -> if (tag and 7 == 0) type = reader.readVarint().toInt() else reader.skipField(tag and 7)
                2 -> if (tag and 7 == 0) offset = reader.readVarint() else reader.skipField(tag and 7)
                3 -> if (tag and 7 == 0) length = reader.readVarint() else reader.skipField(tag and 7)
                6 -> if (tag and 7 == 2) extents += parseExtent(reader.readLengthDelimited())
                    else reader.skipField(tag and 7)
                else -> reader.skipField(tag and 7)
            }
        }
        if (offset < 0 || length < 0) throw IOException("payload 操作包含负数偏移或长度")
        return Operation(type, offset, length, extents)
    }

    private fun parseExtent(data: ByteArray): Extent {
        val reader = ProtoReader(data)
        var start = 0L
        var count = 0L
        while (reader.hasRemaining()) {
            val tag = reader.readTag()
            when (tag ushr 3) {
                1 -> if (tag and 7 == 0) start = reader.readVarint() else reader.skipField(tag and 7)
                2 -> if (tag and 7 == 0) count = reader.readVarint() else reader.skipField(tag and 7)
                else -> reader.skipField(tag and 7)
            }
        }
        if (start < 0 || count < 0) throw IOException("payload extent 为负数")
        return Extent(start, count)
    }

    private class BoundedChannelInputStream(
        private val channel: FileChannel,
        private var remaining: Long,
    ) : InputStream() {
        private val buffer = ByteBuffer.allocate(COPY_BUF_SIZE)

        override fun read(): Int {
            if (remaining <= 0) return -1
            buffer.clear()
            buffer.limit(1)
            val count = channel.read(buffer)
            if (count <= 0) return -1
            remaining -= count
            return buffer.array()[0].toInt() and 0xFF
        }

        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining <= 0) return -1
            require(offset >= 0 && length > 0 && offset + length <= bytes.size)
            buffer.clear()
            buffer.limit(minOf(length.toLong(), remaining, buffer.capacity().toLong()).toInt())
            val count = channel.read(buffer)
            if (count <= 0) return -1
            System.arraycopy(buffer.array(), 0, bytes, offset, count)
            remaining -= count
            return count
        }
    }

    private class ProtoReader(private val data: ByteArray) {
        private var position = 0
        fun hasRemaining(): Boolean = position < data.size
        fun readTag(): Int {
            val tag = readVarint().toInt()
            if (tag == 0) throw IOException("protobuf tag 不能为 0")
            return tag
        }

        fun readVarint(): Long {
            var result = 0L
            for (shift in 0 until 70 step 7) {
                if (position >= data.size) throw EOFException("protobuf varint 截断")
                val byte = data[position++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
            }
            throw IOException("protobuf varint 过长")
        }

        fun readString(): String = String(readLengthDelimited(), Charsets.UTF_8)

        fun readLengthDelimited(): ByteArray {
            val length = readVarint()
            if (length < 0 || length > Int.MAX_VALUE || length > data.size - position) {
                throw IOException("protobuf 字段长度无效")
            }
            val end = position + length.toInt()
            val result = data.copyOfRange(position, end)
            position = end
            return result
        }

        fun skipField(wireType: Int) {
            when (wireType) {
                0 -> readVarint()
                1 -> skip(8)
                2 -> {
                    val length = readVarint()
                    if (length < 0 || length > Int.MAX_VALUE) throw IOException("protobuf 跳过长度无效")
                    skip(length.toInt())
                }
                5 -> skip(4)
                else -> throw IOException("不支持的 protobuf wire type $wireType")
            }
        }

        private fun skip(count: Int) {
            if (count < 0 || count > data.size - position) throw EOFException("protobuf 字段截断")
            position += count
        }
    }
}
