package com.example

import com.example.engine.ApkSigner
import com.example.engine.ArscCodec
import com.example.engine.Asn1DerBuilder
import com.example.engine.AxmlCodec
import com.example.engine.DexInspector
import com.example.engine.ParsedStringPool
import com.example.i18n.AppLanguage
import com.example.i18n.CertSubjectConfig
import com.example.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

class ApkEngineTest {
    @Test
    fun allFourLanguagesHaveNonBlankStrings() {
        AppLanguage.entries.forEach { lang ->
            val s = stringsFor(lang)
            assertTrue(s.appTitle.isNotBlank())
            assertTrue(s.heroHeadline.isNotBlank())
            assertTrue(s.buildAndSignButton.isNotBlank())
            assertTrue(s.builderTitle.isNotBlank())
        }
    }

    @Test
    fun stringPoolRoundTripUtf8AndUtf16WithMultilingualScripts() {
        val original = listOf("manifest", "package", "မြန်မာအက်ပ်", "ပအိုဝ်ႏအဲပ်", "แอปภาษาไทย")

        val utf8Pool = ParsedStringPool(
            strings = original,
            flags = ParsedStringPool.FLAG_UTF8,
            styleCount = 0,
            stylesRawBytes = ByteArray(0),
            chunkTotalSize = 0,
        )
        val encodedUtf8 = utf8Pool.encode(original)
        val decodedUtf8 = ParsedStringPool.parse(encodedUtf8, 0)
        assertEquals(original, decodedUtf8.strings)

        val utf16Pool = ParsedStringPool(
            strings = original,
            flags = 0,
            styleCount = 0,
            stylesRawBytes = ByteArray(0),
            chunkTotalSize = 0,
        )
        val encodedUtf16 = utf16Pool.encode(original)
        val decodedUtf16 = ParsedStringPool.parse(encodedUtf16, 0)
        assertEquals(original, decodedUtf16.strings)
    }

    @Test
    fun axmlParseAndPatchUpdatesIdentityCleanly() {
        val sampleAxml = buildMinimalSampleAxml()
        val parsed = AxmlCodec.parse(sampleAxml)
        assertEquals("com.demo.orig", parsed.packageName)
        assertEquals("Demo", parsed.appLabel)
        assertEquals("1.0", parsed.versionName)
        assertEquals(1, parsed.versionCode)

        val patchedBytes = AxmlCodec.patch(
            axmlBytes = sampleAxml,
            newAppLabel = "ပအိုဝ်ႏ Studio",
            newPackageName = "com.craft.pao.studio",
            newVersionName = "2.5.0",
            newVersionCode = 25,
        )
        val reparsed = AxmlCodec.parse(patchedBytes)
        assertEquals("com.craft.pao.studio", reparsed.packageName)
        assertEquals("ပအိုဝ်ႏ Studio", reparsed.appLabel)
        assertEquals("2.5.0", reparsed.versionName)
        assertEquals(25, reparsed.versionCode)
    }

