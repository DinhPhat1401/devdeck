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
    }
}
