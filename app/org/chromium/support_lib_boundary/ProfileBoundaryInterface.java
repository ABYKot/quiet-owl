package org.chromium.support_lib_boundary;
public interface ProfileBoundaryInterface {
    android.webkit.CookieManager getCookieManager();
    android.webkit.WebStorage getWebStorage();
    android.webkit.ServiceWorkerController getServiceWorkerController();
}
