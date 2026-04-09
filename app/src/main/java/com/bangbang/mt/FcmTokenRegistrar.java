package com.bangbang.mt;

import android.content.Context;
import android.util.Log;
import android.webkit.CookieManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * {@code POST /api/mobile/fcm/register} — {@code userId}, {@code deviceId}, {@code fcmToken}.
 */
public final class FcmTokenRegistrar {

    private static final String TAG = "FcmRegister";
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private static final long GET_TOKEN_TIMEOUT_SEC = 60L;

    private FcmTokenRegistrar() {
    }

    public static void registerOnBackground(@NonNull Context context) {
        final Context app = context.getApplicationContext();
        IO.execute(() -> {
            try {
                String token = Tasks.await(
                        FirebaseMessaging.getInstance().getToken(),
                        GET_TOKEN_TIMEOUT_SEC,
                        TimeUnit.SECONDS);
                if (token != null && !token.isEmpty()) {
                    FcmTopicHelper.subscribeAll(app);
                    tryRegisterWithToken(app, token);
                }
            } catch (TimeoutException e) {
                String cached = FcmPrefs.getLastFcmToken(app);
                if (cached != null && !cached.isEmpty()) {
                    FcmTopicHelper.subscribeAll(app);
                    tryRegisterWithToken(app, cached);
                }
            } catch (Exception e) {
                Log.e(TAG, "getToken failed", e);
            }
        });
    }

    public static void registerWithKnownToken(@NonNull Context context, @NonNull String fcmToken) {
        if (!fcmToken.isEmpty()) {
            FcmTopicHelper.subscribeAll(context);
            tryRegisterWithToken(context.getApplicationContext(), fcmToken);
        }
    }

    private static void tryRegisterWithToken(@NonNull Context app, @NonNull String token) {
        FcmPrefs.setLastFcmToken(app, token);
        String userId = FcmPrefs.getPushUserId(app);
        if (userId == null || userId.isEmpty()) {
            return;
        }
        IO.execute(() -> postRegister(app, userId, token));
    }

    private static void postRegister(Context app, String userId, String token) {
        String urlStr = MobileApiConfig.fcmRegisterUrl();
        HttpURLConnection conn = null;
        try {
            JSONObject body = new JSONObject();
            body.put("userId", userId);
            body.put("deviceId", FcmPrefs.getOrCreateDeviceId(app));
            body.put("fcmToken", token);

            byte[] json = body.toString().getBytes(StandardCharsets.UTF_8);
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(20_000);
            conn.setReadTimeout(20_000);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.LOLLIPOP) {
                String cookie = CookieManager.getInstance().getCookie(MobileApiConfig.BASE_URL);
                if (cookie != null && !cookie.isEmpty()) {
                    conn.setRequestProperty("Cookie", cookie);
                }
            }

            try (OutputStream os = conn.getOutputStream()) {
                os.write(json);
            }

            int code = conn.getResponseCode();
            String responseBody;
            try {
                if (code >= 400) {
                    responseBody = readStream(conn.getErrorStream());
                } else {
                    responseBody = readStream(conn.getInputStream());
                }
            } catch (Exception ex) {
                responseBody = null;
            }
            if (code / 100 != 2) {
                Log.e(TAG, "register HTTP " + code + " " + truncate(responseBody));
            }
        } catch (Exception e) {
            Log.e(TAG, "register failed", e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Nullable
    private static String readStream(@Nullable java.io.InputStream in) {
        if (in == null) {
            return null;
        }
        try {
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = in.read(b)) != -1) {
                buf.write(b, 0, n);
            }
            return buf.toString(StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return null;
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static String truncate(@Nullable String s) {
        if (s == null) {
            return "";
        }
        if (s.length() <= 400) {
            return s;
        }
        return s.substring(0, 400) + "…";
    }
}
