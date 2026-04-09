package com.bangbang.mt;

/**
 * 웹 {@code constant.js} HOST 와 동일해야 쿠키·FCM 등록 URL이 맞습니다.
 */
public final class MobileApiConfig {

    /** 끝에 슬래시 없음 */
    public static final String BASE_URL = "http://59.12.87.60:11700";

    /** FCM 알림 탭 시 기본으로 열 WebView 경로 (전체 공지 등) */
    public static final String DAILY_SALES_STATUS_URL = BASE_URL + "/dailySalesStatusNew";

    public static String fcmRegisterUrl() {
        return BASE_URL + "/api/mobile/fcm/register";
    }

    private MobileApiConfig() {
    }
}
