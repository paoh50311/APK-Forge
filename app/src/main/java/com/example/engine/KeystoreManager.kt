package com.example.engine

import android.content.Context
import com.example.i18n.CertSubjectConfig
import java.io.File
import java.security.KeyFactory
import java.security.KeyPair
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

data class SigningKeyMaterial(
    val keyPair: KeyPair,
    val certDer: ByteArray,
    val sha256Fingerprint: String,
)

class KeystoreManager(context: Context) {
    private val keystoreDir = File(context.filesDir, "keystore")
    private val privFile = File(keystoreDir, "signing_private.pk8")
    private val pubFile = File(keystoreDir, "signing_public.x509")
    private val certFile = File(keystoreDir, "signing_cert.der")

    fun loadOrCreate(subject: CertSubjectConfig): SigningKeyMaterial {
        keystoreDir.mkdirs()
        if (privFile.exists() && pubFile.exists() && certFile.exists()) {
            return runCatching {
                val kf = KeyFactory.getInstance("RSA")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(privFile.readBytes()))
                val pub = kf.generatePublic(X509EncodedKeySpec(pubFile.readBytes()))
                val cert = certFile.readBytes()
                SigningKeyMaterial(
                    keyPair = KeyPair(pub, priv),
                    certDer = cert,
                    sha256Fingerprint = Asn1DerBuilder.sha256Fingerprint(cert),
                )
            }.getOrElse { regenerate(subject) }
        }
        return regenerate(subject)
    }

    fun regenerate(subject: CertSubjectConfig): SigningKeyMaterial {
        keystoreDir.mkdirs()
        val keyPair = Asn1DerBuilder.generateRsaKeyPair(2048)
        val certDer = Asn1DerBuilder.buildSelfSignedCertificate(keyPair, subject)
        privFile.writeBytes(keyPair.private.encoded)
        pubFile.writeBytes(keyPair.public.encoded)
        certFile.writeBytes(certDer)
        return SigningKeyMaterial(
            keyPair = keyPair,
            certDer = certDer,
            sha256Fingerprint = Asn1DerBuilder.sha256Fingerprint(certDer),
        )
    }
}
