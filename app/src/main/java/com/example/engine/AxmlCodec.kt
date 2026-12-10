package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class AxmlDocument(
    val packageName: String,
    val appLabel: String?,
    val appLabelIsResourceRef: Boolean,
    val versionName: String?,
    val versionCode: Int?,
    val minSdk: Int?,
    val targetSdk: Int?,
    val permissions: List<String>,
    val decodedXml: String,
    val strings: List<String>,
)

object AxmlCodec {
    private const val CHUNK_AXML_FILE = 0x0003
    private const val CHUNK_STRING_POOL = 0x0001
    private const val CHUNK_RESOURCE_MAP = 0x0180
    private const val CHUNK_START_NAMESPACE = 0x0100
    private const val CHUNK_END_NAMESPACE = 0x0101
    private const val CHUNK_START_TAG = 0x0102
    private const val CHUNK_END_TAG = 0x0103
    private const val CHUNK_TEXT = 0x0104

    private const val TYPE_NULL = 0x00
    private const val TYPE_REFERENCE = 0x01
    private const val TYPE_STRING = 0x03
    private const val TYPE_FLOAT = 0x04
    private const val TYPE_INT_DEC = 0x10
    private const val TYPE_INT_HEX = 0x11
    private const val TYPE_INT_BOOLEAN = 0x12

