package com.bangbang.mt;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 네이티브 세션 로그인 화면. */
public class LoginActivity extends AppCompatActivity {

    private static final String ID_REGEX = "^[A-Z0-9]+$";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private EditText etUserId;
    private EditText etPassword;
    private TextView tvStatus;
    private View progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        etUserId = findViewById(R.id.etLoginUserId);
        etPassword = findViewById(R.id.etLoginPassword);
        tvStatus = findViewById(R.id.tvLoginStatus);
        progress = findViewById(R.id.pbLogin);
        Button btnLogin = findViewById(R.id.btnLogin);
        bindUpperAlphaNumIdFilter();

        btnLogin.setOnClickListener(v -> doLogin());
        verifySessionAndAutoEnter();
    }

    private void bindUpperAlphaNumIdFilter() {
        etUserId.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (s == null) {
                    return;
                }
                String raw = s.toString();
                String normalized = raw.toUpperCase().replaceAll("[^A-Z0-9]", "");
                if (!raw.equals(normalized)) {
                    etUserId.removeTextChangedListener(this);
                    etUserId.setText(normalized);
                    etUserId.setSelection(normalized.length());
                    etUserId.addTextChangedListener(this);
                }
            }
        });
    }

    private void verifySessionAndAutoEnter() {
        if (!SessionHttpClient.hasSessionCookie()) {
            return;
        }
        setLoading(true, "세션 확인 중...");
        io.execute(() -> {
            SessionHttpClient.ApiResult me = SessionHttpClient.me();
            runOnUiThread(() -> {
                if (me.looksLoggedIn()) {
                    SessionCookieBridge.syncToWebView(this);
                    goMain();
                } else {
                    setLoading(false, "다시 로그인해 주세요.");
                }
            });
        });
    }

    private void doLogin() {
        String id = etUserId.getText() != null ? etUserId.getText().toString().trim() : "";
        String pw = etPassword.getText() != null ? etPassword.getText().toString() : "";
        String type = "ADMIN";
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(pw)) {
            tvStatus.setText("아이디/비밀번호를 입력하세요.");
            return;
        }
        if (!id.matches(ID_REGEX)) {
            tvStatus.setText("아이디는 대문자 영문+숫자만 입력 가능합니다.");
            return;
        }

        setLoading(true, "로그인 중...");
        io.execute(() -> {
            SessionHttpClient.ApiResult r = SessionHttpClient.login(id, pw, type);
            SessionHttpClient.ApiResult me = SessionHttpClient.me();
            runOnUiThread(() -> {
                if (r.ok && me.looksLoggedIn()) {
                    // 네이티브 로그인 성공 직후 userId 기준 FCM 등록 트리거
                    FcmPrefs.setPushUserId(this, id);
                    String cached = FcmPrefs.getLastFcmToken(this);
                    if (cached != null && !cached.isEmpty()) {
                        FcmTokenRegistrar.registerWithKnownToken(this, cached);
                    }
                    FcmTokenRegistrar.registerOnBackground(this);
                    SessionCookieBridge.syncToWebView(this);
                    goMain();
                } else {
                    String msg = "로그인 실패";
                    if (r.error != null) {
                        msg += ": " + r.error.getClass().getSimpleName();
                    } else if (!TextUtils.isEmpty(r.body)) {
                        msg += " (HTTP " + r.httpStatus + ")";
                    }
                    setLoading(false, msg);
                }
            });
        });
    }

    private void setLoading(boolean loading, @NonNull String message) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        tvStatus.setText(message);
    }

    private void goMain() {
        Intent i = MainActivity.buildMainLaunchIntent(this, MobileApiConfig.ADMIN_MAIN_URL);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
