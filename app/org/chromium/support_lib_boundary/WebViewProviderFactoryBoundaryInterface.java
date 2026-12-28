package org.chromium.support_lib_boundary;
/** Names fixed by Android System WebView (the same bridge the androidx.webkit library uses). */
public interface WebViewProviderFactoryBoundaryInterface {
    java.lang.reflect.InvocationHandler createWebView(android.webkit.WebView webview);
    String[] getSupportedFeatures();
    java.lang.reflect.InvocationHandler getWebkitToCompatConverter();
    java.lang.reflect.InvocationHandler getProfileStore();
}
