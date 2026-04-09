package com.bangbang.mt;

import android.text.TextUtils;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.CookieHandler;
import java.net.CookieManager;
import java.net.CookieStore;
import java.net.HttpCookie;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** 서버 세션(JSESSIONID) 기반 인증 API 클라이언트. */
public final class SessionHttpClient {

    private static final int CONNECT_TIMEOUT_MS = (int) TimeUnit.SECONDS.toMillis(8);
    private static final int READ_TIMEOUT_MS = (int) TimeUnit.SECONDS.toMillis(8);

    private SessionHttpClient() {
    }

    public static void ensureCookieManager() {
        if (!(CookieHandler.getDefault() instanceof CookieManager)) {
            CookieHandler.setDefault(new CookieManager());
        }
    }

    public static boolean hasSessionCookie() {
        ensureCookieManager();
        CookieManager cm = (CookieManager) CookieHandler.getDefault();
        CookieStore store = cm.getCookieStore();
        for (HttpCookie c : store.getCookies()) {
            if ("JSESSIONID".equalsIgnoreCase(c.getName()) && !TextUtils.isEmpty(c.getValue())) {
                return true;
            }
        }
        return false;
    }

    public static ApiResult login(String userId, String password, String userType) {
        try {
            String q = "userId=" + enc(userId) + "&password=" + enc(password) + "&userType=" + enc(userType);
            return request("GET", MobileApiConfig.userLoginUrl() + "?" + q);
        } catch (Exception e) {
            return ApiResult.error(e);
        }
    }

    public static ApiResult me() {
        try {
            return request("GET", MobileApiConfig.userMeUrl());
        } catch (Exception e) {
            return ApiResult.error(e);
        }
    }

    public static ApiResult sessionRemainingTime() {
        try {
            return request("GET", MobileApiConfig.sessionRemainingUrl());
        } catch (Exception e) {
            return ApiResult.error(e);
        }
    }

    public static ApiResult resetSessionTimer() {
        try {
            return request("POST", MobileApiConfig.sessionResetUrl());
        } catch (Exception e) {
            return ApiResult.error(e);
        }
    }

    public static ApiResult logout() {
        try {
            return request("POST", MobileApiConfig.userLogoutUrl());
        } catch (Exception e) {
            return ApiResult.error(e);
        }
    }

    private static ApiResult request(String method, String url) throws Exception {
        ensureCookieManager();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setUseCaches(false);
            conn.setDoInput(true);
            conn.setRequestProperty("Accept", "application/json,text/plain,*/*");
            if ("POST".equals(method)) {
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Length", "0");
            }
            int code = conn.getResponseCode();
            String body = read(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
            return new ApiResult(code >= 200 && code < 300, code, body, null);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String read(InputStream in) throws Exception {
        if (in == null) {
            return "";
        }
        try (InputStream input = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[2048];
            int n;
            while ((n = input.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s == null ? "" : s, StandardCharsets.UTF_8.name());
    }

    public static void clearCookies() {
        ensureCookieManager();
        CookieManager cm = (CookieManager) CookieHandler.getDefault();
        CookieStore store = cm.getCookieStore();
        for (URI u : store.getURIs()) {
            List<HttpCookie> list = store.get(u);
            for (HttpCookie c : list) {
                c.setMaxAge(0);
            }
        }
        store.removeAll();
    }

    public static final class ApiResult {
        public final boolean ok;
        public final int httpStatus;
        public final String body;
        public final Exception error;

        ApiResult(boolean ok, int httpStatus, String body, Exception error) {
            this.ok = ok;
            this.httpStatus = httpStatus;
            this.body = body != null ? body : "";
            this.error = error;
        }

        static ApiResult error(Exception e) {
            return new ApiResult(false, 0, "", e);
        }

        public boolean looksLoggedIn() {
            if (!ok) {
                return false;
            }
            try {
                JSONObject o = new JSONObject(body);
                if (o.has("status")) {
                    String s = o.optString("status", "");
                    if ("ok".equalsIgnoreCase(s)) {
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return httpStatus >= 200 && httpStatus < 300;
        }
    }
}
