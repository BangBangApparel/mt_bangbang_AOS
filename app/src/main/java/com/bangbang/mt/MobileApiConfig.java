package com.bangbang.mt;

/**
 * 웹 {@code constant.js} HOST 와 동일해야 쿠키·FCM 등록 URL이 맞습니다.
 */
public final class MobileApiConfig {

    /** 끝에 슬래시 없음 */
    public static final String BASE_URL = "http://59.12.87.60:11700";

    /** FCM 알림 탭 시 기본으로 열 WebView 경로 (전체 공지 등) */
    public static final String DAILY_SALES_STATUS_URL = BASE_URL + "/dailySalesStatusNew";
    /** 네이티브 로그인 성공 후 진입할 관리자 메인 URL */
    public static final String ADMIN_MAIN_URL = BASE_URL + "/main.html?view=admin-main";

    public static String fcmRegisterUrl() {
        return BASE_URL + "/api/mobile/fcm/register";
    }

    public static String userLoginUrl() {
        return BASE_URL + "/api/users/login";
    }

    public static String userMeUrl() {
        return BASE_URL + "/api/users/me";
    }

    public static String sessionRemainingUrl() {
        return BASE_URL + "/api/users/session-remaining-time";
    }

    public static String sessionResetUrl() {
        return BASE_URL + "/api/users/reset-session-timer";
    }

    public static String userLogoutUrl() {
        return BASE_URL + "/api/users/logout";
    }

    private MobileApiConfig() {
    }
}
