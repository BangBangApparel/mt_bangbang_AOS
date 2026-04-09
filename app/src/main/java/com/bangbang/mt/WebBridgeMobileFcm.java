package com.bangbang.mt;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;

/**
 * {@code AndroidBridge} — {@code setPushUserId}, {@code getFcmToken}, {@code getDeviceId}, {@code showFcmApiResult}, …
 * <p>
 * 관리자 FCM 등록 폼: {@code #admin-fcm-reg-token}, {@code #admin-fcm-reg-device-id} 는 앱이 페이지 로드 후 자동 채움.
 * 스크립트에서 수동: {@code AndroidBridge.getFcmToken()}, {@code AndroidBridge.getDeviceId()}.
 */
public class WebBridgeMobileFcm {

    private final Activity activity;
    private final android.content.Context appContext;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public WebBridgeMobileFcm(Activity activity) {
        this.activity = activity;
        this.appContext = activity.getApplicationContext();
    }

    /** 캐시된 FCM 등록 토큰(없으면 빈 문자열). 비동기 갱신은 {@link FcmTokenRegistrar#registerOnBackground} 참고. */
    @JavascriptInterface
    public String getFcmToken() {
        String t = FcmPrefs.getLastFcmToken(appContext);
        return t != null ? t : "";
    }

    /** 앱 설치당 고정 deviceId (서버 등록 JSON 과 동일). */
    @JavascriptInterface
    public String getDeviceId() {
        return FcmPrefs.getOrCreateDeviceId(appContext);
    }

    @JavascriptInterface
    public void setPushUserId(String userId) {
        FcmPrefs.setPushUserId(appContext, userId);
        // 로그인 직후 전체 공지 수신 보장
        FcmTopicHelper.subscribeAll(appContext);
        String cached = FcmPrefs.getLastFcmToken(appContext);
        if (cached != null && !cached.isEmpty()) {
            FcmTokenRegistrar.registerWithKnownToken(activity, cached);
        }
        FcmTokenRegistrar.registerOnBackground(appContext);
    }

    @JavascriptInterface
    public void showFcmApiResult(String json) {
        mainHandler.post(() -> MobileFcmResultNotifier.showFromJson(appContext, json));
    }

    @JavascriptInterface
    public void openBatteryOptimizationSettings() {
        mainHandler.post(() -> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return;
            }
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + activity.getPackageName()));
                activity.startActivity(intent);
            } catch (Exception e) {
                try {
                    activity.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ignored) {
                }
            }
        });
    }

    /** 네이티브에서 서버 세션 연장 (/api/users/reset-session-timer). */
    @JavascriptInterface
    public void resetSessionTimerNative() {
        java.util.concurrent.Executors.newSingleThreadExecutor()
                .execute(SessionHttpClient::resetSessionTimer);
    }

    /** 네이티브 로그아웃: 서버 세션 종료 + 쿠키 삭제 + 로그인 화면 이동. */
    @JavascriptInterface
    public void logoutNative() {
        java.util.concurrent.Executors.newSingleThreadExecutor().execute(() -> {
            SessionHttpClient.logout();
            SessionCookieBridge.clearAll(appContext);
            mainHandler.post(() -> {
                Intent i = new Intent(activity, LoginActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                activity.startActivity(i);
                activity.finish();
            });
        });
    }
}