    fun parse(axmlBytes: ByteArray): AxmlDocument {
        val buf = ByteBuffer.wrap(axmlBytes).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.short.toInt() and 0xFFFF
        require(fileType == CHUNK_AXML_FILE) {
            "Invalid AXML header: 0x${fileType.toString(16)}"
        }
        val headerSize = buf.short.toInt() and 0xFFFF
        val fileSize = buf.int.coerceAtMost(axmlBytes.size)

        var pos = headerSize
        var stringPool: ParsedStringPool? = null
        val nsPrefixes = mutableMapOf<String, String>()
        val xmlOut = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
        var indent = 0

        var pkgName = ""
        var appLabel: String? = null
        var appLabelIsRef = false
        var versionName: String? = null
        var versionCode: Int? = null
        var minSdk: Int? = null
        var targetSdk: Int? = null
        val permissions = mutableListOf<String>()

        while (pos + 8 <= fileSize) {
            buf.position(pos)
            val chunkType = buf.short.toInt() and 0xFFFF
            val chunkHeaderSize = buf.short.toInt() and 0xFFFF
            val chunkSize = buf.int
            if (chunkSize < 8 || pos + chunkSize > fileSize) break

            when (chunkType) {
                CHUNK_STRING_POOL -> {
                    stringPool = ParsedStringPool.parse(axmlBytes, pos)
                }
                CHUNK_START_NAMESPACE -> {
                    buf.position(pos + 16)
                    val prefixIdx = buf.int
                    val uriIdx = buf.int
                    val prefix = stringPool?.strings?.getOrNull(prefixIdx).orEmpty()
                    val uri = stringPool?.strings?.getOrNull(uriIdx).orEmpty()
                    if (uri.isNotEmpty() && prefix.isNotEmpty()) {
                        nsPrefixes[uri] = prefix
                    }
                }
                CHUNK_START_TAG -> {
                    val strings = stringPool?.strings ?: emptyList()
                    buf.position(pos + 16)
                    val nsIdx = buf.int
                    val nameIdx = buf.int
                    val attrStart = buf.short.toInt() and 0xFFFF
                    val attrSize = buf.short.toInt() and 0xFFFF
                    val attrCount = buf.short.toInt() and 0xFFFF
                    // skip idIndex, classIndex, styleIndex
                    val tagName = strings.getOrNull(nameIdx) ?: "tag"
                    val tagNs = if (nsIdx >= 0) nsPrefixes[strings.getOrNull(nsIdx)] else null
                    val fullTag = if (!tagNs.isNullOrEmpty()) "$tagNs:$tagName" else tagName

                    xmlOut.append("  ".repeat(indent)).append("<").append(fullTag)
                    if (indent == 0 && nsPrefixes.isNotEmpty()) {
                        nsPrefixes.forEach { (uri, pfx) ->
                            xmlOut.append(" xmlns:").append(pfx).append("=\"").append(escapeXml(uri)).append("\"")
                        }
                    }

                    val attrsBase = pos + chunkHeaderSize - (20 - attrStart).coerceAtLeast(0)
                    // Standard ResXMLTree_attrExt starts at pos + 16, attributes start at pos + 16 + attrStart
                    val realAttrsBase = pos + 16 + attrStart
                    for (i in 0 until attrCount) {
                        val aPos = realAttrsBase + i * attrSize
                        if (aPos + 20 > pos + chunkSize) break
                        buf.position(aPos)
                        val aNsIdx = buf.int
                        val aNameIdx = buf.int
                        val aRawStrIdx = buf.int
                        buf.short // size
                        buf.get() // res0
                        val aType = buf.get().toInt() and 0xFF
                        val aData = buf.int

                        val aName = strings.getOrNull(aNameIdx) ?: "attr_$i"
                        val aNs = if (aNsIdx >= 0) nsPrefixes[strings.getOrNull(aNsIdx)] else null
                        val fullAttr = if (!aNs.isNullOrEmpty()) "$aNs:$aName" else aName
                        val valueStr = formatAttributeValue(aType, aData, aRawStrIdx, strings)

                        xmlOut.append("\n").append("  ".repeat(indent + 1))
                            .append(fullAttr).append("=\"").append(escapeXml(valueStr)).append("\"")

                        when {
                            tagName == "manifest" && aName == "package" -> pkgName = valueStr
                            tagName == "manifest" && aName == "versionName" -> versionName = valueStr
                            tagName == "manifest" && aName == "versionCode" -> {
                                if (aType == TYPE_INT_DEC || aType == TYPE_INT_HEX) versionCode = aData
                            }
                            tagName == "application" && aName == "label" -> {
                                appLabelIsRef = (aType == TYPE_REFERENCE)
                                appLabel = valueStr
                            }
                            tagName == "uses-sdk" && aName == "minSdkVersion" -> {
                                minSdk = valueStr.toIntOrNull()
                            }
                            tagName == "uses-sdk" && aName == "targetSdkVersion" -> {
                                targetSdk = valueStr.toIntOrNull()
                            }
                            tagName == "uses-permission" && aName == "name" -> {
                                if (valueStr.isNotBlank()) permissions.add(valueStr)
                            }
                        }
                    }
                    xmlOut.append(">\n")
                    indent++
                }
                CHUNK_END_TAG -> {
                    indent = (indent - 1).coerceAtLeast(0)
                    val strings = stringPool?.strings ?: emptyList()
                    buf.position(pos + 16)
                    val nsIdx = buf.int
                    val nameIdx = buf.int
                    val tagName = strings.getOrNull(nameIdx) ?: "tag"
                    val tagNs = if (nsIdx >= 0) nsPrefixes[strings.getOrNull(nsIdx)] else null
                    val fullTag = if (!tagNs.isNullOrEmpty()) "$tagNs:$tagName" else tagName
                    xmlOut.append("  ".repeat(indent)).append("</").append(fullTag).append(">\n")
                }
                CHUNK_TEXT -> {
                    val strings = stringPool?.strings ?: emptyList()
                    buf.position(pos + 16)
                    val textIdx = buf.int
                    val text = strings.getOrNull(textIdx)
                    if (!text.isNullOrBlank()) {
                        xmlOut.append("  ".repeat(indent)).append(escapeXml(text.trim())).append("\n")
                    }
                }
            }
            pos += chunkSize
        }

        return AxmlDocument(
            packageName = pkgName,
            appLabel = appLabel,
            appLabelIsResourceRef = appLabelIsRef,
            versionName = versionName,
            versionCode = versionCode,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = permissions.distinct(),
            decodedXml = xmlOut.toString(),
            strings = stringPool?.strings ?: emptyList(),
        )
    }

