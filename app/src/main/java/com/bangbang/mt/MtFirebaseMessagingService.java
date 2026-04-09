package com.bangbang.mt;

import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.PendingIntentCompat;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;
import java.util.Objects;

/**
 * 웹/서버에서 보낸 FCM 메시지를 수신해 로컬 알림으로 표시합니다.
 * <p>
 * 포그라운드에서는 반드시 여기서 알림을 띄워야 하고,
 * 백그라운드에서 {@code notification} 페이로드만 쓰는 경우 시스템이 표시할 때도
 * {@code default_notification_channel_id} 메타데이터와 동일한 채널이 필요합니다.
 */
public class MtFirebaseMessagingService extends FirebaseMessagingService {
    private static final String TAG = "FcmReceive";

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        Log.i(TAG, "onNewToken issued, len=" + token.length());
        FcmTokenRegistrar.registerWithKnownToken(this, token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);
        logIncomingMessage(remoteMessage);
        AppNotificationHelper.ensureDefaultChannel(this);

        Map<String, String> data = remoteMessage.getData();
        if (!data.isEmpty() && MobileFcmResultNotifier.tryShowFromFcmData(this, data)) {
            return;
        }

        String title = null;
        String body = null;
        RemoteMessage.Notification notification = remoteMessage.getNotification();
        if (notification != null) {
            title = notification.getTitle();
            body = notification.getBody();
        }
        if (TextUtils.isEmpty(title) && data.containsKey("title")) {
            title = data.get("title");
        }
        if (TextUtils.isEmpty(body)) {
            if (data.containsKey("body")) {
                body = data.get("body");
            } else if (data.containsKey("message")) {
                body = data.get("message");
            }
        }
        if (TextUtils.isEmpty(body)) {
            return;
        }
        if (TextUtils.isEmpty(title)) {
            title = getString(R.string.app_name);
        }

        String urlHint = null;
        if (data.containsKey("url")) {
            urlHint = data.get("url");
        } else if (data.containsKey("link")) {
            urlHint = data.get("link");
        } else if (data.containsKey("openUrl")) {
            urlHint = data.get("openUrl");
        }
        Intent open = MainActivity.buildMainLaunchIntent(this, urlHint);
        PendingIntent contentIntent = PendingIntentCompat.getActivity(
                this,
                0,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT,
                false);

        String channelId = AppNotificationHelper.defaultChannelId(this);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(contentIntent)
                .setAutoCancel(true);

        NotificationManager nm = Objects.requireNonNull(getSystemService(NotificationManager.class));
        int notificationId = notificationId(remoteMessage);
        nm.notify(notificationId, builder.build());
        Log.i(TAG, "notify posted id=" + notificationId + ", title=" + title);
    }

    private static int notificationId(@NonNull RemoteMessage remoteMessage) {
        String mid = remoteMessage.getMessageId();
        if (!TextUtils.isEmpty(mid)) {
            return mid.hashCode();
        }
        return (int) (System.currentTimeMillis() & Integer.MAX_VALUE);
    }

    private void logIncomingMessage(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        RemoteMessage.Notification n = remoteMessage.getNotification();
        StringBuilder sb = new StringBuilder();
        sb.append("received")
                .append(" messageId=").append(remoteMessage.getMessageId())
                .append(", from=").append(remoteMessage.getFrom())
                .append(", sentTime=").append(remoteMessage.getSentTime())
                .append(", ttl=").append(remoteMessage.getTtl())
                .append(", collapseKey=").append(remoteMessage.getCollapseKey())
                .append(", hasData=").append(!data.isEmpty())
                .append(", dataSize=").append(data.size())
                .append(", hasNotification=").append(n != null);
        if (n != null) {
            sb.append(", notifTitle=").append(n.getTitle())
                    .append(", notifBody=").append(n.getBody());
        }
        Log.i(TAG, sb.toString());

        if (!data.isEmpty()) {
            int count = 0;
            for (Map.Entry<String, String> e : data.entrySet()) {
                Log.i(TAG, "data[" + e.getKey() + "]=" + e.getValue());
                count++;
                if (count >= 10) {
                    if (data.size() > 10) {
                        Log.i(TAG, "data[...] truncated, total=" + data.size());
                    }
                    break;
                }
            }
        }
    }

}
