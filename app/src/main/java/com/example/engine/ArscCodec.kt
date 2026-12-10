package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ArscStringEntry(
    val index: Int,
    val value: String,
)

/**
 * Parses and patches the global value ResStringPool inside Android resources.arsc
 * (RES_TABLE_TYPE 0x0002). Because ResTable_package chunks use relative offsets and
 * reference global strings by index, updating the global string pool and header sizes
 * preserves all resource IDs cleanly.
 */
object ArscCodec {
    private const val CHUNK_RES_TABLE = 0x0002
    private const val CHUNK_STRING_POOL = 0x0001

    fun readStrings(arscBytes: ByteArray): List<ArscStringEntry> {
        if (arscBytes.size < 20) return emptyList()
        val buf = ByteBuffer.wrap(arscBytes).order(ByteOrder.LITTLE_ENDIAN)
        val tableType = buf.short.toInt() and 0xFFFF
        if (tableType != CHUNK_RES_TABLE) return emptyList()
        val headerSize = buf.short.toInt() and 0xFFFF
        if (headerSize + 8 > arscBytes.size) return emptyList()
        buf.position(headerSize)
        val nextType = buf.short.toInt() and 0xFFFF
        if (nextType != CHUNK_STRING_POOL) return emptyList()

        val pool = ParsedStringPool.parse(arscBytes, headerSize)
        return pool.strings.mapIndexed { idx, s -> ArscStringEntry(idx, s) }
    }

    fun patchStrings(arscBytes: ByteArray, replacements: Map<Int, String>): ByteArray {
        if (replacements.isEmpty() || arscBytes.size < 20) return arscBytes
        val buf = ByteBuffer.wrap(arscBytes).order(ByteOrder.LITTLE_ENDIAN)
        val tableType = buf.short.toInt() and 0xFFFF
        require(tableType == CHUNK_RES_TABLE) { "Invalid resources.arsc header" }
        val headerSize = buf.short.toInt() and 0xFFFF
        val fileSize = buf.int.coerceAtMost(arscBytes.size)

        buf.position(headerSize)
        val poolType = buf.short.toInt() and 0xFFFF
        require(poolType == CHUNK_STRING_POOL) { "Global string pool not found in resources.arsc" }

        val pool = ParsedStringPool.parse(arscBytes, headerSize)
        val mutable = pool.strings.toMutableList()
        replacements.forEach { (idx, newVal) ->
            if (idx in mutable.indices) {
                mutable[idx] = newVal
            }
        }
        val newPoolBytes = pool.encode(mutable)
        val afterPoolOffset = headerSize + pool.chunkTotalSize
        val afterPool = if (afterPoolOffset < fileSize) {
            arscBytes.copyOfRange(afterPoolOffset, fileSize)
        } else {
            ByteArray(0)
        }

        val out = ByteArrayOutputStream(headerSize + newPoolBytes.size + afterPool.size)
        out.write(arscBytes, 0, headerSize)
        out.write(newPoolBytes)
        out.write(afterPool)
        val result = out.toByteArray()

        // Update ResTable_header.header.size
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size)
        return result
    }
}
