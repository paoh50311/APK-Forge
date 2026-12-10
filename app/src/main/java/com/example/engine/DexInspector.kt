package com.example.engine

import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DexSummary(
    val dexFilesCount: Int,
    val totalClasses: Int,
    val totalMethods: Int,
    val totalStrings: Int,
)

/**
 * Parses standard Dalvik Executable (DEX) headers (magic "dex\n035".."039")
 * to extract real string, method, and class counts from classes*.dex files.
 */
object DexInspector {
    fun inspectDexBytes(dexList: List<ByteArray>): DexSummary {
        var classes = 0
        var methods = 0
        var strings = 0
        var validCount = 0

        for (bytes in dexList) {
            if (bytes.size < 112) continue
            if (bytes[0] != 'd'.code.toByte() ||
                bytes[1] != 'e'.code.toByte() ||
                bytes[2] != 'x'.code.toByte() ||
                bytes[3] != '\n'.code.toByte()
            ) continue

            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val stringIdsSize = buf.getInt(56).coerceAtLeast(0)
            val methodIdsSize = buf.getInt(88).coerceAtLeast(0)
            val classDefsSize = buf.getInt(96).coerceAtLeast(0)

            validCount++
            strings += stringIdsSize
            methods += methodIdsSize
            classes += classDefsSize
        }

        return DexSummary(
            dexFilesCount = validCount,
            totalClasses = classes,
            totalMethods = methods,
            totalStrings = strings,
        )
    }
}
