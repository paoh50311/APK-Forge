package com.example.engine

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.MessageDigest
import java.security.Signature
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Packages APK ZIP entries with Android alignment rules (STORED & 4-byte aligned
 * resources.arsc, 4096-byte aligned .so libraries), signs with APK v1 JAR signature
 * (MANIFEST.MF, CERT.SF, CERT.RSA), and injects an APK Signature Scheme v2 block.
 */
object ApkSigner {
    private const val APK_SIG_BLOCK_MAGIC = "APK Sig Block 42"
    private const val APK_SIGNATURE_SCHEME_V2_BLOCK_ID = 0x7109871a
    private const val SIG_ALG_RSA_PKCS1_V15_SHA256 = 0x0103
    private const val CHUNK_SIZE = 1024 * 1024 // 1 MB

    data class ZipSourceEntry(
        val name: String,
        val bytes: ByteArray,
        val storeUncompressed: Boolean,
    )

    fun buildAndSignApk(
        entries: List<ZipSourceEntry>,
        outputFile: File,
        keyPair: KeyPair,
        certDer: ByteArray,
    ) {
        outputFile.parentFile?.mkdirs()
        val tempZip = File(outputFile.parentFile, "${outputFile.name}.tmp")
        if (tempZip.exists()) tempZip.delete()

        val filtered = entries.filterNot {
            it.name.startsWith("META-INF/") && (
                it.name.endsWith(".SF", true) ||
                    it.name.endsWith(".RSA", true) ||
                    it.name.endsWith(".DSA", true) ||
                    it.name.endsWith(".EC", true) ||
                    it.name.equals("META-INF/MANIFEST.MF", true)
                )
        }.sortedBy { it.name }

        val sha256 = MessageDigest.getInstance("SHA-256")
        val manifestSb = StringBuilder("Manifest-Version: 1.0\r\nCreated-By: APK Forge Studio\r\n\r\n")
        val sfEntriesSb = StringBuilder()

        for (entry in filtered) {
            val digestB64 = encodeBase64(sha256.digest(entry.bytes))
            val entryBlock = "Name: ${entry.name}\r\nSHA-256-Digest: $digestB64\r\n\r\n"
            manifestSb.append(entryBlock)
            val entryBlockDigestB64 = encodeBase64(
                sha256.digest(entryBlock.toByteArray(StandardCharsets.UTF_8)),
            )
            sfEntriesSb.append("Name: ${entry.name}\r\nSHA-256-Digest: $entryBlockDigestB64\r\n\r\n")
        }

        val manifestBytes = manifestSb.toString().toByteArray(StandardCharsets.UTF_8)
        val manifestDigestB64 = encodeBase64(sha256.digest(manifestBytes))
        val sfHeader = "Signature-Version: 1.0\r\n" +
            "Created-By: APK Forge Studio\r\n" +
            "SHA-256-Digest-Manifest: $manifestDigestB64\r\n" +
            "X-Android-APK-Signed: 2\r\n\r\n"
        val certSfBytes = (sfHeader + sfEntriesSb.toString()).toByteArray(StandardCharsets.UTF_8)
        val certRsaBytes = Asn1DerBuilder.buildPkcs7SignedData(certDer, keyPair.private, certSfBytes)

        // Write aligned ZIP (v1 entries + all payload entries)
        writeAlignedZip(
            target = tempZip,
            payloadEntries = filtered,
            v1Entries = listOf(
                ZipSourceEntry("META-INF/MANIFEST.MF", manifestBytes, false),
                ZipSourceEntry("META-INF/CERT.SF", certSfBytes, false),
                ZipSourceEntry("META-INF/CERT.RSA", certRsaBytes, false),
            ),
        )

        // Inject APK Signature Scheme v2 block
        applyApkSignatureV2(tempZip, outputFile, keyPair, certDer)
        tempZip.delete()
    }

    private fun writeAlignedZip(
        target: File,
        payloadEntries: List<ZipSourceEntry>,
        v1Entries: List<ZipSourceEntry>,
    ) {
        val allEntries = v1Entries + payloadEntries
        var currentOffset = 0L
        ZipOutputStream(target.outputStream().buffered()).use { zos ->
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            for (item in allEntries) {
                val mustStore = item.storeUncompressed ||
                    item.name == "resources.arsc" ||
                    item.name.endsWith(".so")

                val entry = ZipEntry(item.name)
                entry.time = 0L

                if (mustStore) {
                    entry.method = ZipEntry.STORED
                    entry.size = item.bytes.size.toLong()
                    entry.compressedSize = item.bytes.size.toLong()
                    val crc = CRC32().apply { update(item.bytes) }
                    entry.crc = crc.value

                    val alignment = if (item.name.endsWith(".so")) 4096 else 4
                    val nameLen = item.name.toByteArray(StandardCharsets.UTF_8).size
                    // Local file header size = 30 + nameLen + extraLen
                    val dataStartWithoutExtra = currentOffset + 30 + nameLen
                    val mod = (dataStartWithoutExtra % alignment).toInt()
                    val pad = if (mod == 0) 0 else alignment - mod
                    if (pad > 0) {
                        entry.extra = ByteArray(pad)
                    }
                    zos.putNextEntry(entry)
                    zos.write(item.bytes)
                    zos.closeEntry()
                    currentOffset = dataStartWithoutExtra + pad + item.bytes.size
                } else {
                    entry.method = ZipEntry.DEFLATED
                    zos.putNextEntry(entry)
                    zos.write(item.bytes)
                    zos.closeEntry()
                    val nameLen = item.name.toByteArray(StandardCharsets.UTF_8).size
                    val compSize = entry.compressedSize.coerceAtLeast(0L)
                    // Deflated entries write a 16-byte data descriptor after compressed data
                    currentOffset += 30L + nameLen + compSize + 16L
                }
            }
        }
    }

