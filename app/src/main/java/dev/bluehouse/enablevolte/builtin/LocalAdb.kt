package dev.bluehouse.enablevolte.builtin

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.ASN1EncodableVector
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERNull
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

/** The identity this phone's Wireless debugging list shows as "Pixel IMS 5G". */
internal class AdbIdentity(val privateKey: PrivateKey, val certificate: Certificate) {
    companion object {
        private const val YEARS_30_MS = 30L * 365 * 24 * 60 * 60 * 1000

        /** Kept out of backups: the key is worth something only on the phone that paired with it. */
        @Synchronized
        fun load(context: Context): AdbIdentity {
            val dir = File(context.noBackupFilesDir, "adb").apply { mkdirs() }
            val keyFile = File(dir, "key.pk8")
            val certFile = File(dir, "cert.der")
            return runCatching { read(keyFile, certFile) }.getOrElse {
                val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
                keyFile.writeBytes(pair.private.encoded)
                certFile.writeBytes(selfSigned(pair))
                read(keyFile, certFile)
            }
        }

        private fun read(keyFile: File, certFile: File) = AdbIdentity(
            KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes())),
            parse(certFile.readBytes()),
        )

        fun parse(der: ByteArray): Certificate = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream())

        /** ADB only looks at the public key, so the certificate is the plainest valid one. */
        fun selfSigned(pair: KeyPair, now: Long = System.currentTimeMillis()): ByteArray {
            val name = X500Name("CN=Pixel IMS 5G")
            val algorithm = AlgorithmIdentifier(PKCSObjectIdentifiers.sha256WithRSAEncryption, DERNull.INSTANCE)
            val body = V3TBSCertificateGenerator().apply {
                setSerialNumber(ASN1Integer(BigInteger.valueOf(now)))
                setIssuer(name)
                setSubject(name)
                // A day early, so a phone whose clock is corrected backwards still accepts it.
                setStartDate(Time(Date(now - 24L * 60 * 60 * 1000)))
                setEndDate(Time(Date(now + YEARS_30_MS)))
                setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(pair.public.encoded))
                setSignature(algorithm)
            }.generateTBSCertificate()
            val signature = Signature.getInstance("SHA256withRSA").run {
                initSign(pair.private)
                update(body.getEncoded("DER"))
                sign()
            }
            val parts = ASN1EncodableVector().apply {
                add(body)
                add(algorithm)
                add(DERBitString(signature))
            }
            return DERSequence(parts).getEncoded("DER")
        }
    }
}

/** Talks to the ADB daemon of the phone the app runs on, and to no other host. */
internal class LocalAdb(context: Context) : AbsAdbConnectionManager() {
    private val identity = AdbIdentity.load(context)

    init {
        api = Build.VERSION.SDK_INT
        hostAddress = HOST
        setTimeout(10, TimeUnit.SECONDS)
        isThrowOnUnauthorised = true
    }

    override fun getPrivateKey(): PrivateKey = identity.privateKey

    override fun getCertificate(): Certificate = identity.certificate

    override fun getDeviceName(): String = "Pixel IMS 5G"

    /** Runs one shell command and returns what it printed. */
    fun shell(command: String): String =
        openStream("shell:$command").use { stream -> stream.openInputStream().bufferedReader().readText() }

    companion object {
        const val HOST = "127.0.0.1"
    }
}
