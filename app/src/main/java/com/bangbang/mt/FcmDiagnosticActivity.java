package com.bangbang.mt;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.firebase.messaging.FirebaseMessaging;

import java.net.InetAddress;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FcmDiagnosticActivity extends AppCompatActivity {

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final long TOKEN_CHECK_TIMEOUT_MS = 8000L;
    private static final long TOPIC_CHECK_TIMEOUT_MS = 10000L;
    private TextView tvNetwork;
    private TextView tvPlayServices;
    private TextView tvAutoTime;
    private TextView tvVpn;
    private TextView tvFirewall;
    private TextView tvFcmRoute;
    private TextView tvToken;
    private TextView tvTokenDetail;
    private TextView tvTopicResub;
    private String lastTokenErrorDump = "상세 원인: -";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_fcm_diagnostic);

        tvNetwork = findViewById(R.id.tvDiagNetwork);
        tvPlayServices = findViewById(R.id.tvDiagPlayServices);
        tvAutoTime = findViewById(R.id.tvDiagAutoTime);
        tvVpn = findViewById(R.id.tvDiagVpn);
        tvFirewall = findViewById(R.id.tvDiagFirewall);
        tvFcmRoute = findViewById(R.id.tvDiagFcmRoute);
        tvToken = findViewById(R.id.tvDiagToken);
        tvTokenDetail = findViewById(R.id.tvDiagTokenDetail);
        tvTopicResub = findViewById(R.id.tvDiagTopicResub);

        Button btnRefresh = findViewById(R.id.btnDiagRefresh);
        Button btnTestToken = findViewById(R.id.btnDiagTestToken);
        Button btnResetAndTestToken = findViewById(R.id.btnDiagResetAndTestToken);
        Button btnResubscribeAll = findViewById(R.id.btnDiagResubscribeAll);
        Button btnCopyTokenError = findViewById(R.id.btnDiagCopyTokenError);
        Button btnTimeSettings = findViewById(R.id.btnDiagOpenTimeSettings);
        Button btnNetworkSettings = findViewById(R.id.btnDiagOpenNetworkSettings);

        btnRefresh.setOnClickListener(v -> runAllChecks());
        btnTestToken.setOnClickListener(v -> runTokenCheck());
        btnResetAndTestToken.setOnClickListener(v -> runDeleteAndRetestToken());
        btnResubscribeAll.setOnClickListener(v -> runTopicResubscribeCheck());
        btnCopyTokenError.setOnClickListener(v -> copyTokenErrorDump());
        btnTimeSettings.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_DATE_SETTINGS)));
        btnNetworkSettings.setOnClickListener(v ->
                startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS)));

        runAllChecks();
    }

    private void runAllChecks() {
        updateNetworkStatus();
        updatePlayServicesStatus();
        updateAutoTimeStatus();
        updateVpnStatus();
        updateFirewallLikelyStatus();
        updateFcmRouteStatus();
        runTokenCheck();
    }

    private void runTokenCheck() {
        tvToken.setText("토큰 확인중...");
        tvTokenDetail.setText("상세 원인: -");
        lastTokenErrorDump = "상세 원인: -";
        final int requestId = (int) (System.currentTimeMillis() & 0x7fffffff);
        tvToken.setTag(requestId);
        mainHandler.postDelayed(() -> {
            Object tag = tvToken.getTag();
            if (!(tag instanceof Integer) || ((Integer) tag) != requestId) {
                return;
            }
            tvToken.setText("토큰 실패(시간초과)");
            tvTokenDetail.setText("상세 원인: getToken 응답 지연");
            lastTokenErrorDump =
                    "stage=getToken\n"
                            + "status=timeout\n"
                            + "reason=getToken response delayed over " + TOKEN_CHECK_TIMEOUT_MS + "ms";
        }, TOKEN_CHECK_TIMEOUT_MS);
        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener(task -> runOnUiThread(() -> {
                    Object tag = tvToken.getTag();
                    if (!(tag instanceof Integer) || ((Integer) tag) != requestId) {
                        return;
                    }
                    if (!task.isSuccessful()) {
                        Exception e = task.getException();
                        String msg = e != null ? e.getMessage() : "unknown";
                        String cls = e != null ? e.getClass().getSimpleName() : "UnknownException";
                        String cause = (e != null && e.getCause() != null)
                                ? e.getCause().getClass().getSimpleName() + ": " + e.getCause().getMessage()
                                : "none";
                        tvToken.setText("토큰 실패");
                        tvTokenDetail.setText("상세 원인: " + cls + " / " + msg);
                        lastTokenErrorDump = buildErrorDump("getToken", cls, msg, cause, e);
                        return;
                    }
                    String token = task.getResult();
                    if (token == null || token.isEmpty()) {
                        tvToken.setText("토큰 실패(빈값)");
                        tvTokenDetail.setText("상세 원인: getToken() 결과가 empty");
                        lastTokenErrorDump =
                                "stage=getToken\nstatus=empty_token\nreason=getToken() returned empty";
                    } else {
                        FcmPrefs.setLastFcmToken(this, token);
                        tvToken.setText("토큰 성공 (" + token.substring(0, Math.min(20, token.length())) + "...)");
                        tvTokenDetail.setText("상세 원인: 없음");
                        lastTokenErrorDump = "stage=getToken\nstatus=success";
                    }
                }));
    }

    private void runDeleteAndRetestToken() {
        tvToken.setText("FCM 토큰 테스트: deleteToken 수행 중...");
        tvTokenDetail.setText("상세 원인: 기존 토큰 삭제 후 재발급 테스트");
        FirebaseMessaging.getInstance().deleteToken()
                .addOnCompleteListener(deleteTask -> runOnUiThread(() -> {
                    if (!deleteTask.isSuccessful()) {
                        Exception e = deleteTask.getException();
                        String msg = e != null ? e.getMessage() : "unknown";
                        String cls = e != null ? e.getClass().getSimpleName() : "UnknownException";
                        String cause = (e != null && e.getCause() != null)
                                ? e.getCause().getClass().getSimpleName() + ": " + e.getCause().getMessage()
                                : "none";
                        tvToken.setText("FCM 토큰 테스트: deleteToken 실패");
                        tvTokenDetail.setText("상세 원인: " + cls + " / " + msg);
                        lastTokenErrorDump = buildErrorDump("deleteToken", cls, msg, cause, e);
                        return;
                    }
                    tvToken.setText("FCM 토큰 테스트: deleteToken 성공, 재발급 확인 중...");
                    lastTokenErrorDump = "stage=deleteToken\nstatus=success";
                    runTokenCheck();
                }));
    }

    private void runTopicResubscribeCheck() {
        final long startedAt = System.currentTimeMillis();
        final String t0 = nowTs();
        tvTopicResub.setText("재구독 테스트 시작: " + t0);
        final int requestId = (int) (startedAt & 0x7fffffff);
        tvTopicResub.setTag(requestId);

        mainHandler.postDelayed(() -> {
            Object tag = tvTopicResub.getTag();
            if (!(tag instanceof Integer) || ((Integer) tag) != requestId) {
                return;
            }
            tvTopicResub.setText("재구독 timeout\nstart=" + t0 + "\nend=" + nowTs()
                    + "\n(서버 send-all 타이밍 비교용)");
        }, TOPIC_CHECK_TIMEOUT_MS);

        FirebaseMessaging.getInstance().unsubscribeFromTopic(FcmTopicHelper.TOPIC_ALL)
                .addOnCompleteListener(unsubTask -> runOnUiThread(() -> {
                    Object tag = tvTopicResub.getTag();
                    if (!(tag instanceof Integer) || ((Integer) tag) != requestId) {
                        return;
                    }
                    String unsubTs = nowTs();
                    if (!unsubTask.isSuccessful()) {
                        String msg = unsubTask.getException() != null ? unsubTask.getException().toString() : "unknown";
                        tvTopicResub.setText("unsubscribe failed\nstart=" + t0 + "\nunsub=" + unsubTs + "\n" + msg);
                        return;
                    }
                    FirebaseMessaging.getInstance().subscribeToTopic(FcmTopicHelper.TOPIC_ALL)
                            .addOnCompleteListener(subTask -> runOnUiThread(() -> {
                                Object tag2 = tvTopicResub.getTag();
                                if (!(tag2 instanceof Integer) || ((Integer) tag2) != requestId) {
                                    return;
                                }
                                String subTs = nowTs();
                                if (subTask.isSuccessful()) {
                                    tvTopicResub.setText("re-subscribe ok\nstart=" + t0
                                            + "\nunsub=" + unsubTs
                                            + "\nsubscribe_ok=" + subTs
                                            + "\n(서버 send-all은 subscribe_ok 이후 전송)");
                                } else {
                                    String msg = subTask.getException() != null ? subTask.getException().toString() : "unknown";
                                    tvTopicResub.setText("subscribe failed\nstart=" + t0
                                            + "\nunsub=" + unsubTs
                                            + "\nsubscribe_fail=" + subTs
                                            + "\n" + msg);
                                }
                            }));
                }));
    }

    private void copyTokenErrorDump() {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) {
            return;
        }
        cm.setPrimaryClip(ClipData.newPlainText("FCM_TOKEN_DIAG", lastTokenErrorDump));
    }

    private String buildErrorDump(String stage, String code, String message, String cause, Exception e) {
        StringWriter sw = new StringWriter();
        if (e != null) {
            e.printStackTrace(new PrintWriter(sw));
        }
        return "stage=" + stage + "\n"
                + "code=" + code + "\n"
                + "message=" + message + "\n"
                + "cause=" + cause + "\n"
                + "stacktrace=\n" + sw;
    }

    private String nowTs() {
        return new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date());
    }

    private void updateNetworkStatus() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            tvNetwork.setText("네트워크: 확인 불가");
            return;
        }
        Network network = cm.getActiveNetwork();
        if (network == null) {
            tvNetwork.setText("네트워크: 연결 안 됨");
            return;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        if (caps == null) {
            tvNetwork.setText("네트워크: 연결 정보 없음");
            return;
        }
        boolean hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        boolean validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        tvNetwork.setText("네트워크: " + (hasInternet ? "인터넷 가능" : "인터넷 불가")
                + ", 검증=" + (validated ? "정상" : "미검증"));
    }

    private void updatePlayServicesStatus() {
        int status = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(this);
        if (status == ConnectionResult.SUCCESS) {
            tvPlayServices.setText("Google Play Services: 정상");
        } else {
            tvPlayServices.setText("Google Play Services: 오류 코드 " + status);
        }
    }

    private void updateAutoTimeStatus() {
        boolean autoTime;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                autoTime = Settings.Global.getInt(getContentResolver(), Settings.Global.AUTO_TIME, 0) == 1;
            } else {
                autoTime = Settings.System.getInt(getContentResolver(), Settings.System.AUTO_TIME, 0) == 1;
            }
        } catch (Exception e) {
            autoTime = false;
        }
        tvAutoTime.setText("자동 시간 설정: " + (autoTime ? "켜짐" : "꺼짐"));
    }

    private void updateVpnStatus() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            tvVpn.setText("VPN: 확인 불가");
            return;
        }
        Network network = cm.getActiveNetwork();
        NetworkCapabilities caps = network != null ? cm.getNetworkCapabilities(network) : null;
        boolean vpn = caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        tvVpn.setText("VPN 상태: " + (vpn ? "사용 중" : "미사용"));
    }

    private void updateFirewallLikelyStatus() {
        tvFirewall.setText("방화벽/차단 점검: 확인 중...");
        io.execute(() -> {
            String result;
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://firebaseinstallations.googleapis.com/generate_204");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);
                conn.setRequestMethod("GET");
                int code = conn.getResponseCode();
                result = (code == 204 || code == 200)
                        ? "방화벽/차단 점검: Firebase 엔드포인트 접근 가능"
                        : "방화벽/차단 점검: 응답 코드 " + code;
            } catch (Exception e) {
                result = "방화벽/차단 점검: 접근 실패 (" + e.getClass().getSimpleName() + ")";
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
            final String uiResult = result;
            runOnUiThread(() -> tvFirewall.setText(uiResult));
        });
    }

    private void updateFcmRouteStatus() {
        tvFcmRoute.setText("FCM 경로 점검: 확인 중...");
        io.execute(() -> {
            StringBuilder sb = new StringBuilder();
            sb.append("FCM 경로 점검\n");
            sb.append(probeHost("firebaseinstallations.googleapis.com")).append('\n');
            sb.append(probeHost("fcmregistrations.googleapis.com")).append('\n');
            sb.append(probeHost("fcm.googleapis.com"));
            final String result = sb.toString();
            runOnUiThread(() -> tvFcmRoute.setText(result));
        });
    }

    private String probeHost(String host) {
        String dns;
        try {
            InetAddress addr = InetAddress.getByName(host);
            dns = "DNS ok(" + addr.getHostAddress() + ")";
        } catch (Exception e) {
            return host + " -> DNS fail(" + e.getClass().getSimpleName() + ")";
        }

        HttpURLConnection conn = null;
        try {
            URL url = new URL("https://" + host + "/generate_204");
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setRequestMethod("GET");
            int code = conn.getResponseCode();
            return host + " -> " + dns + ", HTTP " + code;
        } catch (Exception e) {
            return host + " -> " + dns + ", HTTP fail(" + e.getClass().getSimpleName() + ")";
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
