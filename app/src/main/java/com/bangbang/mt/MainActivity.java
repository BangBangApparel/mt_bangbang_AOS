package com.bangbang.mt;

import androidx.appcompat.app.AppCompatActivity;

import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.os.Bundle;
import android.os.Handler;
import android.widget.ImageView;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.util.Log;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import java.security.NoSuchAlgorithmException;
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

public class MainActivity extends AppCompatActivity {

    private static final int SPLASH_DURATION = 3000; // 스플래시 화면을 표시할 시간 (밀리초 단위)
    private WebView webView;
    private static final String TAG = "MainActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 캡처 방지 설정
        setupScreenCaptureProtection();

        setContentView(R.layout.activity_main);

        // 스플래시 이미지를 참조하고 보이는지 확인
        ImageView imageSplash = findViewById(R.id.imageSplash);

        // 일정 시간이 지난 후에 스플래시 화면을 숨김
        new Handler().postDelayed(() -> {
            imageSplash.setVisibility(View.GONE); // 스플래시 화면 숨기기
        }, SPLASH_DURATION);

        webView = findViewById(R.id.webView);
        WebSettings webSettings = webView.getSettings();

        // JavaScript 설정
        webSettings.setJavaScriptEnabled(true); // 자바스크립트 활성화
        webSettings.setDomStorageEnabled(true); // DOM Storage 활성화
        webSettings.setDatabaseEnabled(true); // 데이터베이스 활성화

        // 보안 설정
        webSettings.setAllowFileAccess(true);
        webSettings.setAllowContentAccess(true);
        webSettings.setLoadsImagesAutomatically(true);

        // 줌 설정
        webSettings.setTextZoom(100); // 텍스트 줌 비율 고정
        webSettings.setSupportZoom(true);
        webSettings.setBuiltInZoomControls(true);
        webSettings.setDisplayZoomControls(false);

        // 기타 설정
        webSettings.setUseWideViewPort(true);
        webSettings.setLoadWithOverviewMode(true);
        webSettings.setCacheMode(WebSettings.LOAD_DEFAULT);

        // WebViewClient 설정 (페이지 로딩 처리)
        webView.setWebViewClient(new WebViewClient() {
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
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                Log.e(TAG, "WebView 오류: " + error.getDescription());
            }
        });

        // WebChromeClient 설정 (JavaScript alert, console 등 처리)
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(android.webkit.ConsoleMessage consoleMessage) {
                Log.d(TAG, "JavaScript Console: " + consoleMessage.message());
                return true;
            }
        });

        // URL 로드
        webView.loadUrl("http://59.12.87.60:11700");
        //webView.loadUrl("http://10.20.6.41:11700");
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

    @Override
    protected void onResume() {
        super.onResume();

        // 앱이 포그라운드로 돌아올 때마다 캡처 방지 재설정
        setupScreenCaptureProtection();

        // 앱이 다시 포그라운드로 올라왔을 때 WebView의 자바스크립트 함수 refresh() 실행
        //callJavaScriptFunction("refresh");

        if (webView != null) {
            webView.loadUrl("http://59.12.87.60:11700");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();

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