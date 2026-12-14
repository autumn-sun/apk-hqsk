package com.phoenix.core;

public interface Constants {

    String TAG = BuildConfig.DEFAULT_TAG;

    // Notification
    String NOTI_SMALL_ICON_ID = "noti_small_icon_id";
    String NOTI_LARGE_ICON_ID = "noti_large_icon_id";
    String NOTI_TITLE = "noti_title";
    String NOTI_TEXT = "noti_text";
    String NOTI_ONGOING = "noti_ongoing";
    String NOTI_WHEN = "noti_when";
    String NOTI_PRIORITY = "noti_priority";
    String NOTI_IMPORTANCE = "noti_importance";
    String NOTI_TICKER_TEXT = "noti_ticker_text";
    String NOTI_PENDING_INTENT = "noti_pending_intent";
    String NOTI_REMOTE_VIEWS = "noti_remote_views";

    int ACT_SEND_MSG = 0x999;
    long INTERVAL_TIME = 15 * 1000L;
}
