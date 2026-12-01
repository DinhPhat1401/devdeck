package com.devdeck.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import com.getcapacitor.annotation.ActivityCallback
import androidx.activity.result.ActivityResult
import java.io.IOException

@CapacitorPlugin(name = "DevDeckWindow")
class DevDeckWindowPlugin : Plugin() {
    private var active = false

    @PluginMethod
    fun apply(call: PluginCall) {
        val orientation = when (call.getString("orientation")) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            "auto" -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            else -> return call.reject("Unsupported orientation")
        }
        val brightness = call.getInt("brightness") ?: return call.reject("Brightness required")
        if (brightness != -1 && brightness !in 5..100) return call.reject("Invalid brightness")
        val immersive = call.getBoolean("immersive", false) == true
        val awake = call.getBoolean("awake", false) == true
        activity.runOnUiThread {
            if (!active || activity.isFinishing) {
                call.resolve()
                return@runOnUiThread
            }
            if (activity.requestedOrientation != orientation) activity.requestedOrientation = orientation
            updateWindow(immersive, awake, brightness)
            call.resolve()
        }
    }

    @PluginMethod
    fun haptic(call: PluginCall) {
        activity.runOnUiThread {
            if (active) activity.window.decorView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            call.resolve()
        }
    }

    @PluginMethod
    fun exportLayout(call: PluginCall) {
        val content = call.getString("json") ?: return call.reject("Layout required")
        if (content.toByteArray(Charsets.UTF_8).size > 65536) return call.reject("Layout is too large")
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, if (call.getBoolean("diagnostic", false) == true) "devdeck-diagnostics.json" else "devdeck-dashboard.json")
        }
        startActivityForResult(call, intent, "saveLayout")
    }

    @ActivityCallback
    private fun saveLayout(call: PluginCall?, result: ActivityResult) {
        if (call == null) return
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) {
            call.resolve()
            return
        }
        try {
            val stream = context.contentResolver.openOutputStream(uri, "wt") ?: return call.reject("Document unavailable")
            stream.use { it.write(call.getString("json").orEmpty().toByteArray(Charsets.UTF_8)) }
            call.resolve()
        } catch (_: IOException) {
            call.reject("Could not write layout")
        } catch (_: SecurityException) {
            call.reject("Document access denied")
        }
    }

    override fun handleOnResume() {
        active = true
    }

    override fun handleOnPause() {
        active = false
        updateWindow(false, false, -1)
    }

    private fun updateWindow(immersive: Boolean, awake: Boolean, brightness: Int) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (immersive) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val attributes = window.attributes
        attributes.screenBrightness = if (brightness < 0) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            else brightness / 100f
        window.attributes = attributes
    }
}
