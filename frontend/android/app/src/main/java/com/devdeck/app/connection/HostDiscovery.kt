package com.devdeck.app.connection

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject

/** DNS-SD is an address hint only. The caller still verifies its provisioned TLS key and hostname. */
internal class HostDiscovery(context: Context) {
    private val nsd = context.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val main = Handler(Looper.getMainLooper())
    private var listener: NsdManager.DiscoveryListener? = null
    private val candidates = LinkedHashMap<String, Pair<Long, JSObject>>()
    private val queue = java.util.ArrayDeque<NsdServiceInfo>()
    private var resolving = false
    @Synchronized fun address(id: String): String? {
        val found = candidates[id] ?: return null
        return if (System.currentTimeMillis() - found.first < 90_000) found.second.optString("address") else null
    }
    @Synchronized fun snapshot(): JSArray {
        val now = System.currentTimeMillis()
        candidates.entries.removeAll { now - it.value.first > 90_000 }
        return JSArray(candidates.values.map { it.second })
    }
    @Synchronized fun start() {
        if (listener != null) return
        val observer = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, code: Int) { stop() }
            override fun onStopDiscoveryFailed(type: String, code: Int) {}
            override fun onServiceLost(info: NsdServiceInfo) {}
            override fun onServiceFound(info: NsdServiceInfo) {
                synchronized(this@HostDiscovery) {
                    if (!info.serviceType.contains("_devdeck._tcp") || queue.size >= 16) return
                    queue.add(info); resolveNext()
                }
            }
        }
        listener = observer
        try { nsd.discoverServices("_devdeck._tcp.", NsdManager.PROTOCOL_DNS_SD, observer) }
        catch (_: Exception) { listener = null }
        main.postDelayed({ stop() }, 8000)
    }
    @Suppress("DEPRECATION")
    @Synchronized private fun resolveNext() {
        if (resolving || queue.isEmpty() || listener == null) return
        resolving = true
        nsd.resolveService(queue.removeFirst(), object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, code: Int) { done() }
            override fun onServiceResolved(info: NsdServiceInfo) {
                try {
                    val address = info.host?.hostAddress.orEmpty()
                    val id = info.attributes["id"]?.toString(Charsets.UTF_8).orEmpty()
                    val host = info.attributes["host"]?.toString(Charsets.UTF_8).orEmpty()
                    if (id.matches(Regex("[a-f0-9-]{36}")) && host == "devdeck-${id.replace("-", "")}.local" && PairingPayload.privateAddress(address) && info.port in 1024..65535) {
                        synchronized(this@HostDiscovery) {
                            if (candidates.size < 16 || candidates.containsKey(id)) candidates[id] = System.currentTimeMillis() to
                                JSObject().put("serverId", id).put("name", info.attributes["name"]?.toString(Charsets.UTF_8)?.take(64) ?: info.serviceName.take(128)).put("hostname", host)
                                    .put("address", address).put("port", info.port).put("trusted", false)
                        }
                    }
                } finally { done() }
            }
            private fun done() { synchronized(this@HostDiscovery) { resolving = false; resolveNext() } }
        })
    }
    @Synchronized fun stop() {
        listener?.let { try { nsd.stopServiceDiscovery(it) } catch (_: Exception) {} }
        listener = null; queue.clear()
    }
}
