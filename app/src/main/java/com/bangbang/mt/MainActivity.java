package com.bangbang.mt;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.ImageView;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.CookieManager;
import android.webkit.JsResult;
import android.webkit.JsPromptResult;
import android.webkit.WebResourceResponse;
import android.util.Log;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import java.security.NoSuchAlgorithmException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
// 캡처 방지를 위한 import 추가
import android.view.WindowManager;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import android.Manifest;
import android.widget.EditText;
import android.text.InputType;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    /** FCM 알림 탭 시 {@link WebView}에 로드할 URL (없으면 {@link #START_URL}) */
    public static final String EXTRA_WEBVIEW_URL = "com.bangbang.mt.EXTRA_WEBVIEW_URL";

    private static final int REQ_POST_NOTIFICATIONS = 1001;
    private static final int SPLASH_DURATION = 3000; // 스플래시 화면을 표시할 시간 (밀리초 단위)
    /** 웹 scripts/common/constant.js 의 HOST 와 동일 호스트·포트 유지 */
    private static final String START_URL = MobileApiConfig.BASE_URL + "/";
    /**
     * 실제 Chrome(Android)과 유사한 UA — 기본 WebView UA의 "; wv)" 는 서버·캐시가 다르게 동작할 수 있음.
     * AdminLTE+iCheck 는 모바일 뷰포트에서 데스크톱 UA보다 모바일 Chrome UA가 탭·체크 영역에 유리한 경우가 많음.
     */
    private static final String WEBVIEW_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";

    private WebView webView;
    private static final String TAG = "MainActivity";
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingVisibilityNudge;
    private String lastHistoryUrl = "";
    /** 관리자 FCM 폼 DOM이 늦게 붙거나 SPA 전환 직후일 때 재주입 */
    private static final long[] ADMIN_FCM_INJECT_DELAYS_MS = {0L, 400L, 1200L, 3000L};

    /**
     * FCM 알림 탭용 Intent. {@code urlFromFcmData} 가 비면 {@link MobileApiConfig#DAILY_SALES_STATUS_URL} 사용.
     */
    public static Intent buildMainLaunchIntent(Context context, @Nullable String urlFromFcmData) {
        Intent i = new Intent(context, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        i.putExtra(EXTRA_WEBVIEW_URL, resolveOpenUrlFromFcm(urlFromFcmData));
        return i;
    }

    private static String resolveOpenUrlFromFcm(@Nullable String hint) {
        if (hint != null && !hint.trim().isEmpty()) {
            return hint.trim();
        }
        return MobileApiConfig.DAILY_SALES_STATUS_URL;
    }

    private static String resolveInitialWebUrl(Intent intent) {
        if (intent != null && intent.hasExtra(EXTRA_WEBVIEW_URL)) {
            String u = intent.getStringExtra(EXTRA_WEBVIEW_URL);
            if (u != null && !u.trim().isEmpty()) {
                return u.trim();
            }
        }
        return START_URL;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 캡처 방지 설정
        setupScreenCaptureProtection();

        setContentView(R.layout.activity_main);

        AppNotificationHelper.ensureDefaultChannel(this);
        requestPostNotificationsIfNeeded();
        FcmTopicHelper.subscribeAll(this);
        FcmTokenRegistrar.registerOnBackground(this);

        // 스플래시 이미지를 참조하고 보이는지 확인
        ImageView imageSplash = findViewById(R.id.imageSplash);

        webView = findViewById(R.id.webView);
        WebSettings webSettings = webView.getSettings();
        webSettings.setUserAgentString(WEBVIEW_USER_AGENT);

        // 세션·쿠키 (로그인 후 조회 API가 쿠키에 의존하는 경우 필요)
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookieManager.setAcceptThirdPartyCookies(webView, true);
        }

        // JavaScript 설정
        webSettings.setJavaScriptEnabled(true); // 자바스크립트 활성화
        webSettings.setDomStorageEnabled(true); // DOM Storage 활성화
        webSettings.setDatabaseEnabled(true); // 데이터베이스 활성화

        // 로그인 페이지가 HTTP인데 fonts.googleapis.com 등 HTTPS 리소스 로드 → WebView에서 허용
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            webSettings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        // 보안 설정
        webSettings.setAllowFileAccess(true);
        webSettings.setAllowContentAccess(true);
        webSettings.setLoadsImagesAutomatically(true);

        // 줌 설정
        webSettings.setTextZoom(100); // 텍스트 줌 비율 고정
        webSettings.setSupportZoom(true);
        webSettings.setBuiltInZoomControls(true);
        webSettings.setDisplayZoomControls(false);

        // viewport meta(width=device-width) 있는 BangBang — overview 모드 끄면 체크박스(iCheck)·버튼 탭이 더 안정적
        webSettings.setUseWideViewPort(true);
        webSettings.setLoadWithOverviewMode(false);
        webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);
        webSettings.setJavaScriptCanOpenWindowsAutomatically(true);

        webView.addJavascriptInterface(new WebBridgeMobileFcm(MainActivity.this), "AndroidBridge");

        // WebViewClient 설정 (페이지 로딩 처리)
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
                if (url == null || url.equals(lastHistoryUrl)) {
                    return;
                }
                lastHistoryUrl = url;
                Log.d(TAG, "히스토리 URL 변경: " + url);
                // SPA 라우트 전환 시에도 일부 화면은 visibility/focus 이후에만 fetch 함 → 짧은 지연 후 이벤트 전달
                scheduleVisibilityNudge();
                // onPageFinished 가 다시 오지 않는 경우 관리자 폼에 토큰·deviceId 재주입
                injectAdminFcmRegisterFields();
                injectAdminFcmSendAllHook();
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // 모든 URL을 WebView 내에서 로드
                String url = request.getUrl().toString();
                Log.d(TAG, "URL 로딩 요청: " + url);

                // tel: 프로토콜 처리
                if (url.startsWith("tel:")) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_DIAL);
                        intent.setData(Uri.parse(url));
                        startActivity(intent);
                        return true; // WebView에서 처리하지 않음
                    } catch (Exception e) {
                        Log.e(TAG, "전화 연결 오류: " + e.getMessage());
                        return true;
                    }
                }

                // mailto: 프로토콜 처리
                if (url.startsWith("mailto:")) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_SENDTO);
                        intent.setData(Uri.parse(url));
                        startActivity(intent);
                        return true;
                    } catch (Exception e) {
                        Log.e(TAG, "이메일 연결 오류: " + e.getMessage());
                        return true;
                    }
                }

                // 기타 외부 앱으로 열어야 하는 URL들
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    // 웹 URL은 WebView 내에서 처리
                    return false;
                }

                // 기타 프로토콜은 기본 브라우저에서 열기
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    startActivity(intent);
                    return true;
                } catch (Exception e) {
                    Log.e(TAG, "외부 앱 실행 오류: " + e.getMessage());
                    return true;
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                Log.d(TAG, "페이지 로딩 완료: " + url);

                // 페이지 로딩 완료 후 JavaScript 함수 호출 가능
                // 예: 세션 타이머 초기화
                webView.evaluateJavascript("javascript:if(typeof initSessionTimer === 'function') { initSessionTimer(); }", null);
                scheduleVisibilityNudge();
                injectAdminFcmRegisterFields();
                injectAdminFcmSendAllHook();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                Log.e(TAG, "WebView 오류: " + error.getDescription());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && request != null && request.isForMainFrame()) {
                    String url = request.getUrl() != null ? request.getUrl().toString() : null;
                    if (isOurServerUrl(url)) {
                        showServerErrorPage(view);
                    }
                }
            }

            @Override
            public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) {
                super.onReceivedHttpError(view, request, errorResponse);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && request != null && request.isForMainFrame()
                        && errorResponse != null) {
                    int code = errorResponse.getStatusCode();
                    if (code >= 500 && isOurServerUrl(request.getUrl().toString())) {
                        showServerErrorPage(view);
                    }
                }
            }

            @SuppressWarnings("deprecation")
            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M && isOurServerUrl(failingUrl)) {
                    showServerErrorPage(view);
                }
            }
        });

        // WebChromeClient 설정 — alert 는 네이티브 다이얼로그(URL 노출 없음, 제목만 "알림")
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("알림")
                        .setMessage(message != null ? message : "")
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> result.confirm())
                        .setOnCancelListener(dialog -> result.confirm())
                        .setCancelable(true)
                        .show();
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("알림")
                        .setMessage(message != null ? message : "")
                        .setPositiveButton(android.R.string.ok, (dialog, which) -> result.confirm())
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> result.cancel())
                        .setOnCancelListener(dialog -> result.cancel())
                        .setCancelable(true)
                        .show();
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue,
                    JsPromptResult result) {
                final EditText input = new EditText(MainActivity.this);
                input.setText(defaultValue != null ? defaultValue : "");
                input.setInputType(InputType.TYPE_CLASS_TEXT);
                int pad = (int) (16 * getResources().getDisplayMetrics().density);
                input.setPadding(pad, pad, pad, pad);
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("알림")
                        .setMessage(message != null ? message : "")
                        .setView(input)
                        .setPositiveButton(android.R.string.ok, (dialog, which) ->
                                result.confirm(input.getText().toString()))
                        .setNegativeButton(android.R.string.cancel, (dialog, which) -> result.cancel())
                        .setOnCancelListener(dialog -> result.cancel())
                        .setCancelable(true)
                        .show();
                return true;
            }

            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                Log.d(TAG, "JavaScript Console: " + consoleMessage.message());
                return true;
            }
        });

        // loadUrl 결과는 비동기 — 실패는 onReceivedError / onReceivedHttpError → showServerErrorPage()
        webView.loadUrl(resolveInitialWebUrl(getIntent()));

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            imageSplash.setVisibility(View.GONE);
            webView.bringToFront();
            webView.requestFocus(View.FOCUS_DOWN);
        }, SPLASH_DURATION);
    }

    /**
     * SPA·visibility API에 묶인 자동 조회를 위해 이벤트를 한 번 보냄 (중복은 schedule에서 디바운스).
     */
    /** START_URL 과 동일 호스트·포트(배포 서버) 요청인지 */
    private boolean isOurServerUrl(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        Uri u = Uri.parse(url);
        Uri base = Uri.parse(START_URL);
        if (u.getHost() == null || base.getHost() == null) {
            return false;
        }
        if (!u.getHost().equalsIgnoreCase(base.getHost())) {
            return false;
        }
        int up = u.getPort();
        int bp = base.getPort();
        if (up == -1) {
            up = "https".equalsIgnoreCase(u.getScheme()) ? 443 : 80;
        }
        if (bp == -1) {
            bp = "https".equalsIgnoreCase(base.getScheme()) ? 443 : 80;
        }
        return up == bp;
    }

    /** 네트워크 오류·5xx 등으로 START_URL 서버에 접속하지 못할 때 안내 페이지만 표시 */
    private void showServerErrorPage(WebView view) {
        if (view == null) {
            return;
        }
        String html = "<!DOCTYPE html><html><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<style>body{font-family:sans-serif;text-align:center;padding:48px 20px;"
                + "background:#f0f2f5;font-size:17px;line-height:1.7;color:#222;}"
                + ".box{background:#fff;border-radius:12px;padding:36px 24px;"
                + "box-shadow:0 4px 16px rgba(0,0,0,.08);max-width:420px;margin:40px auto 0;}"
                + "strong{font-size:20px;color:#c0392b;display:block;margin-bottom:12px;}</style></head><body>"
                + "<div class=\"box\"><strong>서버접속실패</strong><br><br>전산실문의</div>"
                + "</body></html>";
        view.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    }

    private void scheduleVisibilityNudge() {
        if (webView == null) {
            return;
        }
        if (pendingVisibilityNudge != null) {
            mainHandler.removeCallbacks(pendingVisibilityNudge);
        }
        pendingVisibilityNudge = () -> {
            pendingVisibilityNudge = null;
            if (webView == null) {
                return;
            }
            String js =
                    "(function(){try{"
                            + "document.dispatchEvent(new Event('visibilitychange'));"
                            + "window.dispatchEvent(new Event('focus'));"
                            + "window.dispatchEvent(new Event('pageshow'));"
                            + "}catch(e){}})();";
            webView.evaluateJavascript(js, null);
        };
        mainHandler.postDelayed(pendingVisibilityNudge, 280);
    }

    /**
     * 관리자 FCM 등록 폼: {@code #admin-fcm-reg-token} 에는 FCM 토큰, {@code #admin-fcm-reg-device-id} 에는 사용자 ID 자동 입력.
     * 토큰/사용자 ID가 없으면 각 필드에 {@code 없음} 을 넣음.
     */
    /** 첫 인자는 FCM 토큰 → {@code #admin-fcm-reg-token}, 둘째는 사용자 ID → {@code #admin-fcm-reg-device-id}. */
    private static String buildAdminFcmInjectJs(String tokenForField, String userIdForField) {
        return "(function(){"
                + "var fcmTokenVal=" + JSONObject.quote(tokenForField) + ";"
                + "var userIdVal=" + JSONObject.quote(userIdForField) + ";"
                + "var elToken=document.getElementById('admin-fcm-reg-token');"
                + "var elDevice=document.getElementById('admin-fcm-reg-device-id');"
                + "if(elToken)elToken.value=fcmTokenVal;"
                + "if(elDevice)elDevice.value=userIdVal;"
                + "})();";
    }

    private void scheduleAdminFcmInjectJs(String js) {
        for (long delayMs : ADMIN_FCM_INJECT_DELAYS_MS) {
            mainHandler.postDelayed(() -> {
                if (webView != null) {
                    webView.evaluateJavascript(js, null);
                }
            }, delayMs);
        }
    }

    /** 앱 실행 직후 FCM 등록 토큰을 클립보드에 넣음(다른 앱에 붙여넣기용). */
    private void copyFcmTokenToClipboardOnLaunch() {
        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener((Task<String> task) -> {
                    mainHandler.post(() -> {
                        String token = null;
                        if (task.isSuccessful() && task.getResult() != null && !task.getResult().isEmpty()) {
                            token = task.getResult();
                        }
                        if (token == null || token.isEmpty()) {
                            token = FcmPrefs.getLastFcmToken(MainActivity.this);
                        }
                        if (token == null || token.isEmpty()) {
                            return;
                        }
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name) + " FCM", token));
                        }
                    });
                });
    }

    /** 앱 시작 시 전체 공지(FCM 토픽 all) 안내 팝업 */
    private void showFcmTokenPopupOnLaunch() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_fcm_token, null);
        Button btnOpenDiag = dialogView.findViewById(R.id.btnOpenFcmDiagnosticsFromPopup);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("FCM 진단")
                .setView(dialogView)
                .setPositiveButton(android.R.string.ok, null)
                .setCancelable(true)
                .create();
        btnOpenDiag.setOnClickListener(v -> {
            startActivity(new Intent(MainActivity.this, FcmDiagnosticActivity.class));
            dialog.dismiss();
        });
        dialog.show();
    }

    private void injectAdminFcmRegisterFields() {
        String pushUserId = FcmPrefs.getPushUserId(MainActivity.this);
        final String userIdForField = (pushUserId != null && !pushUserId.isEmpty()) ? pushUserId : "없음";
        String cached = FcmPrefs.getLastFcmToken(MainActivity.this);
        String cachedForField = (cached != null && !cached.isEmpty()) ? cached : "없음";
        // getToken() 전에도 캐시로 즉시 채움 (DOM·SPA 타이밍 대비)
        scheduleAdminFcmInjectJs(buildAdminFcmInjectJs(cachedForField, userIdForField));

        FirebaseMessaging.getInstance().getToken()
                .addOnCompleteListener((Task<String> task) -> {
                    String token = null;
                    if (task.isSuccessful() && task.getResult() != null && !task.getResult().isEmpty()) {
                        token = task.getResult();
                    }
                    if (token == null || token.isEmpty()) {
                        token = FcmPrefs.getLastFcmToken(MainActivity.this);
                    }
                    if (token != null && !token.isEmpty()) {
                        FcmPrefs.setLastFcmToken(MainActivity.this, token);
                    }
                    final String tokenForField = (token != null && !token.isEmpty()) ? token : "없음";
                    final String js = buildAdminFcmInjectJs(tokenForField, userIdForField);
                    mainHandler.post(() -> scheduleAdminFcmInjectJs(js));
                });
    }

    /** 관리자 send-all 버튼 성공 상태를 감지해 네이티브 알림으로도 보여줌. */
    private void injectAdminFcmSendAllHook() {
        final String js =
                "(function(){"
                        + "if(window.__mtSendAllHookBound){return;}window.__mtSendAllHookBound=true;"
                        + "function bind(){"
                        + "var btn=document.getElementById('admin-fcm-send-all-btn');"
                        + "if(!btn){return false;}"
                        + "if(btn.__mtBound){return true;}btn.__mtBound=true;"
                        + "btn.addEventListener('click',function(){"
                        + "var titleEl=document.getElementById('admin-fcm-all-title');"
                        + "var bodyEl=document.getElementById('admin-fcm-all-body');"
                        + "var statusEl=document.getElementById('admin-fcm-send-all-status');"
                        + "var title=(titleEl&&titleEl.value)||'';"
                        + "var body=(bodyEl&&bodyEl.value)||'';"
                        + "var n=0;"
                        + "var t=setInterval(function(){"
                        + "n++;"
                        + "if(!statusEl){statusEl=document.getElementById('admin-fcm-send-all-status');}"
                        + "var s=(statusEl&&statusEl.textContent)||'';"
                        + "if(s.indexOf('전송 완료')!==-1){"
                        + "clearInterval(t);"
                        + "if(window.AndroidBridge&&AndroidBridge.showFcmApiResult){"
                        + "var p={status:'ok',targetUserId:'all',sent:1,results:[{topic:'all'}],warning:'제목: '+title+'\\n내용: '+body};"
                        + "AndroidBridge.showFcmApiResult(JSON.stringify(p));"
                        + "}"
                        + "}"
                        + "if(s.indexOf('실패:')!==-1||n>40){clearInterval(t);}"
                        + "},300);"
                        + "});"
                        + "return true;"
                        + "}"
                        + "if(bind()){return;}"
                        + "var tries=0;"
                        + "var timer=setInterval(function(){tries++;if(bind()||tries>20){clearInterval(timer);}},500);"
                        + "})();";
        mainHandler.post(() -> {
            if (webView != null) {
                webView.evaluateJavascript(js, null);
            }
        });
    }

    /**
     * 화면 캡처 방지 설정
     */
    private void setupScreenCaptureProtection() {
        // 1. FLAG_SECURE 설정으로 스크린샷 방지
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
        );

        // 2. 화면 녹화 방지 (Android 10 이상)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setShowWhenLocked(false);
            setTurnScreenOn(false);
        }
    }

    /**
     * Android에서 세션 초기화 함수 호출
     */
    private void resetSessionFromAndroid() {
        if (webView != null) {
            webView.evaluateJavascript("javascript:if(typeof resetSessionTimer === 'function') { resetSessionTimer(); }", null);
        }
    }

    /**
     * JavaScript 함수 존재 여부 확인 후 호출
     */
    private void callJavaScriptFunction(String functionName) {
        if (webView != null) {
            String script = "javascript:if(typeof " + functionName + " === 'function') { " + functionName + "(); }";
            webView.evaluateJavascript(script, null);
        }
    }

    private void requestPostNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        ActivityCompat.requestPermissions(
                this,
                new String[]{Manifest.permission.POST_NOTIFICATIONS},
                REQ_POST_NOTIFICATIONS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
            @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_POST_NOTIFICATIONS) {
            return;
        }
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            FcmTopicHelper.subscribeAll(this);
            FcmTokenRegistrar.registerOnBackground(this);
        } else {
            Log.d(TAG, "POST_NOTIFICATIONS 거부됨 — 알림이 표시되지 않을 수 있음");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (webView != null && intent != null && intent.hasExtra(EXTRA_WEBVIEW_URL)) {
            String u = intent.getStringExtra(EXTRA_WEBVIEW_URL);
            if (u != null && !u.trim().isEmpty()) {
                webView.loadUrl(u.trim());
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // 앱이 포그라운드로 돌아올 때마다 캡처 방지 재설정
        setupScreenCaptureProtection();

        // 포그라운드 복귀 시 전체 loadUrl 하면 SPA 상태·조회 결과가 초기화되므로 하지 않음.
        if (webView != null) {
            scheduleVisibilityNudge();
        }
        // send-all 수신 보장을 위해 복귀 시점에도 토픽 구독 재확인
        FcmTopicHelper.subscribeAll(this);
    }

    @Override
    protected void onPause() {
        super.onPause();

        // 세션 쿠키를 디스크에 반영 (로그인·조회 API 일관성)
        CookieManager.getInstance().flush();

        // 앱이 백그라운드로 갈 때도 캡처 방지 유지
        setupScreenCaptureProtection();
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}