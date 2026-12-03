package com.devdeck.app.connection

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

internal object PairingPayload {
    fun expiry(value: String): Long {
        require(value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,9})?Z"))) { "Invalid expiry" }
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT)
        format.timeZone = TimeZone.getTimeZone("UTC"); format.isLenient = false
        return requireNotNull(format.parse(value.take(19) + "Z")).time
    }
    fun parse(raw: String): JSONObject {
        require(raw.toByteArray(Charsets.UTF_8).size <= 8192) { "Pairing payload too large" }
        val value = JSONObject(raw)
        val fields = setOf("version", "sessionId", "pairingCode", "expiresAt", "serverId", "serverName", "hostname", "certificateSha256", "usbPort", "wifiPort", "wifiAddress")
        require(value.keys().asSequence().toSet() == fields && value.opt("version") == 2) { "Unsupported pairing payload" }
        require(value.getString("serverId").matches(Regex("[a-f0-9-]{36}")) && value.getString("sessionId").matches(Regex("[a-f0-9-]{36}")))
        val id = UUID.fromString(value.getString("serverId")).toString()
        UUID.fromString(value.getString("sessionId"))
        require(value.getString("serverName").length in 1..128)
        require(value.getString("hostname") == "devdeck-${id.replace("-", "")}.local") { "Invalid logical host" }
        require(value.getString("pairingCode").matches(Regex("[A-Za-z0-9_-]{43}")))
        require(value.getString("certificateSha256").matches(Regex("SPKI:[A-F0-9]{64}")))
        require(value.opt("usbPort") is Int && value.opt("wifiPort") is Int)
        require(value.getInt("usbPort") in 1024..65535 && value.getInt("wifiPort") in 1024..65535)
        require(value.getInt("usbPort") != value.getInt("wifiPort") && value.getInt("usbPort") != 5037 && value.getInt("wifiPort") != 5037)
        val deadline = expiry(value.getString("expiresAt"))
        require(deadline > System.currentTimeMillis() && deadline <= System.currentTimeMillis() + 125_000) { "Pairing payload expired" }
        val address = value.getString("wifiAddress")
        require(address.isEmpty() || privateAddress(address)) { "Only private LAN endpoint hints are supported" }
        return value
    }
    fun privateAddress(value: String): Boolean {
        if (value.matches(Regex("(?i)f[cd][0-9a-f]{2}:[0-9a-f:]+"))) return true
        val bytes = value.split('.').map { it.toIntOrNull() ?: return false }
        if (bytes.size != 4 || bytes.any { it !in 0..255 }) return false
        return bytes[0] == 10 || bytes[0] == 172 && bytes[1] in 16..31 || bytes[0] == 192 && bytes[1] == 168
    }
}
