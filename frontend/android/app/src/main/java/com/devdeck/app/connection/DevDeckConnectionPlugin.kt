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
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.SSLContext

@CapacitorPlugin(name = "DevDeckConnection")
class DevDeckConnectionPlugin : Plugin() {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val main = Handler(Looper.getMainLooper())
    private val discovery by lazy { HostDiscovery(context) }
    private val secretBox by lazy { SecretBox(context) }
    private var telemetry: EventSource? = null
    private val streamGeneration = StreamGeneration()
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

    override fun handleOnPause() {
        activeCommandRoute = ""; commandEpoch += 1
        stopStream(); discovery.stop()
        super.handleOnPause()
    }

    override fun handleOnDestroy() {
        stopStream()
        workers.shutdownNow()
        discovery.stop()
        synchronized(this) {
            clients.values.forEach { it.dispatcher.cancelAll(); it.connectionPool.evictAll(); it.dispatcher.executorService.shutdown() }
            clients.clear()
        }
        networkCallback?.let { callback ->
            (context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(callback)
        }
        networkCallback = null
        super.handleOnDestroy()
    }

    @PluginMethod
    fun discover(call: PluginCall) {
        if (wifiNetwork() == null) return call.reject("Wi-Fi unavailable")
        discovery.start()
        main.postDelayed({ call.resolve(JSObject().put("hosts", discovery.snapshot())) }, 8200)
    }
    @PluginMethod
    fun scanQr(call: PluginCall) {
        val options = com.journeyapps.barcodescanner.ScanOptions().setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
            .setPrompt("Scan the QR displayed by DEVDECK on your Windows computer").setBeepEnabled(false).setOrientationLocked(false)
        startActivityForResult(call, options.createScanIntent(context), "qrResult")
    }
    @com.getcapacitor.annotation.ActivityCallback
    private fun qrResult(call: PluginCall?, result: androidx.activity.result.ActivityResult) {
        if (call == null) return
        val scanned = com.journeyapps.barcodescanner.ScanIntentResult.parseActivityResult(result.resultCode, result.data).contents
        try {
            if (scanned == null) return call.reject("Scan cancelled")
            PairingPayload.parse(scanned)
            call.resolve(JSObject().put("payload", scanned))
        } catch (_: Exception) { call.reject("Invalid or expired DEVDECK QR") }
    }
    @PluginMethod
    fun inspect(call: PluginCall) {
        val saved = readConfig()
        val wifi = wifiNetwork()
        if (wifi != null && saved != null) discovery.start()
        val result = JSObject()
        result.put("paused", saved?.optBoolean("paused") == true)
        result.put("paired", saved?.optString("token")?.isNotBlank() == true)
        result.put("permissionProfile", saved?.optString("permissionProfile"))
        result.put("serverId", saved?.optString("serverId"))
        result.put("serverName", saved?.optString("serverName"))
        result.put("wifiBaseUrl", saved?.optString("wifiBaseUrl"))
        result.put("usbBaseUrl", saved?.optString("usbBaseUrl"))
        result.put("preference", saved?.optString("preference") ?: "AUTO_USB_FIRST")
        result.put("wifiAvailable", wifi != null)
        call.resolve(result)
    }

    @PluginMethod
    fun setPaused(call: PluginCall) {
        synchronized(authLock) {
            val saved = readConfig() ?: JSONObject()
            saved.put("paused", call.getBoolean("paused") == true)
            writeConfig(saved)
        }
        commandEpoch++
        activeCommandRoute = ""
        stopStream()
        call.resolve()
    }

    @PluginMethod
    fun setPreference(call: PluginCall) {
        val preference = call.getString("preference") ?: return call.reject("Connection preference required")
        if (preference !in setOf("AUTO_USB_FIRST", "USB_ONLY", "WIFI_ONLY"))
            return call.reject("Unsupported connection preference")
        synchronized(authLock) {
            val saved = readConfig() ?: JSONObject()
            saved.put("preference", preference)
            writeConfig(saved)
        }
        call.resolve(JSObject().put("preference", preference))
    }

    private val pairingEpoch = java.util.concurrent.atomic.AtomicLong()
    private val pairingBusy = java.util.concurrent.atomic.AtomicBoolean(false)
    private val authLock = Any()
    private val workers = java.util.concurrent.ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS,
        java.util.concurrent.ArrayBlockingQueue(32), java.util.concurrent.ThreadPoolExecutor.AbortPolicy())
    @Volatile private var commandEpoch = 0L
    @Volatile private var activeCommandRoute = ""

