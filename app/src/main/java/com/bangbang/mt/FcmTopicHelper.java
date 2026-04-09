package com.bangbang.mt;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessaging;

/**
 * 서버 FCM HTTP v1 {@code message.topic = "all"} 전송과 대응.
 * {@link FirebaseMessaging#subscribeToTopic(String)} 는 최소 1회 성공해야 해당 기기로 토픽 알림이 도착합니다.
 */
public final class FcmTopicHelper {

    public static final String TOPIC_ALL = "all";
    private static final String TAG = "FcmTopic";
    private static final long[] RETRY_SCHEDULE_MS = {0L, 3000L, 8000L, 15000L, 30000L};
    private static final long ATTEMPT_TIMEOUT_MS = 12000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int runSeq = 0;
    private static boolean inFlight = false;

    private FcmTopicHelper() {
    }

    /**
     * {@code all} 토픽 구독. 앱 시작 직후 토큰 준비 지연을 고려해 다단계 재시도합니다.
     */
    public static void subscribeAll(@NonNull Context context) {
        Context app = context.getApplicationContext();
        synchronized (FcmTopicHelper.class) {
            runSeq++;
        }
        final int seq = runSeq;
        Log.i(TAG, "subscribeAll requested, pkg=" + app.getPackageName() + ", seq=" + seq);
        for (int i = 0; i < RETRY_SCHEDULE_MS.length; i++) {
            final int attempt = i + 1;
            final long delay = RETRY_SCHEDULE_MS[i];
            MAIN.postDelayed(() -> subscribeAllAttempt(seq, attempt), delay);
        }
    }

    private static void subscribeAllAttempt(final int seq, final int attempt) {
        synchronized (FcmTopicHelper.class) {
            if (seq != runSeq) {
                Log.i(TAG, "subscribeToTopic(" + TOPIC_ALL + ") skip stale seq=" + seq + ", attempt=" + attempt);
                return;
            }
            if (inFlight) {
                Log.i(TAG, "subscribeToTopic(" + TOPIC_ALL + ") skip inFlight, seq=" + seq + ", attempt=" + attempt);
                return;
            }
            inFlight = true;
        }
        Log.i(TAG, "subscribeToTopic(" + TOPIC_ALL + ") start (seq=" + seq + ", attempt=" + attempt + ")");
        MAIN.postDelayed(() -> {
            synchronized (FcmTopicHelper.class) {
                if (seq == runSeq && inFlight) {
                    inFlight = false;
                    Log.w(TAG, "subscribeToTopic(" + TOPIC_ALL + ") timeout (seq=" + seq + ", attempt=" + attempt + ")");
                }
            }
        }, ATTEMPT_TIMEOUT_MS);
        FirebaseMessaging.getInstance().subscribeToTopic(TOPIC_ALL)
                .addOnCompleteListener(task -> {
                    synchronized (FcmTopicHelper.class) {
                        inFlight = false;
                    }
                    if (task.isSuccessful()) {
                        Log.i(TAG, "subscribeToTopic(" + TOPIC_ALL + ") ok (seq=" + seq + ", attempt=" + attempt + ")");
                        return;
                    }
                    Log.w(TAG, "subscribeToTopic(" + TOPIC_ALL + ") failed (seq=" + seq + ", attempt=" + attempt + ")", task.getException());
                });
    }
}
