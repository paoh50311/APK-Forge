package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets

/**
 * Parses and re-encodes Android ResStringPool_header (chunk type 0x0001)
 * used in both binary AndroidManifest.xml (AXML) and resources.arsc.
 */
data class ParsedStringPool(
    val strings: List<String>,
    val flags: Int,
    val styleCount: Int,
    val stylesRawBytes: ByteArray,
    val chunkTotalSize: Int,
) {
    val isUtf8: Boolean get() = (flags and FLAG_UTF8) != 0

    companion object {
        const val CHUNK_TYPE_STRING_POOL = 0x0001
        const val FLAG_SORTED = 1 shl 0
        const val FLAG_UTF8 = 1 shl 8

        fun parse(bytes: ByteArray, offset: Int): ParsedStringPool {
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            buf.position(offset)
            val chunkType = buf.short.toInt() and 0xFFFF
            require(chunkType == CHUNK_TYPE_STRING_POOL) {
                "Expected string pool chunk (0x0001), got 0x${chunkType.toString(16)}"
            }
            val headerSize = buf.short.toInt() and 0xFFFF
            val chunkSize = buf.int
            val stringCount = buf.int
            val styleCount = buf.int
            val flags = buf.int
            val stringsStart = buf.int
            val stylesStart = buf.int

            val isUtf8 = (flags and FLAG_UTF8) != 0
            val stringOffsets = IntArray(stringCount) { buf.int }
            // Skip style offsets array; we preserve style bytes verbatim if present
            val styleOffsetsSize = styleCount * 4
            buf.position(buf.position() + styleOffsetsSize)

            val absStringsStart = offset + stringsStart
            val strings = ArrayList<String>(stringCount)
            for (i in 0 until stringCount) {
                val strPos = absStringsStart + stringOffsets[i]
                if (strPos >= offset + chunkSize) {
                    strings.add("")
                    continue
                }
                if (isUtf8) {
                    var p = strPos
                    // Skip UTF-16 char length (1 or 2 bytes)
                    val c1 = bytes[p++].toInt() and 0xFF
                    if ((c1 and 0x80) != 0) {
                        p++
                    }
                    // Read UTF-8 byte length (1 or 2 bytes)
                    var byteLen = bytes[p++].toInt() and 0xFF
                    if ((byteLen and 0x80) != 0) {
                        val b2 = bytes[p++].toInt() and 0xFF
                        byteLen = ((byteLen and 0x7F) shl 8) or b2
                    }
                    val safeLen = byteLen.coerceAtMost((offset + chunkSize) - p).coerceAtLeast(0)
                    strings.add(String(bytes, p, safeLen, StandardCharsets.UTF_8))
                } else {
                    var p = strPos
                    var charLen = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
                    p += 2
                    if ((charLen and 0x8000) != 0) {
                        val low = (bytes[p].toInt() and 0xFF) or ((bytes[p + 1].toInt() and 0xFF) shl 8)
                        p += 2
                        charLen = ((charLen and 0x7FFF) shl 16) or low
                    }
                    val byteLen = (charLen * 2).coerceAtMost((offset + chunkSize) - p).coerceAtLeast(0)
                    strings.add(String(bytes, p, byteLen, StandardCharsets.UTF_16LE))
                }
            }

            val stylesRawBytes = if (styleCount > 0 && stylesStart > 0 && stylesStart < chunkSize) {
                val absStylesStart = offset + stylesStart
                val rawStyleBlockOffset = offset + headerSize + stringCount * 4
                val styleOffsetsAndDataStart = rawStyleBlockOffset
                val len = (offset + chunkSize) - absStylesStart
                val styleOffsetInts = ByteArray(styleCount * 4 + len)
                // Copy style offsets followed by style data
                System.arraycopy(bytes, styleOffsetsAndDataStart, styleOffsetInts, 0, styleCount * 4)
                System.arraycopy(bytes, absStylesStart, styleOffsetInts, styleCount * 4, len)
                styleOffsetInts
            } else {
                ByteArray(0)
            }

            return ParsedStringPool(
                strings = strings,
                flags = flags,
                styleCount = styleCount,
                stylesRawBytes = stylesRawBytes,
                chunkTotalSize = chunkSize,
            )
        }
    }

    fun encode(updatedStrings: List<String>): ByteArray {
        val headerSize = 28
        val stringCount = updatedStrings.size
        val encodedPoolData = ByteArrayOutputStream()
        val offsets = IntArray(stringCount)

        for (i in 0 until stringCount) {
            offsets[i] = encodedPoolData.size()
            val text = updatedStrings[i]
            if (isUtf8) {
                val utf16Len = text.length
                val utf8Bytes = text.toByteArray(StandardCharsets.UTF_8)
                writeUtf8Length(encodedPoolData, utf16Len)
                writeUtf8Length(encodedPoolData, utf8Bytes.size)
                encodedPoolData.write(utf8Bytes)
                encodedPoolData.write(0) // null terminator
            } else {
                val utf16Bytes = text.toByteArray(StandardCharsets.UTF_16LE)
                val charLen = utf16Bytes.size / 2
                if (charLen > 0x7FFF) {
                    val hi = (charLen ushr 16) or 0x8000
                    val lo = charLen and 0xFFFF
                    writeUInt16LE(encodedPoolData, hi)
                    writeUInt16LE(encodedPoolData, lo)
                } else {
                    writeUInt16LE(encodedPoolData, charLen)
                }
                encodedPoolData.write(utf16Bytes)
                encodedPoolData.write(0)
                encodedPoolData.write(0)
            }
        }

        // Pad string data to 4-byte boundary
        while (encodedPoolData.size() % 4 != 0) {
            encodedPoolData.write(0)
        }

        val stringsStart = headerSize + (stringCount * 4) + (styleCount * 4)
        val poolBytes = encodedPoolData.toByteArray()

        val hasStyles = styleCount > 0 && stylesRawBytes.size >= styleCount * 4
        val stylesStart = if (hasStyles) stringsStart + poolBytes.size else 0
        val styleDataLen = if (hasStyles) stylesRawBytes.size - (styleCount * 4) else 0
        val unpaddedTotal = stringsStart + poolBytes.size + styleDataLen
        val padding = (4 - (unpaddedTotal % 4)) % 4
        val totalSize = unpaddedTotal + padding

        val out = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        out.putShort(CHUNK_TYPE_STRING_POOL.toShort())
        out.putShort(headerSize.toShort())
        out.putInt(totalSize)
        out.putInt(stringCount)
        out.putInt(styleCount)
        out.putInt(flags and FLAG_SORTED.inv()) // Clear sorted flag if strings were edited
        out.putInt(stringsStart)
        out.putInt(stylesStart)

        for (off in offsets) {
            out.putInt(off)
        }
        if (hasStyles) {
            // Style offsets first, then pool bytes, then style data
            out.put(stylesRawBytes, 0, styleCount * 4)
            out.put(poolBytes)
            out.put(stylesRawBytes, styleCount * 4, styleDataLen)
        } else {
            repeat(styleCount) { out.putInt(0) }
            out.put(poolBytes)
        }
        repeat(padding) { out.put(0) }

        return out.array()
    }

    private fun writeUtf8Length(out: ByteArrayOutputStream, len: Int) {
        if (len > 0x7F) {
            out.write(((len ushr 8) and 0x7F) or 0x80)
            out.write(len and 0xFF)
        } else {
            out.write(len and 0x7F)
        }
    }

    private fun writeUInt16LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
