package com.devdeck.app.connection

import java.net.URI
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

internal object ConnectionSecurity {
    fun validateBaseUrl(value: String, allowDevLoopback: Boolean, debug: Boolean) {
        val uri = URI(value)
        require(uri.userInfo == null && uri.query == null && uri.fragment == null && uri.path.isEmpty()) {
            "Server address must be an origin URL"
        }
        require(uri.port == -1 || uri.port in 1..65535) { "Invalid server port" }
        if (uri.scheme == "https" && !uri.host.isNullOrBlank()) return
        if (allowDevLoopback && debug && uri.scheme == "http" && uri.host in setOf("127.0.0.1", "localhost")) return
        throw IllegalArgumentException("Use HTTPS for server connections")
    }

    fun normalizeFingerprint(value: String): String {
        val upper = value.trim().uppercase()
        return if (upper.startsWith("SPKI:")) "SPKI:" + upper.removePrefix("SPKI:").replace(Regex("[:\\s]"), "") else upper.replace(Regex("[:\\s]"), "")
    }
    fun validateFingerprint(value: String) {
        require(normalizeFingerprint(value).matches(Regex("(SPKI:)?[A-F0-9]{64}"))) { "Expected a SHA-256 certificate fingerprint" }
    }
}

internal class PairedServerTrustManager(expected: String) : X509TrustManager {
    private val fingerprint = ConnectionSecurity.normalizeFingerprint(expected).also { ConnectionSecurity.validateFingerprint(it) }
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
        throw CertificateException("Client-certificate authentication is not supported")
    }
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        if (chain.isEmpty()) throw CertificateException("Empty certificate chain")
        chain.first().checkValidity()
        val usage = chain.first().extendedKeyUsage
        if (usage != null && "1.3.6.1.5.5.7.3.1" !in usage)
            throw CertificateException("Certificate is not valid for TLS server authentication")
        val actual = MessageDigest.getInstance("SHA-256").digest(if (fingerprint.startsWith("SPKI:")) chain.first().publicKey.encoded else chain.first().encoded)
            .joinToString("") { "%02X".format(it) }
        if (!MessageDigest.isEqual(actual.toByteArray(), fingerprint.removePrefix("SPKI:").toByteArray()))
            throw CertificateException("Server certificate fingerprint does not match the paired computer")
        // OkHttp's default hostname verifier remains enabled in addition to this provisioned leaf pin.
    }
}

internal class StreamGeneration {
    @Volatile private var generation = 0L
    @Synchronized fun advance(): Long { generation += 1; return generation }
    fun isCurrent(value: Long): Boolean = generation == value
}
