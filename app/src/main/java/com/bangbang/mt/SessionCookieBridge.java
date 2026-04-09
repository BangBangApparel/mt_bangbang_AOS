package com.bangbang.mt;

import android.content.Context;
import android.webkit.CookieManager;

import java.net.CookieHandler;
import java.net.HttpCookie;
import java.util.ArrayList;
import java.util.List;

/** java.net 쿠키 저장소와 WebView 쿠키를 동기화한다. */
public final class SessionCookieBridge {

    private SessionCookieBridge() {
    }

    public static void syncToWebView(Context context) {
        SessionHttpClient.ensureCookieManager();
        CookieManager webCookie = CookieManager.getInstance();
        webCookie.setAcceptCookie(true);

        List<HttpCookie> cookies = new ArrayList<>(((java.net.CookieManager) CookieHandler.getDefault())
                .getCookieStore().getCookies());
        for (HttpCookie c : cookies) {
            if (c.getName() == null || c.getValue() == null) {
                continue;
            }
            StringBuilder sb = new StringBuilder();
            sb.append(c.getName()).append("=").append(c.getValue()).append("; Path=/");
            webCookie.setCookie(MobileApiConfig.BASE_URL, sb.toString());
        }
        webCookie.flush();
    }

    public static void clearAll(Context context) {
        SessionHttpClient.clearCookies();
        CookieManager webCookie = CookieManager.getInstance();
        webCookie.removeAllCookies(null);
        webCookie.flush();
    }
}
