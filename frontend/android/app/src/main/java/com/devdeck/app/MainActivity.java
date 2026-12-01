package com.devdeck.app;

import com.getcapacitor.BridgeActivity;
import com.devdeck.app.connection.DevDeckConnectionPlugin;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(android.os.Bundle savedInstanceState) {
        registerPlugin(DevDeckConnectionPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
