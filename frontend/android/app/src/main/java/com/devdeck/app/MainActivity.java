package com.devdeck.app;

import androidx.core.splashscreen.SplashScreen;
import com.getcapacitor.BridgeActivity;
import com.devdeck.app.connection.DevDeckConnectionPlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(android.os.Bundle savedInstanceState) {
        SplashScreen.installSplashScreen(this);
        registerPlugin(DevDeckConnectionPlugin.class);
        registerPlugin(DevDeckWindowPlugin.class);
        super.onCreate(savedInstanceState);
        android.content.pm.PackageInfo webView = androidx.webkit.WebViewCompat.getCurrentWebViewPackage(this);
        if (!ControllerCompatibility.supportsWebView(webView == null ? null : webView.versionName)) {
            if (getBridge() != null) getBridge().getWebView().stopLoading();
            android.widget.TextView message = new android.widget.TextView(this);
            message.setPadding(32, 48, 32, 32);
            message.setText("DEVDECK needs Android System WebView / Chrome 111 or newer for its dashboard. Update your WebView through your device's trusted app store, then reopen DEVDECK. Android API 24 alone does not guarantee compatibility. Your saved pairing remains unchanged.");
            setContentView(message);
        }
    }
}