    private fun applyApkSignatureV2(
        unsignedZip: File,
        signedOutput: File,
        keyPair: KeyPair,
        certDer: ByteArray,
    ) {
        val raf = RandomAccessFile(unsignedZip, "r")
        val fileLen = raf.length()
        val eocdSearchStart = (fileLen - 65557).coerceAtLeast(0)
        val tailLen = (fileLen - eocdSearchStart).toInt()
        val tail = ByteArray(tailLen)
        raf.seek(eocdSearchStart)
        raf.readFully(tail)

        var eocdRelative = -1
        for (i in tail.size - 22 downTo 0) {
            if (tail[i] == 0x50.toByte() &&
                tail[i + 1] == 0x4B.toByte() &&
                tail[i + 2] == 0x05.toByte() &&
                tail[i + 3] == 0x06.toByte()
            ) {
                val commentLen = (tail[i + 20].toInt() and 0xFF) or ((tail[i + 21].toInt() and 0xFF) shl 8)
                if (i + 22 + commentLen == tail.size) {
                    eocdRelative = i
                    break
                }
            }
        }
        require(eocdRelative >= 0) { "ZIP End of Central Directory not found" }

        val eocdOffset = eocdSearchStart + eocdRelative
        val eocdBytes = tail.copyOfRange(eocdRelative, tail.size)
        val eocdBuf = ByteBuffer.wrap(eocdBytes).order(ByteOrder.LITTLE_ENDIAN)
        val cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
        val cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL

        // Compute Section 1 (entries), Section 3 (central directory), Section 4 (EOCD with cdOffset)
        val contentDigest = computeApkV2Sha256Digest(raf, cdOffset, cdSize, eocdOffset, eocdBytes)
        val sigBlock = buildApkSigningBlockV2(contentDigest, keyPair, certDer)

        // Write output: [0..cdOffset) + sigBlock + [cdOffset..eocdOffset) + patched EOCD
        signedOutput.outputStream().buffered().use { out ->
            val buf = ByteArray(64 * 1024)
            raf.seek(0)
            var remaining = cdOffset
            while (remaining > 0) {
                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                val read = raf.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }

            out.write(sigBlock)

            raf.seek(cdOffset)
            remaining = eocdOffset - cdOffset
            while (remaining > 0) {
                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                val read = raf.read(buf, 0, toRead)
                if (read <= 0) break
                out.write(buf, 0, read)
                remaining -= read
            }

            val patchedEocd = eocdBytes.copyOf()
            ByteBuffer.wrap(patchedEocd).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(16, (cdOffset + sigBlock.size).toInt())
            out.write(patchedEocd)
        }
        raf.close()
    }

    private fun computeApkV2Sha256Digest(
        raf: RandomAccessFile,
        cdOffset: Long,
        cdSize: Long,
        eocdOffset: Long,
        eocdBytes: ByteArray,
    ): ByteArray {
        val chunkDigests = mutableListOf<ByteArray>()
        chunkDigests += digestFileSectionChunks(raf, 0L, cdOffset)
        chunkDigests += digestFileSectionChunks(raf, cdOffset, cdSize)
        chunkDigests += digestByteArrayChunks(eocdBytes)

        val topLevel = ByteBuffer.allocate(5 + chunkDigests.size * 32).order(ByteOrder.LITTLE_ENDIAN)
        topLevel.put(0x5a.toByte())
        topLevel.putInt(chunkDigests.size)
        for (d in chunkDigests) {
            topLevel.put(d)
        }
        return MessageDigest.getInstance("SHA-256").digest(topLevel.array())
    }

    private fun digestFileSectionChunks(
        raf: RandomAccessFile,
        startOffset: Long,
        length: Long,
    ): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        val sha256 = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        var pos = startOffset
        var remaining = length
        if (remaining == 0L) return result

