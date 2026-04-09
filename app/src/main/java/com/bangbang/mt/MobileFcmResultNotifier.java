package com.bangbang.mt;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.PendingIntentCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;
import java.util.Objects;

/**
 * 서버 API 응답 형식 JSON 또는 FCM {@code data} 를 알림으로 표시합니다.
 */
public final class MobileFcmResultNotifier {

    private MobileFcmResultNotifier() {
    }

    public static boolean tryShowFromFcmData(Context context, @Nullable Map<String, String> data) {
        if (data == null || data.isEmpty()) {
            return false;
        }
        if (data.containsKey("payload")) {
            String payload = data.get("payload");
            if (!TextUtils.isEmpty(payload) && showFromJson(context, payload)) {
                return true;
            }
        }
        if (data.containsKey("mobile_fcm_json")) {
            String j = data.get("mobile_fcm_json");
            if (!TextUtils.isEmpty(j) && showFromJson(context, j)) {
                return true;
            }
        }
        if (!data.containsKey("status")) {
            return false;
        }
        return showFromFlatStringMap(context, data);
    }

    public static boolean showFromJson(Context context, @Nullable String json) {
        if (TextUtils.isEmpty(json)) {
            return false;
        }
        try {
            JSONObject o = new JSONObject(json.trim());
            return showFromJsonObject(context, o);
        } catch (JSONException e) {
            return false;
        }
    }

    private static boolean showFromFlatStringMap(Context context, Map<String, String> data) {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, String> e : data.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                String k = e.getKey();
                String v = e.getValue();
                if ("results".equals(k) && v.trim().startsWith("[")) {
                    o.put(k, new JSONArray(v));
                } else if ("sent".equals(k)) {
                    try {
                        o.put(k, Integer.parseInt(v.trim()));
                    } catch (NumberFormatException ex) {
                        o.put(k, v);
                    }
                } else {
                    o.put(k, v);
                }
            }
            return showFromJsonObject(context, o);
        } catch (JSONException e) {
            return false;
        }
    }

    private static boolean showFromJsonObject(Context context, JSONObject o) throws JSONException {
        String status = o.optString("status", "").trim();
        if (status.isEmpty()) {
            return false;
        }
        String targetUserId = o.optString("targetUserId", "").trim();
        String sentPart = formatSent(o);
        String resultsPart = formatResults(o.opt("results"));
        String warning = o.optString("warning", "").trim();

        String title = context.getString(R.string.notification_mobile_api_title);
        StringBuilder body = new StringBuilder();
        body.append("상태: ").append(status);
        if (!targetUserId.isEmpty()) {
            body.append(" · 대상: ").append(targetUserId);
        }
        if (!sentPart.isEmpty()) {
            body.append(" · 발송: ").append(sentPart);
        }
        body.append(" · 결과: ").append(resultsPart);
        if (!warning.isEmpty()) {
            body.append("\n\n").append(warning);
        }

        String bodyStr = body.toString();
        showNotification(context, title, bodyStr, notificationId(targetUserId, bodyStr));
        return true;
    }

    private static String formatSent(JSONObject o) {
        if (!o.has("sent") || o.isNull("sent")) {
            return "";
        }
        try {
            Object s = o.get("sent");
            if (s instanceof Number) {
                return String.valueOf(((Number) s).intValue());
            }
            return String.valueOf(s).trim();
        } catch (JSONException e) {
            return "";
        }
    }

    private static String formatResults(@Nullable Object resultsNode) {
        if (resultsNode == null || resultsNode == JSONObject.NULL) {
            return "없음";
        }
        if (resultsNode instanceof JSONArray) {
            JSONArray arr = (JSONArray) resultsNode;
            int n = arr.length();
            if (n == 0) {
                return "없음 (0건)";
            }
            return n + "건";
        }
        if (resultsNode instanceof String) {
            String s = ((String) resultsNode).trim();
            if (s.isEmpty() || "[]".equals(s)) {
                return "없음 (0건)";
            }
            try {
                JSONArray arr = new JSONArray(s);
                return formatResults(arr);
            } catch (JSONException e) {
                return s;
            }
        }
        return String.valueOf(resultsNode);
    }

    private static int notificationId(String targetUserId, String body) {
        int h = Objects.hash(targetUserId, body);
        return h != Integer.MIN_VALUE ? Math.abs(h) : 0;
    }

    static void showNotification(Context context, String title, String body, int notificationId) {
        AppNotificationHelper.ensureDefaultChannel(context);
        Intent open = MainActivity.buildMainLaunchIntent(context, null);
        PendingIntent contentIntent = PendingIntentCompat.getActivity(
                context,
                notificationId & 0xffff,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT,
                false);

        String channelId = AppNotificationHelper.defaultChannelId(context);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(contentIntent)
                .setAutoCancel(true);

        NotificationManager nm = Objects.requireNonNull(context.getSystemService(NotificationManager.class));
        nm.notify(notificationId, builder.build());
    }
}
