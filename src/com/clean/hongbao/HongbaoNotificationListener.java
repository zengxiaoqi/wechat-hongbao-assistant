package com.clean.hongbao;

import android.app.Notification;
import android.app.PendingIntent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * 可选的通知跳转：只处理微信且文本含“微信红包”的通知，
 * 点击其 contentIntent 跳进对应聊天，之后仍由无障碍服务点卡片。
 * 不保存、不上传任何通知内容。可以不开。
 */
public class HongbaoNotificationListener extends NotificationListenerService {

    private static final String WECHAT_PACKAGE = "com.tencent.mm";
    private static final long THROTTLE_MS = 5000;
    private long lastJump = 0;

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !WECHAT_PACKAGE.equals(sbn.getPackageName())) return;
        if (!Prefs.enabled(this) || !Prefs.notifyJump(this)) return;

        long now = System.currentTimeMillis();
        if (now - lastJump < THROTTLE_MS) return;

        Notification notification = sbn.getNotification();
        if (notification == null || notification.contentIntent == null) return;

        Bundle extras = notification.extras;
        StringBuilder sb = new StringBuilder();
        appendExtra(sb, extras, Notification.EXTRA_TITLE);
        appendExtra(sb, extras, Notification.EXTRA_TEXT);
        appendExtra(sb, extras, Notification.EXTRA_SUB_TEXT);
        appendExtra(sb, extras, Notification.EXTRA_BIG_TEXT);
        if (!sb.toString().contains("微信红包")) return;

        try {
            notification.contentIntent.send();
            lastJump = now;
        } catch (PendingIntent.CanceledException ignored) {
            // 通知已失效，忽略
        }
    }

    private void appendExtra(StringBuilder sb, Bundle extras, String key) {
        if (extras == null) return;
        CharSequence v = extras.getCharSequence(key);
        if (v != null) sb.append(v).append(' ');
    }
}
