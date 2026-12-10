package com.example.engine

import com.example.i18n.CertSubjectConfig
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.SecureRandom

/**
 * Pure Kotlin ASN.1 DER encoder for generating X.509 v3 self-signed certificates
 * and PKCS#7 SignedData (CERT.RSA) blocks without sun.security.* APIs.
 */
object Asn1DerBuilder {
    // Standard OIDs
    private val OID_SHA256_WITH_RSA = intArrayOf(1, 2, 840, 113549, 1, 1, 11)
    private val OID_RSA_ENCRYPTION = intArrayOf(1, 2, 840, 113549, 1, 1, 1)
    private val OID_SHA256 = intArrayOf(2, 16, 840, 1, 101, 3, 4, 2, 1)
    private val OID_PKCS7_DATA = intArrayOf(1, 2, 840, 113549, 1, 7, 1)
    private val OID_PKCS7_SIGNED_DATA = intArrayOf(1, 2, 840, 113549, 1, 7, 2)

    private val OID_CN = intArrayOf(2, 5, 4, 3)
    private val OID_C = intArrayOf(2, 5, 4, 6)
    private val OID_O = intArrayOf(2, 5, 4, 10)
    private val OID_OU = intArrayOf(2, 5, 4, 11)

    fun generateRsaKeyPair(keySize: Int = 2048): KeyPair {
        val gen = KeyPairGenerator.getInstance("RSA")
        gen.initialize(keySize, SecureRandom())
        return gen.generateKeyPair()
    }

    fun buildSelfSignedCertificate(
        keyPair: KeyPair,
        subject: CertSubjectConfig,
    ): ByteArray {
        val serial = BigInteger(63, SecureRandom()).abs().max(BigInteger.ONE)
        val serialBytes = derInteger(serial.toByteArray())
        val sigAlgId = derSequence(derOid(OID_SHA256_WITH_RSA), derNull())
        val issuerName = buildX500Name(subject)
        val validity = derSequence(
            derUtcTime("250101000000Z"),
            derUtcTime("491231235959Z"),
        )
        val versionExplicit = derTagged(0xA0, derInteger(byteArrayOf(2)))

        val tbsCertificate = derSequence(
            versionExplicit,
            serialBytes,
            sigAlgId,
            issuerName,
            validity,
            issuerName, // self-signed: subject == issuer
            keyPair.public.encoded,
        )

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keyPair.private)
        signer.update(tbsCertificate)
        val sigBytes = signer.sign()

        val certBytes = derSequence(
            tbsCertificate,
            sigAlgId,
            derBitString(sigBytes),
        )