    /**
     * Patches the AXML string pool and optionally updates integer attributes
     * (versionCode, minSdkVersion, targetSdkVersion) and forces application android:label
     * to a literal string if requested.
     */
    fun patch(
        axmlBytes: ByteArray,
        stringReplacements: Map<Int, String> = emptyMap(),
        newAppLabel: String? = null,
        newPackageName: String? = null,
        newVersionName: String? = null,
        newVersionCode: Int? = null,
        newMinSdk: Int? = null,
        newTargetSdk: Int? = null,
    ): ByteArray {
        val working = axmlBytes.copyOf()
        val buf = ByteBuffer.wrap(working).order(ByteOrder.LITTLE_ENDIAN)
        val fileType = buf.short.toInt() and 0xFFFF
        require(fileType == CHUNK_AXML_FILE) { "Invalid AXML header" }
        val headerSize = buf.short.toInt() and 0xFFFF
        val fileSize = buf.int.coerceAtMost(working.size)

        var stringPoolOffset = -1
        var stringPool: ParsedStringPool? = null

        // First pass: find string pool and optionally patch integer attributes in-place
        var pos = headerSize
        while (pos + 8 <= fileSize) {
            buf.position(pos)
            val chunkType = buf.short.toInt() and 0xFFFF
            buf.short
            val chunkSize = buf.int
            if (chunkSize < 8 || pos + chunkSize > fileSize) break
            if (chunkType == CHUNK_STRING_POOL && stringPool == null) {
                stringPoolOffset = pos
                stringPool = ParsedStringPool.parse(working, pos)
            }
            pos += chunkSize
        }

        val pool = stringPool ?: return working
        val mutableStrings = pool.strings.toMutableList()

        // Apply index-based string replacements
        stringReplacements.forEach { (idx, newVal) ->
            if (idx in mutableStrings.indices) {
                mutableStrings[idx] = newVal
            }
        }

        // Second pass: walk StartTags to patch packageName, versionName, appLabel, versionCode, minSdk, targetSdk
        pos = headerSize
        while (pos + 8 <= fileSize) {
            buf.position(pos)
            val chunkType = buf.short.toInt() and 0xFFFF
            buf.short
            val chunkSize = buf.int
            if (chunkSize < 8 || pos + chunkSize > fileSize) break

            if (chunkType == CHUNK_START_TAG) {
                buf.position(pos + 16)
                buf.int // ns
                val nameIdx = buf.int
                val attrStart = buf.short.toInt() and 0xFFFF
                val attrSize = buf.short.toInt() and 0xFFFF
                val attrCount = buf.short.toInt() and 0xFFFF
                val tagName = pool.strings.getOrNull(nameIdx) ?: ""

                val realAttrsBase = pos + 16 + attrStart
                for (i in 0 until attrCount) {
                    val aPos = realAttrsBase + i * attrSize
                    if (aPos + 20 > pos + chunkSize) break
                    buf.position(aPos)
                    buf.int // aNsIdx
                    val aNameIdx = buf.int
                    val aRawStrIdx = buf.int
                    buf.short // size
                    buf.get() // res0
                    val aType = buf.get().toInt() and 0xFF
                    val aData = buf.int
                    val aName = pool.strings.getOrNull(aNameIdx) ?: ""

                    when {
                        tagName == "manifest" && aName == "package" && !newPackageName.isNullOrBlank() -> {
                            val idx = if (aRawStrIdx in mutableStrings.indices) aRawStrIdx
                            else if (aType == TYPE_STRING && aData in mutableStrings.indices) aData else -1
                            if (idx >= 0) mutableStrings[idx] = newPackageName
                        }
                        tagName == "manifest" && aName == "versionName" && !newVersionName.isNullOrBlank() -> {
                            val idx = if (aRawStrIdx in mutableStrings.indices) aRawStrIdx
                            else if (aType == TYPE_STRING && aData in mutableStrings.indices) aData else -1
                            if (idx >= 0) {
                                mutableStrings[idx] = newVersionName
                            } else {
                                val addedIdx = mutableStrings.size
                                mutableStrings.add(newVersionName)
                                writeAttrString(buf, aPos, addedIdx)
                            }
                        }
                        tagName == "manifest" && aName == "versionCode" && newVersionCode != null -> {
                            writeAttrInt(buf, aPos, newVersionCode)
                        }
                        tagName == "application" && aName == "label" && !newAppLabel.isNullOrBlank() -> {
                            if (aType == TYPE_STRING && aData in mutableStrings.indices) {
                                mutableStrings[aData] = newAppLabel
                            } else {
                                // Was a @resource reference; append literal string and point attribute to it
                                val addedIdx = mutableStrings.size
                                mutableStrings.add(newAppLabel)
                                writeAttrString(buf, aPos, addedIdx)
                            }
                        }
                        tagName == "uses-sdk" && aName == "minSdkVersion" && newMinSdk != null -> {
                            if (aType == TYPE_INT_DEC || aType == TYPE_INT_HEX) {
                                writeAttrInt(buf, aPos, newMinSdk)
                            }
                        }
                        tagName == "uses-sdk" && aName == "targetSdkVersion" && newTargetSdk != null -> {
                            if (aType == TYPE_INT_DEC || aType == TYPE_INT_HEX) {
                                writeAttrInt(buf, aPos, newTargetSdk)
                            }
                        }
                    }
                }
            }
            pos += chunkSize
        }

        // Reassemble AXML with newly encoded string pool
        val newPoolBytes = pool.encode(mutableStrings)
        val beforePool = working.copyOfRange(0, stringPoolOffset)
        val afterPoolStart = stringPoolOffset + pool.chunkTotalSize
        val afterPool = if (afterPoolStart < fileSize) {
            working.copyOfRange(afterPoolStart, fileSize)
        } else {
            ByteArray(0)
        }

        val out = ByteArrayOutputStream(beforePool.size + newPoolBytes.size + afterPool.size)
        out.write(beforePool)
        out.write(newPoolBytes)
        out.write(afterPool)
        val result = out.toByteArray()

        // Update total AXML file size at offset 4
        ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).putInt(4, result.size)
        return result
    }

    private fun writeAttrString(buf: ByteBuffer, attrPos: Int, stringIndex: Int) {
        buf.putInt(attrPos + 8, stringIndex) // rawValue
        buf.put(attrPos + 15, TYPE_STRING.toByte())
        buf.putInt(attrPos + 16, stringIndex) // data
    }

    private fun writeAttrInt(buf: ByteBuffer, attrPos: Int, value: Int) {
        buf.putInt(attrPos + 8, -1) // rawValue = -1
        buf.put(attrPos + 15, TYPE_INT_DEC.toByte())
        buf.putInt(attrPos + 16, value)
    }

    private fun formatAttributeValue(type: Int, data: Int, rawIdx: Int, strings: List<String>): String {
        return when (type) {
            TYPE_STRING -> strings.getOrNull(data) ?: strings.getOrNull(rawIdx) ?: ""
            TYPE_REFERENCE -> "@0x${data.toUInt().toString(16).padStart(8, '0')}"
            TYPE_INT_DEC -> data.toString()
            TYPE_INT_HEX -> "0x${data.toUInt().toString(16)}"
            TYPE_INT_BOOLEAN -> if (data != 0) "true" else "false"
            TYPE_FLOAT -> java.lang.Float.intBitsToFloat(data).toString()
            TYPE_NULL -> ""
            else -> if (rawIdx in strings.indices) strings[rawIdx] else "0x${data.toUInt().toString(16)}"
        }
    }

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
}
