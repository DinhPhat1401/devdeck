package com.devdeck.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class ControllerCompatibilityTest {
 @Test public void minimumSdkDoesNotGuaranteeUsableWebView() { assertFalse(ControllerCompatibility.supportsWebView("60.0.0")); assertFalse(ControllerCompatibility.supportsWebView("110.0.0")); assertTrue(ControllerCompatibility.supportsWebView("111.0.0")); assertTrue(ControllerCompatibility.supportsWebView("140.1.2")); }
 @Test public void unknownWebViewIsNotAdvertisedAsCompatible() { assertFalse(ControllerCompatibility.supportsWebView(null)); assertFalse(ControllerCompatibility.supportsWebView("unknown")); }
}
