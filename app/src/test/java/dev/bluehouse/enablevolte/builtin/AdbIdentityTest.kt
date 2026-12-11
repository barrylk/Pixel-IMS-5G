package dev.bluehouse.enablevolte.builtin

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.cert.X509Certificate
import java.util.Date

class AdbIdentityTest {
    private val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    @Test
    fun certificateIsValidAndCarriesTheKey() {
        val certificate = AdbIdentity.parse(AdbIdentity.selfSigned(pair)) as X509Certificate
        certificate.verify(pair.public)
        certificate.checkValidity()
        assertArrayEquals(pair.public.encoded, certificate.publicKey.encoded)
        assertEquals("CN=Pixel IMS 5G", certificate.subjectX500Principal.name)
    }

    @Test
    fun certificateOutlivesThePhoneAndToleratesAWrongClock() {
        val now = 1_796_000_000_000L
        val certificate = AdbIdentity.parse(AdbIdentity.selfSigned(pair, now)) as X509Certificate
        assertTrue(certificate.notBefore.before(Date(now - 60_000)))
        assertTrue(certificate.notAfter.after(Date(now + 20L * 365 * 24 * 60 * 60 * 1000)))
    }

    @Test
    fun startCommandIsDetachedAndNamesTheServerClass() {
        val command = HelperLink.startCommand("/data/app/x/base.apk", "com.example", 10123, 45000, "t")
        assertTrue(command.startsWith("CLASSPATH=/data/app/x/base.apk setsid app_process"))
        assertTrue(command.contains("dev.bluehouse.enablevolte.builtin.BuiltInServer com.example 10123 45000 t "))
        assertTrue(command.endsWith("</dev/null >/dev/null 2>&1 &"))
    }
}
