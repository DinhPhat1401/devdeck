package com.devdeck.app.connection

import androidx.test.platform.app.InstrumentationRegistry
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext

class PairingProtocolTest {
    @Test fun qrDecoderRejectsMalformedExpiredAndUntrustedProvisioning() {
        val id = "00000000-0000-0000-0000-000000000001"
        val expiry = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.ROOT).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
        val valid = JSONObject().put("version", 2).put("sessionId", id).put("pairingCode", "A".repeat(43))
            .put("expiresAt", expiry.format(java.util.Date(System.currentTimeMillis() + 110_000)))
            .put("serverId", id).put("serverName", "Isolated Host").put("hostname", "devdeck-${id.replace("-", "")}.local")
            .put("certificateSha256", "SPKI:" + "AB".repeat(32)).put("usbPort", 18444).put("wifiPort", 18443).put("wifiAddress", "")
        PairingPayload.parse(valid.toString())
        val invalid = listOf(
            JSONObject(valid.toString()).put("version", 1), JSONObject(valid.toString()).put("version", "2"),
            JSONObject(valid.toString()).put("hostname", "spoofed.local"), JSONObject(valid.toString()).put("wifiAddress", "8.8.8.8"),
            JSONObject(valid.toString()).put("certificateSha256", "AB".repeat(32)), JSONObject(valid.toString()).put("pairingCode", "123456"),
            JSONObject(valid.toString()).put("token", "must-never-be-in-qr"), JSONObject(valid.toString()).put("usbPort", 5037),
            JSONObject(valid.toString()).put("expiresAt", "2000-01-01T00:00:00Z"))
        for (value in invalid) assertThrows(Exception::class.java) { PairingPayload.parse(value.toString()) }
        assertThrows(Exception::class.java) { PairingPayload.parse("x".repeat(8193)) }
    }
    @Test fun isolatedTlsPairingRequiresApprovalRotatesAndRevokesAcrossRoutes() {
        val encoded = InstrumentationRegistry.getArguments().getString("devdeckProvisioning")
        assumeTrue("Requires the explicitly started isolated Windows TLS fixture", encoded != null)
        val qr = PairingPayload.parse(String(android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP), Charsets.UTF_8))
        val pin = qr.getString("certificateSha256")
        fun client(expected: String): OkHttpClient {
            val trust = PairedServerTrustManager(expected)
            val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), java.security.SecureRandom()) }
            return OkHttpClient.Builder().sslSocketFactory(ssl.socketFactory, trust)
                .dns(object : Dns { override fun lookup(hostname: String): List<InetAddress> = listOf(InetAddress.getByName("127.0.0.1")) }).retryOnConnectionFailure(false)
                .connectTimeout(3, TimeUnit.SECONDS).callTimeout(5, TimeUnit.SECONDS).followRedirects(false).build()
        }
        val http = client(pin)
        val base = "https://" + qr.getString("hostname") + ":" + qr.getInt("usbPort")
        val json = "application/json".toMediaType()
        fun send(path: String, body: JSONObject? = null, token: String? = null): Pair<Int, JSONObject> {
            val request = Request.Builder().url(base + "/api/v1/" + path)
            if (token != null) request.header("Authorization", "Bearer $token")
            if (body != null) request.post(body.toString().toRequestBody(json))
            http.newCall(request.build()).execute().use { return it.code to JSONObject(it.body?.string().orEmpty()) }
        }
        try {
            assertThrows(Exception::class.java) { client("SPKI:" + "00".repeat(32)).newCall(Request.Builder().url(base + "/api/v1/health").build()).execute().close() }
            assertThrows(Exception::class.java) { http.newCall(Request.Builder().url("https://hostname-mismatch.invalid:" + qr.getInt("usbPort") + "/api/v1/health").build()).execute().close() }
            assertEquals(401, send("connection/status").first)
            val begin = send("pairing/exchange", JSONObject().put("sessionId", qr.getString("sessionId")).put("pairingCode", qr.getString("pairingCode"))
                .put("deviceName", "Isolated Android security test").put("requestedProfile", "FULL_CONTROL"))
            assertEquals(200, begin.first)
            val pending = begin.second.getJSONObject("data"); assertFalse(pending.has("token"))
            val claim = JSONObject().put("requestId", pending.getString("requestId")).put("ticket", pending.getString("ticket"))
            var grant: JSONObject? = null
            repeat(45) {
                if (grant == null) {
                    val response = send("pairing/claim", claim)
                    assertEquals(200, response.first)
                    val data = response.second.getJSONObject("data")
                    if (data.optString("state") == "PENDING") { assertFalse(data.has("token")); Thread.sleep(500) }
                    else grant = data
                }
            }
            assertNotNull("Isolated Windows owner fixture must approve the pending phone", grant)
            val approved = grant!!
            assertEquals("MONITOR_ONLY", approved.getString("profile"))
            assertEquals(410, send("pairing/claim", claim).first)
            val token = approved.getString("token")
            val status = send("connection/status", token = token)
            assertEquals(200, status.first)
            assertEquals("UNAVAILABLE_GLOBAL_TUNNEL_ONLY", status.second.getJSONObject("data").getString("usbClientAttribution"))
            val control = Request.Builder().url(base + "/api/v1/audio/volume").header("Authorization", "Bearer $token")
                .put(JSONObject().put("volume", 30).toString().toRequestBody(json)).build()
            http.newCall(control).execute().use { assertEquals(403, it.code) }
            val refresh = JSONObject().put("deviceId", approved.getString("deviceId")).put("refreshToken", approved.getString("refreshToken"))
            val rotated = send("pairing/refresh", refresh)
            assertEquals(200, rotated.first); assertEquals(401, send("pairing/refresh", refresh).first)
            assertEquals(401, send("connection/status", token = token).first)
            val renewed = rotated.second.getJSONObject("data")
            val revoke = send("pairing/self/revoke", JSONObject(), renewed.getString("token")); assertEquals(200, revoke.first)
            assertEquals(401, send("connection/status", token = renewed.getString("token")).first)
            assertEquals(401, send("pairing/refresh", JSONObject().put("deviceId", approved.getString("deviceId")).put("refreshToken", renewed.getString("refreshToken"))).first)
        } finally { http.dispatcher.cancelAll(); http.connectionPool.evictAll(); http.dispatcher.executorService.shutdown() }
    }
}
