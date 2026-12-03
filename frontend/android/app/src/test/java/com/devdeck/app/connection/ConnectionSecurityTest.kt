package com.devdeck.app.connection

import org.junit.Assert.*
import org.junit.Test
import java.security.MessageDigest
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

class ConnectionSecurityTest {
    @Test fun releaseRejectsCleartextEvenIfCallerRequestsDevelopmentException() {
        assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateBaseUrl("http://127.0.0.1:10000", true, false) }
        ConnectionSecurity.validateBaseUrl("https://127.0.0.1:8444", true, false)
    }
    @Test fun debugExceptionIsStrictlyLoopbackAndCannotEnableWifiHttp() {
        ConnectionSecurity.validateBaseUrl("http://localhost:10000", true, true)
        assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateBaseUrl("http://192.168.1.2:10000", true, true) }
        assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateBaseUrl("http://127.0.0.1:10000", false, true) }
    }
    @Test fun serverUrlMustBeAnOriginWithoutCredentialsPathQueryOrFragment() {
        for (url in listOf("https://user:password@host", "https://host/path", "https://host?token=x", "https://host#x", "https://host:99999"))
            assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateBaseUrl(url, false, false) }
    }
    @Test fun fingerprintAcceptsFormattedSha256AndRejectsMalformedInput() {
        ConnectionSecurity.validateFingerprint("ab:".repeat(31) + "ab")
        assertEquals("AB".repeat(32), ConnectionSecurity.normalizeFingerprint("ab:".repeat(31) + "ab"))
        assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateFingerprint("a".repeat(63)) }
        assertThrows(IllegalArgumentException::class.java) { ConnectionSecurity.validateFingerprint("gg" + "a".repeat(64)) }
    }
    @Test fun pinnedTrustAcceptsOnlyProvisionedValidLeaf() {
        val certificate = certificate("server-valid.cer")
        PairedServerTrustManager(fingerprint(certificate)).checkServerTrusted(arrayOf(certificate), "RSA")
        assertThrows(java.security.cert.CertificateException::class.java) {
            PairedServerTrustManager("00".repeat(32)).checkServerTrusted(arrayOf(certificate), "RSA")
        }
    }
    @Test fun expiredCertificateAndEmptyChainAreRejectedEvenWithMatchingPin() {
        val certificate = certificate("server-expired.cer")
        val trust = PairedServerTrustManager(fingerprint(certificate))
        assertThrows(java.security.cert.CertificateException::class.java) { trust.checkServerTrusted(arrayOf(certificate), "RSA") }
        assertThrows(java.security.cert.CertificateException::class.java) { trust.checkServerTrusted(emptyArray(), "RSA") }
    }
    @Test fun oldStreamEpochCannotDeliverOrReconnectAfterSwitchOrPause() {
        val streams = StreamGeneration()
        val usb = streams.advance()
        assertTrue(streams.isCurrent(usb))
        val wifi = streams.advance()
        assertFalse(streams.isCurrent(usb))
        assertTrue(streams.isCurrent(wifi))
        streams.advance() // pause/destroy invalidates delayed callbacks.
        assertFalse(streams.isCurrent(wifi))
    }
    @Test fun publicKeyPinIsProvisionedExplicitlyAndNeverAcceptsAnotherKey() {
        val certificate = certificate("server-valid.cer")
        val pin = "SPKI:" + MessageDigest.getInstance("SHA-256").digest(certificate.publicKey.encoded).joinToString("") { "%02X".format(it) }
        assertEquals(pin, ConnectionSecurity.normalizeFingerprint(pin.lowercase()))
        PairedServerTrustManager(pin).checkServerTrusted(arrayOf(certificate), "RSA")
        assertThrows(java.security.cert.CertificateException::class.java) {
            PairedServerTrustManager("SPKI:" + "00".repeat(32)).checkServerTrusted(arrayOf(certificate), "RSA")
        }
    }
    @Test fun pairingExpiryAndEndpointHintsAreStrictAndDoNotGrantTrust() {
        assertTrue(PairingPayload.expiry("2030-01-01T00:00:00.123456Z") > 0)
        for (value in listOf("2030-99-01T00:00:00Z", "tomorrow", "2030-01-01T00:00:00+07:00"))
            assertThrows(Exception::class.java) { PairingPayload.expiry(value) }
        for (value in listOf("192.168.1.1", "10.2.3.4", "172.16.1.1", "fd00::1")) assertTrue(PairingPayload.privateAddress(value))
        for (value in listOf("8.8.8.8", "127.0.0.1", "host.local", "192.168.1.999", "172.32.0.1")) assertFalse(PairingPayload.privateAddress(value))
    }
    private fun certificate(name: String): X509Certificate = javaClass.getResourceAsStream("/$name").use {
        CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
    }
    private fun fingerprint(certificate: X509Certificate) = MessageDigest.getInstance("SHA-256").digest(certificate.encoded)
        .joinToString("") { "%02X".format(it) }
}
