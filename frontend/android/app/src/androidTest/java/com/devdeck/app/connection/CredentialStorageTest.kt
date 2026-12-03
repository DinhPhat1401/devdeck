package com.devdeck.app.connection

import android.content.Context
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID
import java.security.KeyStore

class CredentialStorageTest {
    @Test fun encryptedRoundTripUsesFreshNonceAndRevocationDeletesOnlyTestAlias() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "devdeck_test_" + UUID.randomUUID().toString()
        val alias = name + ".key"
        val store = DevDeckConnectionPlugin.SecretBox(context, name, alias)
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val payload = "isolated-native-test-payload"
        try {
            store.write(payload)
            val first = prefs.getString("config", null)!!
            assertFalse(first.contains(payload))
            assertEquals(payload, DevDeckConnectionPlugin.SecretBox(context, name, alias).read())
            store.write(payload)
            assertNotEquals(first, prefs.getString("config", null))
            store.clear()
            assertNull(store.read())
            assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(alias))
        } finally { store.clear(); context.deleteSharedPreferences(name) }
    }

    @Test fun modifiedCiphertextFailsClosedInsteadOfReturningCredentials() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "devdeck_test_" + UUID.randomUUID().toString()
        val store = DevDeckConnectionPlugin.SecretBox(context, name, name + ".key")
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        try {
            store.write("isolated-payload")
            val bytes = Base64.decode(prefs.getString("config", null), Base64.NO_WRAP)
            bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
            check(prefs.edit().putString("config", Base64.encodeToString(bytes, Base64.NO_WRAP)).commit())
            assertThrows(Exception::class.java) { store.read() }
        } finally { store.clear(); context.deleteSharedPreferences(name) }
    }
    @Test fun replacingTrustedHostDoesNotMergeCredentialsAndPreservesOtherPreferences() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "devdeck_test_" + UUID.randomUUID().toString()
        val store = DevDeckConnectionPlugin.SecretBox(context, name, name + ".key")
        val ui = context.getSharedPreferences(name + "_ui", Context.MODE_PRIVATE)
        try {
            ui.edit().putString("layout-host-a", "unchanged").commit()
            store.write("{\"serverId\":\"host-a\",\"token\":\"test-a\"}")
            store.write("{\"serverId\":\"host-b\",\"token\":\"test-b\"}")
            val restored = org.json.JSONObject(DevDeckConnectionPlugin.SecretBox(context, name, name + ".key").read()!!)
            assertEquals("host-b", restored.getString("serverId"))
            assertEquals("test-b", restored.getString("token"))
            assertFalse(store.read()!!.contains("test-a"))
            assertEquals("unchanged", ui.getString("layout-host-a", null))
        } finally { store.clear(); context.deleteSharedPreferences(name); context.deleteSharedPreferences(name + "_ui") }
    }
}
