package com.bangbang.mt;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.UUID;

/**
 * 푸시 등록용 {@code userId} — 서버 {@code targetUserId} 와 완전히 동일(대소문자·공백)해야 합니다.
 * {@code deviceId} 는 앱 설치당 한 번 부여되는 UUID(서버에서 동일 사용자·다른 기기 구분용).
 */
public final class FcmPrefs {

    private static final String PREFS = "mt_fcm";
    private static final String KEY_PUSH_USER_ID = "push_user_id";
    private static final String KEY_INSTALL_DEVICE_ID = "install_device_id";
    /** 마지막으로 확보한 FCM 등록 토큰 — getToken 지연 시 setPushUserId 직후 등록에 사용 */
    private static final String KEY_LAST_FCM_TOKEN = "last_fcm_token";

    private FcmPrefs() {
    }

    /** 같은 앱 설치에서 유지되는 기기 구분자(선택 필드용). */
    @NonNull
    public static String getOrCreateDeviceId(Context context) {
        SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String id = p.getString(KEY_INSTALL_DEVICE_ID, null);
        if (id == null || id.isEmpty()) {
            id = UUID.randomUUID().toString();
            p.edit().putString(KEY_INSTALL_DEVICE_ID, id).apply();
        }
        return id;
    }

    public static void setPushUserId(Context context, @Nullable String userId) {
        SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (userId == null) {
            p.edit().remove(KEY_PUSH_USER_ID).apply();
        } else {
            p.edit().putString(KEY_PUSH_USER_ID, userId).apply();
        }
    }

    @Nullable
    public static String getPushUserId(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_PUSH_USER_ID, null);
    }

    static void setLastFcmToken(Context context, @Nullable String token) {
        SharedPreferences p = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (token == null || token.isEmpty()) {
            p.edit().remove(KEY_LAST_FCM_TOKEN).apply();
        } else {
            p.edit().putString(KEY_LAST_FCM_TOKEN, token).apply();
        }
    }

    @Nullable
    static String getLastFcmToken(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_LAST_FCM_TOKEN, null);
    }
}
