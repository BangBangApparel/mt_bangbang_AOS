package com.bangbang.mt;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;

/**
 * FCM·{@link androidx.core.app.NotificationCompat} 에서 쓰는 기본 알림 채널을 한 번만 생성합니다.
 */
public final class AppNotificationHelper {

    private AppNotificationHelper() {
    }

    public static void ensureDefaultChannel(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        String id = context.getString(R.string.default_notification_channel_id);
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        if (nm.getNotificationChannel(id) != null) {
            return;
        }
        String name = context.getString(R.string.default_notification_channel_name);
        NotificationChannel channel = new NotificationChannel(
                id,
                name,
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription(context.getString(R.string.default_notification_channel_description));
        nm.createNotificationChannel(channel);
    }

    @NonNull
    public static String defaultChannelId(@NonNull Context context) {
        return context.getString(R.string.default_notification_channel_id);
    }
}