        // Sanity validate via Android's X.509 CertificateFactory
        CertificateFactory.getInstance("X.509")
            .generateCertificate(certBytes.inputStream()) as X509Certificate
        return certBytes
    }

    fun buildPkcs7SignedData(
        certDer: ByteArray,
        privateKey: PrivateKey,
        certSfBytes: ByteArray,
    ): ByteArray {
        val x509 = CertificateFactory.getInstance("X.509")
            .generateCertificate(certDer.inputStream()) as X509Certificate

        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(privateKey)
        signer.update(certSfBytes)
        val sfSignature = signer.sign()

        val digestAlgId = derSequence(derOid(OID_SHA256), derNull())
        val rsaAlgId = derSequence(derOid(OID_RSA_ENCRYPTION), derNull())

        val issuerBytes = x509.issuerX500Principal.encoded
        val serialDer = derInteger(x509.serialNumber.toByteArray())
        val issuerAndSerial = derSequence(issuerBytes, serialDer)

        val signerInfo = derSequence(
            derInteger(byteArrayOf(1)), // version 1
            issuerAndSerial,
            digestAlgId,
            rsaAlgId,
            derOctetString(sfSignature),
        )

        val signedData = derSequence(
            derInteger(byteArrayOf(1)), // version 1
            derSet(digestAlgId),
            derSequence(derOid(OID_PKCS7_DATA)),
            derTagged(0xA0, certDer), // [0] IMPLICIT certificates
            derSet(signerInfo),
        )

        return derSequence(
            derOid(OID_PKCS7_SIGNED_DATA),
            derTagged(0xA0, signedData),
        )
    }

    fun sha256Fingerprint(certDer: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(certDer)
        return digest.joinToString(":") { "%02X".format(it) }
    }

    private fun buildX500Name(subject: CertSubjectConfig): ByteArray {
        val rdns = mutableListOf<ByteArray>()
        val cn = subject.commonName.ifBlank { "APK Forge" }
        val org = subject.organization.ifBlank { "Studio" }
        val ou = subject.orgUnit.ifBlank { "Mobile" }
        val c = subject.country.take(2).uppercase().ifBlank { "MM" }

        rdns += derSet(derSequence(derOid(OID_C), derPrintableString(c)))
        rdns += derSet(derSequence(derOid(OID_O), derUtf8String(org)))
        rdns += derSet(derSequence(derOid(OID_OU), derUtf8String(ou)))
        rdns += derSet(derSequence(derOid(OID_CN), derUtf8String(cn)))

        return derSequence(*rdns.toTypedArray())
    }

    private fun derSequence(vararg items: ByteArray): ByteArray = derWrap(0x30, concat(*items))
    private fun derSet(vararg items: ByteArray): ByteArray = derWrap(0x31, concat(*items))
    private fun derTagged(tag: Int, content: ByteArray): ByteArray = derWrap(tag, content)
    private fun derNull(): ByteArray = byteArrayOf(0x05, 0x00)
    private fun derOctetString(bytes: ByteArray): ByteArray = derWrap(0x04, bytes)
    private fun derUtf8String(s: String): ByteArray = derWrap(0x0C, s.toByteArray(StandardCharsets.UTF_8))
    private fun derPrintableString(s: String): ByteArray = derWrap(0x13, s.toByteArray(StandardCharsets.US_ASCII))
    private fun derUtcTime(s: String): ByteArray = derWrap(0x17, s.toByteArray(StandardCharsets.US_ASCII))

    private fun derBitString(bytes: ByteArray): ByteArray {
        val padded = ByteArray(bytes.size + 1)
        padded[0] = 0
        System.arraycopy(bytes, 0, padded, 1, bytes.size)
        return derWrap(0x03, padded)
    }

    private fun derInteger(raw: ByteArray): ByteArray {
        // Ensure positive minimal two's complement representation if unsigned
        val trimmed = if (raw.size > 1 && raw[0] == 0.toByte() && (raw[1].toInt() and 0x80) == 0) {
            raw.copyOfRange(1, raw.size)
        } else {
            raw
        }
        return derWrap(0x02, trimmed)
    }

    private fun derOid(arcs: IntArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(arcs[0] * 40 + arcs[1])
        for (i in 2 until arcs.size) {
            encodeBase128(out, arcs[i])
        }
        return derWrap(0x06, out.toByteArray())
    }

    private fun encodeBase128(out: ByteArrayOutputStream, value: Int) {
        if (value == 0) {
            out.write(0)
            return
        }
        val buf = IntArray(5)
        var n = 0
        var v = value
        while (v > 0) {
            buf[n++] = v and 0x7F
            v = v ushr 7
        }
        for (i in n - 1 downTo 0) {
            val b = if (i > 0) buf[i] or 0x80 else buf[i]
            out.write(b)
        }
    }

    private fun derWrap(tag: Int, content: ByteArray): ByteArray {
        val len = content.size
        val out = ByteArrayOutputStream(len + 6)
        out.write(tag)
        when {
            len < 0x80 -> out.write(len)
            len <= 0xFF -> {
                out.write(0x81)
                out.write(len)
            }
            len <= 0xFFFF -> {
                out.write(0x82)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0x83)
                out.write((len ushr 16) and 0xFF)
                out.write((len ushr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
        return out.toByteArray()
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val total = arrays.sumOf { it.size }
        val out = ByteArray(total)
        var pos = 0
        for (arr in arrays) {
            System.arraycopy(arr, 0, out, pos, arr.size)
            pos += arr.size
        }
        return out
    }
}