        raf.seek(pos)
        while (remaining > 0) {
            val chunkLen = minOf(remaining, CHUNK_SIZE.toLong()).toInt()
            sha256.reset()
            val prefix = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            prefix.put(0xa5.toByte())
            prefix.putInt(chunkLen)
            sha256.update(prefix.array())

            var chunkRem = chunkLen
            while (chunkRem > 0) {
                val read = raf.read(buf, 0, minOf(chunkRem, buf.size))
                if (read <= 0) break
                sha256.update(buf, 0, read)
                chunkRem -= read
            }
            result.add(sha256.digest())
            pos += chunkLen
            remaining -= chunkLen
        }
        return result
    }

    private fun digestByteArrayChunks(data: ByteArray): List<ByteArray> {
        val result = mutableListOf<ByteArray>()
        val sha256 = MessageDigest.getInstance("SHA-256")
        var offset = 0
        while (offset < data.size) {
            val chunkLen = minOf(data.size - offset, CHUNK_SIZE)
            sha256.reset()
            val prefix = ByteBuffer.allocate(5).order(ByteOrder.LITTLE_ENDIAN)
            prefix.put(0xa5.toByte())
            prefix.putInt(chunkLen)
            sha256.update(prefix.array())
            sha256.update(data, offset, chunkLen)
            result.add(sha256.digest())
            offset += chunkLen
        }
        return result
    }

    private fun buildApkSigningBlockV2(
        contentDigest: ByteArray,
        keyPair: KeyPair,
        certDer: ByteArray,
    ): ByteArray {
        val digestEntry = lengthPrefixed {
            putInt(SIG_ALG_RSA_PKCS1_V15_SHA256)
            putLengthPrefixed(contentDigest)
        }
        val digestsList = lengthPrefixed { put(digestEntry) }
        val certsList = lengthPrefixed { putLengthPrefixed(certDer) }
        val attrsList = ByteArray(4) // 0 length

        val signedData = ByteArrayOutputStream().apply {
            write(digestsList)
            write(certsList)
            write(attrsList)
        }.toByteArray()

        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(keyPair.private)
            update(signedData)
        }.sign()

        val sigEntry = lengthPrefixed {
            putInt(SIG_ALG_RSA_PKCS1_V15_SHA256)
            putLengthPrefixed(sig)
        }
        val signaturesList = lengthPrefixed { put(sigEntry) }
        val pubKeyBytes = keyPair.public.encoded

        val signerBytes = ByteArrayOutputStream().apply {
            writeLengthPrefixed(this, signedData)
            writeLengthPrefixed(this, signaturesList)
            writeLengthPrefixed(this, pubKeyBytes)
        }.toByteArray()

        val signersList = lengthPrefixed { putLengthPrefixed(signerBytes) }
        val schemeV2Value = lengthPrefixed { put(signersList) }.dropFirst4()

        // Pair: uint64 pairSize + uint32 id + valueBytes
        val pairSize = 4L + schemeV2Value.size.toLong()
        val pairsSize = 8L + pairSize
        // Block size = pairs + uint64 sizeOfBlock + 16-byte magic
        val blockSizeAfterFirst8 = pairsSize + 8L + 16L
        val totalBlockSize = 8L + blockSizeAfterFirst8

        val block = ByteBuffer.allocate(totalBlockSize.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        block.putLong(blockSizeAfterFirst8)
        block.putLong(pairSize)
        block.putInt(APK_SIGNATURE_SCHEME_V2_BLOCK_ID)
        block.put(schemeV2Value)
        block.putLong(blockSizeAfterFirst8)
        block.put(APK_SIG_BLOCK_MAGIC.toByteArray(StandardCharsets.US_ASCII))
        return block.array()
    }

    private fun lengthPrefixed(block: ByteBufferHelper.() -> Unit): ByteArray {
        val helper = ByteBufferHelper()
        helper.block()
        val payload = helper.toByteArray()
        val out = ByteBuffer.allocate(4 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(payload.size)
        out.put(payload)
        return out.array()
    }

    private fun ByteArray.dropFirst4(): ByteArray = copyOfRange(4, size)

    private fun writeLengthPrefixed(out: ByteArrayOutputStream, bytes: ByteArray) {
        val len = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(bytes.size).array()
        out.write(len)
        out.write(bytes)
    }

    private class ByteBufferHelper {
        private val out = ByteArrayOutputStream()

        fun putInt(v: Int) {
            val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
            out.write(b)
        }

        fun put(bytes: ByteArray) {
            out.write(bytes)
        }

        fun putLengthPrefixed(bytes: ByteArray) {
            putInt(bytes.size)
            out.write(bytes)
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private val b64Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

    private fun encodeBase64(data: ByteArray): String {
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i++].toInt() and 0xFF
            val hasB1 = i < data.size
            val b1 = if (hasB1) data[i++].toInt() and 0xFF else 0
            val hasB2 = i < data.size
            val b2 = if (hasB2) data[i++].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(b64Chars[(triple ushr 18) and 0x3F])
            out.append(b64Chars[(triple ushr 12) and 0x3F])
            out.append(if (hasB1) b64Chars[(triple ushr 6) and 0x3F] else '=')
            out.append(if (hasB2) b64Chars[triple and 0x3F] else '=')
        }
        return out.toString()
    }
}