    @Test
    fun arscReadAndPatchStringsRoundTrip() {
        val pool = ParsedStringPool(
            strings = listOf("Old Title", "Settings"),
            flags = ParsedStringPool.FLAG_UTF8,
            styleCount = 0,
            stylesRawBytes = ByteArray(0),
            chunkTotalSize = 0,
        ).encode(listOf("Old Title", "Settings"))

        val totalSize = 12 + pool.size
        val arsc = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0002.toShort())
            putShort(12.toShort())
            putInt(totalSize)
            putInt(1) // packageCount
            put(pool)
        }.array()

        val read = ArscCodec.readStrings(arsc)
        assertEquals(2, read.size)
        assertEquals("Old Title", read[0].value)

        val patched = ArscCodec.patchStrings(arsc, mapOf(0 to "မြန်မာ ခေါင်းစဉ်သစ်"))
        val reread = ArscCodec.readStrings(patched)
        assertEquals("မြန်မာ ခေါင်းစဉ်သစ်", reread[0].value)
        assertEquals("Settings", reread[1].value)
    }

    @Test
    fun signerProducesValidCertificateAndV1V2SignedApk() {
        val keyPair = Asn1DerBuilder.generateRsaKeyPair(2048)
        val certDer = Asn1DerBuilder.buildSelfSignedCertificate(
            keyPair,
            CertSubjectConfig("Test Signer", "Forge", "Mobile", "MM"),
        )
        assertTrue(certDer.isNotEmpty())
        assertTrue(Asn1DerBuilder.sha256Fingerprint(certDer).contains(":"))

        val tmpOut = File.createTempFile("signed_test_", ".apk")
        try {
            val sampleAxml = buildMinimalSampleAxml()
            ApkSigner.buildAndSignApk(
                entries = listOf(
                    ApkSigner.ZipSourceEntry("AndroidManifest.xml", sampleAxml, false),
                    ApkSigner.ZipSourceEntry("assets/hello.txt", "မင်္ဂလာပါ".toByteArray(), false),
                ),
                outputFile = tmpOut,
                keyPair = keyPair,
                certDer = certDer,
            )

            assertTrue(tmpOut.exists() && tmpOut.length() > 0)
            ZipFile(tmpOut).use { zip ->
                assertTrue(zip.getEntry("META-INF/MANIFEST.MF") != null)
                assertTrue(zip.getEntry("META-INF/CERT.SF") != null)
                assertTrue(zip.getEntry("META-INF/CERT.RSA") != null)
                assertTrue(zip.getEntry("AndroidManifest.xml") != null)
                assertTrue(zip.getEntry("assets/hello.txt") != null)
            }
            val raw = tmpOut.readBytes()
            val rawAscii = String(raw, Charsets.US_ASCII)
            assertTrue(rawAscii.contains("APK Sig Block 42"))
        } finally {
            tmpOut.delete()
        }
    }

    @Test
    fun dexInspectorParsesHeaderCounts() {
        val fakeDex = ByteArray(112)
        val magic = "dex\n035\u0000".toByteArray(Charsets.US_ASCII)
        System.arraycopy(magic, 0, fakeDex, 0, magic.size)
        val buf = ByteBuffer.wrap(fakeDex).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(56, 320) // stringIdsSize
        buf.putInt(88, 140) // methodIdsSize
        buf.putInt(96, 25)  // classDefsSize

        val summary = DexInspector.inspectDexBytes(listOf(fakeDex))
        assertEquals(1, summary.dexFilesCount)
        assertEquals(320, summary.totalStrings)
        assertEquals(140, summary.totalMethods)
        assertEquals(25, summary.totalClasses)
    }

    private fun buildMinimalSampleAxml(): ByteArray {
        val strings = listOf(
            "http://schemas.android.com/apk/res/android",
            "android",
            "manifest",
            "package",
            "com.demo.orig",
            "versionCode",
            "versionName",
            "1.0",
            "application",
            "label",
            "Demo",
        )
        val poolBytes = ParsedStringPool(
            strings = strings,
            flags = ParsedStringPool.FLAG_UTF8,
            styleCount = 0,
            stylesRawBytes = ByteArray(0),
            chunkTotalSize = 0,
        ).encode(strings)

        // StartTag <manifest package="com.demo.orig" versionCode=1 versionName="1.0">
        val manifestAttrs = buildStartTag(
            nsIdx = -1,
            nameIdx = 2,
            attrs = listOf(
                AttrSpec(-1, 3, 4, 0x03, 4), // package
                AttrSpec(0, 5, -1, 0x10, 1), // versionCode
                AttrSpec(0, 6, 7, 0x03, 7),  // versionName
            ),
        )
        val appAttrs = buildStartTag(
            nsIdx = -1,
            nameIdx = 8,
            attrs = listOf(
                AttrSpec(0, 9, 10, 0x03, 10), // label
            ),
        )
        val endApp = buildEndTag(-1, 8)
        val endManifest = buildEndTag(-1, 2)

        val body = ByteArrayOutputStream().apply {
            write(poolBytes)
            write(manifestAttrs)
            write(appAttrs)
            write(endApp)
            write(endManifest)
        }.toByteArray()

        val total = 8 + body.size
        return ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0003.toShort())
            putShort(8.toShort())
            putInt(total)
            put(body)
        }.array()
    }

    private data class AttrSpec(
        val nsIdx: Int,
        val nameIdx: Int,
        val rawStrIdx: Int,
        val type: Int,
        val data: Int,
    )

    private fun buildStartTag(nsIdx: Int, nameIdx: Int, attrs: List<AttrSpec>): ByteArray {
        val size = 36 + attrs.size * 20
        return ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0102.toShort())
            putShort(16.toShort())
            putInt(size)
            putInt(1) // lineNumber
            putInt(-1) // comment
            putInt(nsIdx)
            putInt(nameIdx)
            putShort(20.toShort()) // attrStart
            putShort(20.toShort()) // attrSize
            putShort(attrs.size.toShort())
            putShort(0.toShort())
            putShort(0.toShort())
            putShort(0.toShort())
            for (a in attrs) {
                putInt(a.nsIdx)
                putInt(a.nameIdx)
                putInt(a.rawStrIdx)
                putShort(8.toShort())
                put(0.toByte())
                put(a.type.toByte())
                putInt(a.data)
            }
        }.array()
    }

    private fun buildEndTag(nsIdx: Int, nameIdx: Int): ByteArray {
        return ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).apply {
            putShort(0x0103.toShort())
            putShort(16.toShort())
            putInt(24)
            putInt(1)
            putInt(-1)
            putInt(nsIdx)
            putInt(nameIdx)
        }.array()
    }
}
