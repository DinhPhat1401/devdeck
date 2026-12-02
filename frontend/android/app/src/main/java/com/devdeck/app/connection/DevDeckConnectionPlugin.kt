package com.devdeck.app.connection

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.devdeck.app.BuildConfig
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import java.security.cert.CertificateException
import java.security.cert.X509Certificate

@CapacitorPlugin(name = "DevDeckConnection")
class DevDeckConnectionPlugin : Plugin() {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val main = Handler(Looper.getMainLooper())
    private val secretBox by lazy { SecretBox(context) }
    private var telemetry: EventSource? = null
    private var telemetryGeneration = 0L
    private var clientGeneration = 0L
    private var lastEventId = ""
    private var retryMs = 1_000L
    private var streamRoute = ""
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun load() {
        super.load()
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { publishWifiState() }
            override fun onLost(network: Network) { publishWifiState() }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) { publishWifiState() }
        }
        networkCallback = callback
        manager.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), callback)
    }

    override fun handleOnDestroy() {
        stopStream()
        networkCallback?.let { callback ->
            (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(callback)
        }
        networkCallback = null
        super.handleOnDestroy()
    }

    @PluginMethod
    fun inspect(call: PluginCall) {
        val saved = readConfig()
        val wifi = wifiNetwork()
        val result = JSObject()
        result.put("paired", saved?.optString("token")?.isNotBlank() == true)
        result.put("serverId", saved?.optString("serverId"))
        result.put("serverName", saved?.optString("serverName"))
        result.put("wifiBaseUrl", saved?.optString("wifiBaseUrl"))
        result.put("usbBaseUrl", saved?.optString("usbBaseUrl"))
        result.put("preference", saved?.optString("preference") ?: "AUTO_USB_FIRST")
        result.put("wifiAvailable", wifi != null)
        call.resolve(result)
    }

    @PluginMethod
    fun setPreference(call: PluginCall) {
        val preference = call.getString("preference") ?: return call.reject("Connection preference required")
        if (preference !in setOf("AUTO_USB_FIRST", "USB_ONLY", "WIFI_ONLY"))
            return call.reject("Unsupported connection preference")
        val saved = readConfig() ?: JSONObject()
        saved.put("preference", preference)
        writeConfig(saved)
        call.resolve(JSObject().put("preference", preference))
    }

    @PluginMethod
    fun pair(call: PluginCall) {
        val pluginCall = call
        val pairingUrl = call.getString("pairingBaseUrl") ?: return call.reject("Pairing address required")
        val wifiUrl = call.getString("wifiBaseUrl") ?: ""
        val usbUrl = call.getString("usbBaseUrl") ?: return call.reject("USB server address required")
        val pairingCode = call.getString("pairingCode") ?: return call.reject("Pairing code required")
        val fingerprint = call.getString("certificateSha256") ?: ""
        try {
            validateBaseUrl(pairingUrl, allowDevLoopback = true)
            if (wifiUrl.isNotBlank()) validateBaseUrl(wifiUrl, allowDevLoopback = false)
            validateBaseUrl(usbUrl, allowDevLoopback = true)
            val pairing = URI(pairingUrl)
            val onUsbLoopback = pairing.host == "127.0.0.1" || pairing.host == "localhost"
            if (!onUsbLoopback && fingerprint.isBlank()) throw IllegalArgumentException("Server certificate fingerprint is required")
            if (pairing.scheme == "https") validateFingerprint(fingerprint)
            val body = JSONObject().put("pairingCode", pairingCode).toString().toRequestBody(jsonType)
            val request = Request.Builder().url("${pairingUrl.trimEnd('/')}/api/v1/pairing/exchange")
                .post(body).build()
            val client = clientFor(pairingUrl, fingerprint, null)
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) { pluginCall.reject("Pairing failed: ${safeMessage(e)}") }
                override fun onResponse(call: Call, response: Response) {
                    response.use {
                        if (!it.isSuccessful) return pluginCall.reject("Pairing rejected (HTTP ${it.code})")
                        try {
                            val envelope = JSONObject(it.body?.string() ?: "{}")
                            if (!envelope.optBoolean("success")) throw IllegalStateException("Unexpected pairing response")
                            val data = envelope.getJSONObject("data")
                            val token = data.getString("token")
                            val serverId = data.getString("serverId")
                            val deviceId = data.getString("deviceId")
                            if (token.length < 32 || serverId.isBlank() || !deviceId.matches(Regex("[0-9a-fA-F-]{36}")))
                                throw IllegalStateException("Invalid pairing response")
                            val config = JSONObject()
                                .put("token", token)
                                .put("deviceId", deviceId)
                                .put("serverId", serverId)
                                .put("serverName", data.optString("serverName"))
                                .put("wifiBaseUrl", wifiUrl.trimEnd('/'))
                                .put("usbBaseUrl", usbUrl.trimEnd('/'))
                                .put("certificateSha256", normalizeFingerprint(fingerprint))
                                .put("preference", "AUTO_USB_FIRST")
                            writeConfig(config)
                            pluginCall.resolve(JSObject().put("serverId", serverId).put("serverName", config.optString("serverName")))
                        } catch (e: Exception) { pluginCall.reject("Pairing response was invalid") }
                    }
                }
            })
        } catch (e: Exception) { call.reject("Pairing configuration is invalid: ${safeMessage(e)}") }
    }

    @PluginMethod
    fun unpair(call: PluginCall) {
        stopStream()
        val config = readConfig()
        if (config == null) {
            secretBox.clear()
            call.resolve(JSObject().put("serverRevoked", false))
            return
        }
        val deviceId = config.optString("deviceId")
        val token = config.optString("token")
        if (!deviceId.matches(Regex("[0-9a-fA-F-]{36}")) || token.isBlank()) {
            secretBox.clear()
            call.resolve(JSObject().put("serverRevoked", false))
            return
        }
        val routes = listOf("usb", "wifi")
        fun finish(revoked: Boolean) {
            secretBox.clear()
            call.resolve(JSObject().put("serverRevoked", revoked))
        }
        fun tryRevoke(index: Int) {
            if (index >= routes.size) { finish(false); return }
            val route = routes[index]
            val baseUrl = config.optString(if (route == "usb") "usbBaseUrl" else "wifiBaseUrl")
            try {
                if (baseUrl.isBlank()) { tryRevoke(index + 1); return }
                validateBaseUrl(baseUrl, allowDevLoopback = route == "usb")
                val network = if (route == "wifi") wifiNetwork() ?: run { tryRevoke(index + 1); return } else null
                val request = Request.Builder().url("${baseUrl.trimEnd('/')}/api/v1/pairing/devices/$deviceId/revoke")
                    .header("Authorization", "Bearer $token").post(ByteArray(0).toRequestBody(jsonType)).build()
                clientFor(baseUrl, config.optString("certificateSha256"), network).newCall(request)
                    .enqueue(object : Callback {
                        override fun onFailure(call: Call, e: IOException) { tryRevoke(index + 1) }
                        override fun onResponse(call: Call, response: Response) {
                            response.use {
                                if (it.isSuccessful || it.code == 401 || it.code == 404) finish(true)
                                else tryRevoke(index + 1)
                            }
                        }
                    })
            } catch (_: Exception) { tryRevoke(index + 1) }
        }
        tryRevoke(0)
    }

    @PluginMethod
    fun request(call: PluginCall) {
        val pluginCall = call
        val route = call.getString("route") ?: return call.reject("Transport route required")
        val path = call.getString("path") ?: return call.reject("API path required")
        val method = call.getString("method") ?: "GET"
        try {
            if (route !in setOf("usb", "wifi")) throw IllegalArgumentException("Unsupported transport route")
            if (!path.matches(Regex("^/api/v1/[A-Za-z0-9_./{}%?=&-]{1,240}$")) || path.contains(".."))
                throw IllegalArgumentException("Invalid API path")
            if (method !in setOf("GET", "POST", "PUT", "DELETE")) throw IllegalArgumentException("Unsupported method")
            val config = readConfig() ?: throw IllegalStateException("Pair this phone with the computer first")
            val baseUrl = config.getString(if (route == "usb") "usbBaseUrl" else "wifiBaseUrl")
            validateBaseUrl(baseUrl, allowDevLoopback = route == "usb")
            val body = call.data.opt("body")?.let { it.toString().toRequestBody(jsonType) }
            val builder = Request.Builder().url(baseUrl.trimEnd('/') + path)
                .header("Authorization", "Bearer ${config.getString("token")}")
                .header("Accept", "application/json")
            call.getString("idempotencyKey")?.let { builder.header("Idempotency-Key", it) }
            when (method) {
                "GET" -> builder.get()
                "DELETE" -> builder.delete()
                "POST" -> builder.post(body ?: ByteArray(0).toRequestBody(jsonType))
                "PUT" -> builder.put(body ?: ByteArray(0).toRequestBody(jsonType))
            }
            val network = if (route == "wifi") wifiNetwork() ?: throw IllegalStateException("Connect to the paired Wi-Fi network") else null
            clientFor(baseUrl, config.optString("certificateSha256"), network)
                .newCall(builder.build()).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) { pluginCall.reject("Request failed: ${safeMessage(e)}") }
                    override fun onResponse(call: Call, response: Response) {
                        response.use {
                            val raw = it.body?.string().orEmpty()
                            if (!it.isSuccessful) {
                                val error = JSObject().put("status", it.code).put("body", raw)
                                return pluginCall.reject("Request failed (HTTP ${it.code})", it.code.toString(), null, error)
                            }
                            try { pluginCall.resolve(JSObject.fromJSONObject(JSONObject(raw))) }
                            catch (e: Exception) { pluginCall.reject("Unexpected API response") }
                        }
                    }
                })
        } catch (e: Exception) { call.reject("Request failed: ${safeMessage(e)}") }
    }

    @PluginMethod
    fun startTelemetry(call: PluginCall) {
        val route = call.getString("route") ?: return call.reject("Transport route required")
        if (route !in setOf("usb", "wifi")) return call.reject("Unsupported transport route")
        stopStream()
        streamRoute = route
        streamDemand = if (call.getString("demand") == "eco") "eco" else "active"
        streamSubscription = call.getInt("subscription") ?: 0
        clientGeneration = call.getInt("generation")?.toLong() ?: 0L
        retryMs = 1_000L
        openStream(++telemetryGeneration)
        call.resolve()
    }

    @PluginMethod
    fun stopTelemetry(call: PluginCall) {
        if (call.getInt("subscription") == null || call.getInt("subscription") == streamSubscription) stopStream()
        call.resolve()
    }

    private var streamDemand = "active"
    private var streamSubscription = 0
    private fun openStream(generation: Long) {
        val config = readConfig() ?: return
        try {
            val baseUrl = config.getString(if (streamRoute == "usb") "usbBaseUrl" else "wifiBaseUrl")
            val network = if (streamRoute == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
            val builder = Request.Builder().url("${baseUrl.trimEnd('/')}/api/v1/system/events?demand=$streamDemand")
                .header("Authorization", "Bearer ${config.getString("token")}")
            if (lastEventId.isNotBlank()) builder.header("Last-Event-ID", lastEventId)
            val request = builder.build()
            val listener = object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    retryMs = 1_000L
                    notifyListeners("streamStatus", JSObject().put("connected", true).put("generation", clientGeneration))
                }
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (generation != telemetryGeneration) return
                    if (!id.isNullOrBlank()) lastEventId = id
                    if (type == "telemetry") {
                        try { notifyListeners("telemetry", JSObject().put("eventId", lastEventId).put("snapshot", JSONObject(data)).put("generation", clientGeneration)) }
                        catch (_: Exception) { notifyListeners("streamError", JSObject().put("message", "Invalid telemetry event")) }
                    } else if (type == "stale") notifyListeners("telemetryStale", JSObject().put("generation", clientGeneration))
                }
                override fun onClosed(eventSource: EventSource) {
                    if (generation == telemetryGeneration) main.postDelayed({
                        if (generation == telemetryGeneration) openStream(generation)
                    }, 500)
                }
                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    if (generation != telemetryGeneration) return
                    telemetry = null
                    notifyListeners("streamStatus", JSObject().put("connected", false).put("generation", clientGeneration))
                    if (response?.code == 401) {
                        notifyListeners("authentication", JSObject().put("authorized", false))
                        return
                    }
                    notifyListeners("telemetryStale", JSObject().put("generation", clientGeneration))
                    val wait = retryMs
                    retryMs = (retryMs * 2).coerceAtMost(30_000L)
                    main.postDelayed({ if (generation == telemetryGeneration) openStream(generation) }, wait)
                }
            }
            telemetry = EventSources.createFactory(clientFor(baseUrl, config.optString("certificateSha256"), network, streaming = true))
                .newEventSource(request, listener)
        } catch (e: Exception) {
            notifyListeners("streamError", JSObject().put("message", safeMessage(e)))
            val wait = retryMs
            retryMs = (retryMs * 2).coerceAtMost(30_000L)
            main.postDelayed({ if (generation == telemetryGeneration) openStream(generation) }, wait)
        }
    }

    private fun stopStream() {
        telemetryGeneration++
        telemetry?.cancel()
        telemetry = null
        lastEventId = ""
    }

    private fun wifiNetwork(): Network? {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return manager.allNetworks.firstOrNull { network ->
            manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }

    private fun publishWifiState() {
        notifyListeners("networkStatus", JSObject().put("wifiAvailable", wifiNetwork() != null))
    }

    private val clients = LinkedHashMap<String, OkHttpClient>()
    @Synchronized
    private fun clientFor(baseUrl: String, fingerprint: String, network: Network?, streaming: Boolean = false): OkHttpClient {
        val key = "$baseUrl|$fingerprint|$network|$streaming"
        clients[key]?.let { return it }
        val builder = OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS)
            .readTimeout(if (streaming) 0 else 7, TimeUnit.SECONDS).writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(if (streaming) 0 else 8, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false)
        if (network != null) {
            builder.socketFactory(network.socketFactory)
            builder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = network.getAllByName(hostname).toList()
            })
        }
        val uri = URI(baseUrl)
        if (uri.scheme == "https") {
            val normalized = normalizeFingerprint(fingerprint)
            if (normalized.isBlank()) throw IllegalStateException("Paired server certificate fingerprint missing")
            val trust = PinnedTrustManager(normalized)
            val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
            builder.sslSocketFactory(ssl.socketFactory, trust)
        } else if (!(BuildConfig.DEBUG && uri.scheme == "http" && (uri.host == "127.0.0.1" || uri.host == "localhost"))) {
            throw IllegalArgumentException("Cleartext is limited to loopback development builds")
        }
        return builder.build().also {
            if (clients.size >= 6) {
                val retired = clients.keys.first()
                clients.remove(retired)?.connectionPool?.evictAll()
            }
            clients[key] = it
        }
    }

    private fun validateBaseUrl(value: String, allowDevLoopback: Boolean) {
        val uri = URI(value)
        if (uri.userInfo != null || uri.query != null || uri.fragment != null || uri.path.isNotEmpty())
            throw IllegalArgumentException("Server address must be an origin URL")
        if (uri.scheme == "https" && uri.host != null) return
        if (allowDevLoopback && BuildConfig.DEBUG && uri.scheme == "http" && uri.host in setOf("127.0.0.1", "localhost")) return
        throw IllegalArgumentException("Use HTTPS for server connections")
    }

    private fun validateFingerprint(value: String) {
        if (!normalizeFingerprint(value).matches(Regex("[A-Fa-f0-9]{64}")))
            throw IllegalArgumentException("Expected a SHA-256 certificate fingerprint")
    }

    private fun normalizeFingerprint(value: String): String = value.replace(Regex("[^A-Fa-f0-9]"), "").uppercase()
    private fun readConfig(): JSONObject? = secretBox.read()?.let { JSONObject(it) }
    private fun writeConfig(config: JSONObject) = secretBox.write(config.toString())
    private fun safeMessage(error: Throwable): String = (error.message ?: "Connection unavailable").take(160)

    private class PinnedTrustManager(private val expected: String) : X509TrustManager {
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) { }
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            if (chain.isEmpty()) throw CertificateException("Empty certificate chain")
            chain.first().checkValidity()
            val usage = chain.first().extendedKeyUsage
            if (usage != null && "1.3.6.1.5.5.7.3.1" !in usage)
                throw CertificateException("Certificate is not valid for TLS server authentication")
            val actual = MessageDigest.getInstance("SHA-256").digest(chain.first().encoded)
                .joinToString("") { "%02X".format(it) }
            if (!MessageDigest.isEqual(actual.toByteArray(), expected.toByteArray()))
                throw CertificateException("Server certificate fingerprint does not match the paired computer")
        }
    }

    private class SecretBox(private val context: Context) {
        private val prefs = context.getSharedPreferences("devdeck_secure", Context.MODE_PRIVATE)
        private val alias = "devdeck.android.credentials.v1"

        fun write(value: String) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key())
            val encrypted = Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray(StandardCharsets.UTF_8)), Base64.NO_WRAP)
            check(prefs.edit().putString("config", encrypted).commit())
        }

        fun read(): String? {
            val encoded = prefs.getString("config", null) ?: return null
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val nonce = packed.copyOfRange(0, 12)
            val payload = packed.copyOfRange(12, packed.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, nonce))
            return String(cipher.doFinal(payload), StandardCharsets.UTF_8)
        }

        fun clear() {
            check(prefs.edit().remove("config").commit())
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }

        private fun key(): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            val existing = store.getKey(alias, null) as? SecretKey
            if (existing != null) return existing
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true).build())
            return generator.generateKey()
        }
    }
}