    @PluginMethod
    fun activate(call: PluginCall) {
        commandEpoch = call.getInt("generation")?.toLong() ?: -1
        activeCommandRoute = call.getString("route") ?: ""
        call.resolve()
    }
    @PluginMethod
    fun pair(call: PluginCall) {
        if (!pairingBusy.compareAndSet(false, true)) return call.reject("Pairing already in progress")
        val pairEpoch = pairingEpoch.incrementAndGet()
        try { workers.execute {
            try {
                val qr = PairingPayload.parse(call.getString("payload") ?: throw IllegalArgumentException("Trusted Windows QR payload required"))
                val route = call.getString("route") ?: "usb"
                require(route in setOf("usb", "wifi"))
                val profile = call.getString("requestedProfile") ?: "MONITOR_ONLY"
                require(profile in setOf("MONITOR_ONLY", "BASIC_CONTROL", "FULL_CONTROL"))
                val usbUrl = "https://127.0.0.1:" + qr.getInt("usbPort")
                val wifiUrl = "https://" + qr.getString("hostname") + ":" + qr.getInt("wifiPort")
                val hint = call.getString("address")?.trim().orEmpty().ifBlank { qr.getString("wifiAddress") }
                val address = if (hint.isEmpty() || PairingPayload.privateAddress(hint)) hint else {
                    require(hint.length <= 253 && hint.matches(Regex("[A-Za-z0-9.-]+")))
                    val wifi = wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable")
                    wifi.getAllByName(hint).mapNotNull { it.hostAddress }.firstOrNull { PairingPayload.privateAddress(it) }
                        ?: throw IllegalArgumentException("Hostname has no private LAN address")
                }
                require(address.isEmpty() || PairingPayload.privateAddress(address))
                val config = JSONObject().put("serverId", qr.getString("serverId")).put("serverName", qr.getString("serverName"))
                    .put("usbBaseUrl", usbUrl).put("wifiBaseUrl", wifiUrl)
                    .put("wifiAddress", address).put("certificateSha256", qr.getString("certificateSha256"))
                    .put("preference", "AUTO_USB_FIRST")
                val base = if (route == "usb") usbUrl else wifiUrl
                val network = if (route == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
                val client = clientFor(base, config.getString("certificateSha256"), network, resolvedAddress = address, expectedServerId = config.getString("serverId"))
                fun post(path: String, body: JSONObject): JSONObject {
                    val request = Request.Builder().url(base + path).post(body.toString().toRequestBody(jsonType)).build()
                    client.newCall(request).execute().use {
                        check(it.isSuccessful) { "Pairing unavailable or rejected (HTTP ${it.code})" }
                        return JSONObject(it.body?.string().orEmpty()).getJSONObject("data")
                    }
                }
                val negotiation = post("/api/v1/pairing/exchange", JSONObject().put("sessionId", qr.getString("sessionId"))
                    .put("pairingCode", qr.getString("pairingCode")).put("deviceName", android.os.Build.MODEL.take(64))
                    .put("requestedProfile", profile))
                notifyListeners("pairingProgress", JSObject().put("state", "AWAITING_OWNER").put("verification", negotiation.getString("verification")))
                val deadline = PairingPayload.expiry(qr.getString("expiresAt"))
                while (System.currentTimeMillis() < deadline && !workers.isShutdown && pairingEpoch.get() == pairEpoch) {
                    Thread.sleep(2000)
                    val grant = post("/api/v1/pairing/claim", JSONObject().put("requestId", negotiation.getString("requestId")).put("ticket", negotiation.getString("ticket")))
                    if (grant.optString("state") == "PENDING") continue
                    check(grant.getString("serverId") == config.getString("serverId")) { "Unexpected Host identity" }
                    config.put("deviceId", grant.getString("deviceId")).put("token", grant.getString("token"))
                        .put("expiresAt", grant.getString("expiresAt")).put("refreshToken", grant.getString("refreshToken"))
                        .put("refreshExpiresAt", grant.getString("refreshExpiresAt")).put("permissionProfile", grant.getString("profile"))
                    synchronized(authLock) { check(pairingEpoch.get() == pairEpoch); writeConfig(config) }
                    call.resolve(JSObject().put("serverId", config.getString("serverId")).put("serverName", config.getString("serverName")))
                    return@execute
                }
                call.reject("Pairing expired; open a new session on Windows")
            } catch (_: Exception) { call.reject("Pairing failed. Verify the Windows QR, TLS identity, route and owner approval.") }
            finally { pairingBusy.set(false) }
        } } catch (_: java.util.concurrent.RejectedExecutionException) { pairingBusy.set(false); call.reject("Connection queue full") }
    }

    private fun expireAccess(token: String) = synchronized(authLock) {
        val config = readConfig()
        if (config?.optString("token") == token) { config.put("expiresAt", "1970-01-01T00:00:00Z"); writeConfig(config) }
    }
    private fun authorizedConfig(route: String): JSONObject = synchronized(authLock) {
        val config = readConfig() ?: throw IllegalStateException("Pairing required")
        check(!config.optBoolean("paused")) { "Connection paused by the owner" }
        if (config.optBoolean("renewalUncertain")) throw SecurityException("Refresh acknowledgement lost; securely re-pair this controller")
        if (config.optString("refreshToken").isBlank()) throw SecurityException("Secure re-pairing required after upgrade")
        if (PairingPayload.expiry(config.getString("expiresAt")) > System.currentTimeMillis() + 20_000) return@synchronized config
        val base = config.getString(if (route == "usb") "usbBaseUrl" else "wifiBaseUrl")
        val network = if (route == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
        val body = JSONObject().put("deviceId", config.getString("deviceId")).put("refreshToken", config.getString("refreshToken"))
        val request = Request.Builder().url(base + "/api/v1/pairing/refresh").post(body.toString().toRequestBody(jsonType)).build()
        // A lost rotation acknowledgement requires secure re-pairing; never retry an ambiguous refresh.
        val dispatched = java.util.concurrent.atomic.AtomicBoolean(false)
        val refreshClient = clientFor(base, config.getString("certificateSha256"), network, resolvedAddress = config.optString("wifiAddress"), expectedServerId = config.getString("serverId")).newBuilder()
            .eventListener(object : okhttp3.EventListener() { override fun requestHeadersStart(call: Call) { dispatched.set(true) } }).build()
        try { refreshClient.newCall(request).execute().use {
            if (it.code == 401 || it.code == 403) throw SecurityException("Credential expired or revoked")
            if (it.code >= 500) { config.put("renewalUncertain", true); writeConfig(config) }
            check(it.isSuccessful) { "Credential renewal unavailable" }
            val data = JSONObject(it.body?.string().orEmpty()).getJSONObject("data")
            config.put("token", data.getString("token")).put("expiresAt", data.getString("expiresAt"))
                .put("refreshToken", data.getString("refreshToken")).put("refreshExpiresAt", data.getString("refreshExpiresAt"))
                .put("permissionProfile", data.getString("profile"))
            writeConfig(config)
        }
        } catch (ex: IOException) { if (dispatched.get()) { config.put("renewalUncertain", true); writeConfig(config) }; throw ex }
        config
    }

    @PluginMethod
    fun unpair(call: PluginCall) {
        pairingEpoch.incrementAndGet(); activeCommandRoute = ""; commandEpoch += 1; stopStream()
        try { workers.execute {
            var revoked = false
            try {
                val saved = readConfig()
                if (saved != null) {
                    val route = if (saved.optString("preference") == "WIFI_ONLY") "wifi" else "usb"
                    val config = authorizedConfig(route)
                    val base = config.getString(if (route == "usb") "usbBaseUrl" else "wifiBaseUrl")
                    val network = if (route == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
                    val request = Request.Builder().url(base + "/api/v1/pairing/self/revoke").header("Authorization", "Bearer ${config.getString("token")}")
                        .post(ByteArray(0).toRequestBody(jsonType)).build()
                    clientFor(base, config.getString("certificateSha256"), network, resolvedAddress = config.optString("wifiAddress"), expectedServerId = config.getString("serverId")).newCall(request).execute().use { revoked = it.isSuccessful }
                }
            } catch (_: Exception) { /* Local forgetting is safe; owner revocation must be confirmed separately. */ }
            finally { synchronized(authLock) { secretBox.clear() } }
            call.resolve(JSObject().put("serverRevoked", revoked))
        } } catch (_: java.util.concurrent.RejectedExecutionException) { call.reject("Connection queue full; retry forgetting after pending requests finish") }
    }

    @PluginMethod
    fun request(call: PluginCall) {
        val route = call.getString("route") ?: return call.reject("Transport required")
        val path = call.getString("path") ?: return call.reject("Path required")
        val method = call.getString("method") ?: "GET"
        val generation = call.getInt("generation")?.toLong()
        val deadline = System.currentTimeMillis() + 4500
        try { workers.execute {
            try {
                require(route in setOf("usb", "wifi") && method in setOf("GET", "POST", "PUT", "DELETE"))
                require(path.matches(Regex("^/api/v1/[A-Za-z0-9_./{}%?=&-]{1,240}$")) && !path.contains(".."))
                val config = authorizedConfig(route)
                check(System.currentTimeMillis() < deadline) { "Request expired before dispatch" }
                if (method != "GET") check(generation != null && generation == commandEpoch && activeCommandRoute == route) { "Transport changed before dispatch" }
                val base = config.getString(if (route == "usb") "usbBaseUrl" else "wifiBaseUrl")
                validateBaseUrl(base, route == "usb")
                val network = if (route == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
                val builder = Request.Builder().url(base + path).header("Authorization", "Bearer ${config.getString("token")}")
                call.getString("idempotencyKey")?.let { builder.header("Idempotency-Key", it) }
                val body = call.data.opt("body")?.toString().orEmpty().toRequestBody(jsonType)
                when (method) { "GET" -> builder.get(); "POST" -> builder.post(body); "PUT" -> builder.put(body); "DELETE" -> builder.delete() }
                clientFor(base, config.getString("certificateSha256"), network, resolvedAddress = config.optString("wifiAddress"), expectedServerId = config.getString("serverId")).newCall(builder.build()).execute().use {
                    if (it.code == 401) expireAccess(config.getString("token"))
                    if (!it.isSuccessful) return@execute call.reject("Request rejected (HTTP ${it.code})", it.code.toString(), null, JSObject().put("status", it.code))
                    val envelope = JSONObject(it.body?.string().orEmpty())
                    if (path == "/api/v1/connection/status") check(envelope.getJSONObject("data").getString("serverId") == config.getString("serverId"))
                    call.resolve(JSObject.fromJSONObject(envelope))
                }
            } catch (_: SecurityException) { call.reject("Authentication required; securely re-pair expired or revoked credentials", "401", null, JSObject().put("status", 401)) }
            catch (_: javax.net.ssl.SSLException) { call.reject("TLS identity or hostname validation failed; verify this Windows Host again") }
            catch (_: Exception) { call.reject("Connection unavailable: check Host, Wi-Fi, firewall and request age") }
        } } catch (_: java.util.concurrent.RejectedExecutionException) { call.reject("Connection queue full") }
    }

    @PluginMethod
    @Synchronized
    fun startTelemetry(call: PluginCall) {
        val route = call.getString("route") ?: return call.reject("Transport route required")
        if (route !in setOf("usb", "wifi")) return call.reject("Unsupported transport route")
        stopStream()
        streamRoute = route
        streamDemand = if (call.getString("demand") == "eco") "eco" else "active"
        streamSubscription = call.getInt("subscription") ?: 0
        clientGeneration = call.getInt("generation")?.toLong() ?: 0L
        retryMs = 1_000L
        openStream(streamGeneration.advance())
        call.resolve()
    }

    @PluginMethod
    @Synchronized
    fun stopTelemetry(call: PluginCall) {
        if (call.getInt("subscription") == null || call.getInt("subscription") == streamSubscription) stopStream()
        call.resolve()
    }

    private var streamDemand = "active"
    private var streamSubscription = 0
    private fun openStream(generation: Long) {
        if (!streamGeneration.isCurrent(generation)) return
        val route = streamRoute
        try { workers.execute {
            try {
                val config = authorizedConfig(route)
                main.post { if (streamGeneration.isCurrent(generation)) attachStream(generation, config) }
            } catch (_: Exception) {
                if (streamGeneration.isCurrent(generation)) main.postDelayed({ openStream(generation) }, 5000)
            }
        } } catch (_: java.util.concurrent.RejectedExecutionException) { }
    }
    @Synchronized
    private fun attachStream(generation: Long, config: JSONObject) {
        if (!streamGeneration.isCurrent(generation)) return
        val eventGeneration = clientGeneration
        try {
            val baseUrl = config.getString(if (streamRoute == "usb") "usbBaseUrl" else "wifiBaseUrl")
            val network = if (streamRoute == "wifi") wifiNetwork() ?: throw IllegalStateException("Wi-Fi unavailable") else null
            val builder = Request.Builder().url("${baseUrl.trimEnd('/')}/api/v1/system/events?demand=$streamDemand")
                .header("Authorization", "Bearer ${config.getString("token")}")
            if (lastEventId.isNotBlank()) builder.header("Last-Event-ID", lastEventId)
            val request = builder.build()
            val listener = object : EventSourceListener() {
                override fun onOpen(eventSource: EventSource, response: Response) {
                    if (!streamGeneration.isCurrent(generation)) return
                    retryMs = 1_000L
                    notifyListeners("streamStatus", JSObject().put("connected", true).put("generation", eventGeneration))
                }
                override fun onEvent(eventSource: EventSource, id: String?, type: String?, data: String) {
                    if (!streamGeneration.isCurrent(generation)) return
                    if (!id.isNullOrBlank()) lastEventId = id
                    if (type == "telemetry") {
                        try { notifyListeners("telemetry", JSObject().put("eventId", lastEventId).put("snapshot", JSONObject(data)).put("generation", eventGeneration)) }
                        catch (_: Exception) { notifyListeners("streamError", JSObject().put("message", "Invalid telemetry event")) }
                    } else if (type == "stale") notifyListeners("telemetryStale", JSObject().put("generation", eventGeneration))
                }
                override fun onClosed(eventSource: EventSource) {
                    if (streamGeneration.isCurrent(generation)) main.postDelayed({
                        if (streamGeneration.isCurrent(generation)) openStream(generation)
                    }, 500)
                }
                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    synchronized(this@DevDeckConnectionPlugin) {
                        if (!streamGeneration.isCurrent(generation)) return
                        telemetry = null
                    }
                    notifyListeners("streamStatus", JSObject().put("connected", false).put("generation", eventGeneration))
                    if (response?.code == 401) {
                        expireAccess(config.getString("token"))
                        notifyListeners("authentication", JSObject().put("authorized", false))
                        main.postDelayed({ if (streamGeneration.isCurrent(generation)) openStream(generation) }, 1000)
                        return
                    }
                    notifyListeners("telemetryStale", JSObject().put("generation", eventGeneration))
                    val wait = retryMs
                    retryMs = (retryMs * 2).coerceAtMost(30_000L)
                    main.postDelayed({ if (streamGeneration.isCurrent(generation)) openStream(generation) }, wait)
                }
            }
            telemetry = EventSources.createFactory(clientFor(baseUrl, config.optString("certificateSha256"), network, streaming = true, resolvedAddress = config.optString("wifiAddress"), expectedServerId = config.getString("serverId")))
                .newEventSource(request, listener)
        } catch (e: Exception) {
            notifyListeners("streamError", JSObject().put("message", safeMessage(e)))
            val wait = retryMs
            retryMs = (retryMs * 2).coerceAtMost(30_000L)
            main.postDelayed({ if (streamGeneration.isCurrent(generation)) openStream(generation) }, wait)
        }
    }

    @Synchronized
    private fun stopStream() {
        streamGeneration.advance()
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
    private fun clientFor(baseUrl: String, fingerprint: String, network: Network?, streaming: Boolean = false, resolvedAddress: String = "", expectedServerId: String): OkHttpClient {
        val key = "$baseUrl|$fingerprint|$network|$streaming|$resolvedAddress|$expectedServerId"
        clients[key]?.let { return it }
        val builder = OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY).connectTimeout(2, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .readTimeout(if (streaming) 0 else 7, TimeUnit.SECONDS).writeTimeout(5, TimeUnit.SECONDS)
            .callTimeout(if (streaming) 0 else 8, TimeUnit.SECONDS).followRedirects(false).followSslRedirects(false)
        if (network != null) {
            builder.socketFactory(network.socketFactory)
            builder.dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val hint = discovery.address(expectedServerId) ?: resolvedAddress
                    if (hostname == URI(baseUrl).host && hint.isNotBlank() && PairingPayload.privateAddress(hint))
                        return listOf(InetAddress.getByName(hint))
                    return network.getAllByName(hostname).filter { it.hostAddress?.let(PairingPayload::privateAddress) == true }
                        .ifEmpty { throw java.net.UnknownHostException("No private LAN endpoint for the paired Host") }
                }
            })
        }
        val uri = URI(baseUrl)
        if (uri.scheme == "https") {
            val normalized = normalizeFingerprint(fingerprint)
            if (normalized.isBlank()) throw IllegalStateException("Paired server certificate fingerprint missing")
            val trust = PairedServerTrustManager(normalized)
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

    private fun validateBaseUrl(value: String, allowDevLoopback: Boolean) =
        ConnectionSecurity.validateBaseUrl(value, allowDevLoopback, BuildConfig.DEBUG)
    private fun validateFingerprint(value: String) = ConnectionSecurity.validateFingerprint(value)
    private fun normalizeFingerprint(value: String): String = ConnectionSecurity.normalizeFingerprint(value)
    private fun readConfig(): JSONObject? = secretBox.read()?.let { JSONObject(it) }
    private fun writeConfig(config: JSONObject) = secretBox.write(config.toString())
    private fun safeMessage(error: Throwable): String = (error.message ?: "Connection unavailable").take(160)

    internal class SecretBox(private val context: Context, prefsName: String = "devdeck_secure",
                             private val alias: String = "devdeck.android.credentials.v1") {
        private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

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

