package com.clean.hongbao;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 本地设置与本机诊断。只存开关/数值/计数/诊断原因枚举，
 * 不保存任何聊天文本（诊断只写固定原因字符串，不写窗口原文）。
 */
final class Prefs {
    private static final String NAME = "clean_hongbao";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static boolean enabled(Context c) {
        return get(c).getBoolean("enabled", true);
    }

    static boolean autoReturn(Context c) {
        return get(c).getBoolean("auto_return", true);
    }

    static boolean notifyJump(Context c) {
        return get(c).getBoolean("notify_jump", true);
    }

    /** 截图识别（v2.0，默认开）：无障碍截图在本机内存里做像素分析，不保存、不外传。 */
    static boolean screenshotMode(Context c) {
        return get(c).getBoolean("screenshot_mode", true);
    }

    /** 极速模式（v2.1，默认开）：关掉回 v2.0 稳妥时序。 */
    static boolean fastMode(Context c) {
        return get(c).getBoolean("fast_mode", true);
    }

    /**
     * 拆红包延迟（毫秒），0–5000，v2.1 起默认 200。
     * 一次性迁移：旧版从未改过、仍是旧默认 1000 的，自动改到 200
     * （覆盖安装保留旧设置，只改默认值对老用户不生效）；自己调过其他值的不动。
     */
    static int delayMs(Context c) {
        SharedPreferences p = get(c);
        if (!p.getBoolean("v21_delay_migrated", false)) {
            SharedPreferences.Editor e = p.edit().putBoolean("v21_delay_migrated", true);
            if (p.getInt("delay_ms", 1000) == 1000) e.putInt("delay_ms", 200);
            e.apply();
        }
        int v = p.getInt("delay_ms", 200);
        return Math.max(0, Math.min(5000, v));
    }

    /** 拆按钮兜底坐标：屏幕宽度百分比，默认 50。 */
    static int openXPercent(Context c) {
        int v = get(c).getInt("open_x", 50);
        return Math.max(5, Math.min(95, v));
    }

    /** 拆按钮兜底坐标：屏幕高度百分比，默认 62。 */
    static int openYPercent(Context c) {
        int v = get(c).getInt("open_y", 62);
        return Math.max(5, Math.min(95, v));
    }

    // ---- v2.2 金色“开”按钮校准坐标（千分比，0 = 未校准）----
    // 弹窗截图定位到金簇中心时自动学习，下次盲点优先用校准值；
    // 用户手动改 X/Y 滑杆时以手动为准并清校准（MainActivity 处理）。

    static int calibXPermille(Context c) {
        return get(c).getInt("calib_x_permille", 0);
    }

    static int calibYPermille(Context c) {
        return get(c).getInt("calib_y_permille", 0);
    }

    static boolean hasCalibration(Context c) {
        return calibXPermille(c) > 0 && calibYPermille(c) > 0;
    }

    static void saveCalibration(Context c, int xPermille, int yPermille) {
        get(c).edit()
                .putInt("calib_x_permille", Math.max(50, Math.min(950, xPermille)))
                .putInt("calib_y_permille", Math.max(50, Math.min(950, yPermille)))
                .apply();
    }

    static void clearCalibration(Context c) {
        get(c).edit()
                .remove("calib_x_permille")
                .remove("calib_y_permille")
                .apply();
    }

    /** 盲点“开”实际用的 X（千分比）：有校准用校准，否则手动设置。 */
    static int effectiveOpenXPermille(Context c) {
        return hasCalibration(c) ? calibXPermille(c) : openXPercent(c) * 10;
    }

    /** 盲点“开”实际用的 Y（千分比）：有校准用校准，否则手动设置。 */
    static int effectiveOpenYPermille(Context c) {
        return hasCalibration(c) ? calibYPermille(c) : openYPercent(c) * 10;
    }

    static void incClicked(Context c) {
        SharedPreferences p = get(c);
        p.edit().putInt("count_clicked", p.getInt("count_clicked", 0) + 1).apply();
    }

    static void incOpened(Context c) {
        SharedPreferences p = get(c);
        p.edit().putInt("count_opened", p.getInt("count_opened", 0) + 1).apply();
    }

    // ---- 本机诊断（v1.1 新增）：只记录时间与固定原因枚举，不含聊天内容 ----

    // 服务状态：0 未知 / 1 已连接 / 2 已断开
    static void setServiceConnected(Context c) {
        get(c).edit()
                .putInt("diag_service_state", 1)
                .putLong("diag_service_connected_at", System.currentTimeMillis())
                .apply();
    }

    static void setServiceDisconnected(Context c) {
        get(c).edit()
                .putInt("diag_service_state", 2)
                .putLong("diag_service_disconnected_at", System.currentTimeMillis())
                .apply();
    }

    private static long lastEventWriteAt = 0;

    /** 最近一次微信无障碍事件时间（节流写盘，最多每 5 秒写一次）。 */
    static void touchWechatEvent(Context c) {
        long now = System.currentTimeMillis();
        if (now - lastEventWriteAt < 5000) return;
        lastEventWriteAt = now;
        get(c).edit().putLong("diag_last_event_at", now).apply();
    }

    /**
     * 诊断环形历史（v1.2）：保留最近 8 条扫描记录，每条
     * “epoch毫秒|原因|节点总数|含红包节点数|root包/类简写”。
     * reason 必须是固定枚举字符串，严禁传窗口/聊天原文；
     * rootInfo 只含包名/类名简写。切回助手后的扫描只会多一条记录，
     * 不再覆盖微信内扫描的可见性。
     * 连续相同原因+相同含红包数（持续复扫）只更新最后一条的时间/节点数，
     * 避免历史被同一结果刷满；关键动作 force=true 始终新增一条。
     */
    static void addDiagHistory(Context c, String reason, int nodeCount,
                               int hongbaoCount, String rootInfo, boolean force) {
        addDiagHistory(c, reason, nodeCount, hongbaoCount, rootInfo, "", force);
    }

    /**
     * 带 detail 的诊断（v2.0 截图模式用）：detail 只写固定文案+数字
     * （如“橙簇1 最大58%x11% 红占比2% 已点击”），严禁写聊天原文。
     * 行格式在原 5 段后追加第 6 段 detail，旧记录仍可读。
     */
    static void addDiagHistory(Context c, String reason, int nodeCount,
                               int hongbaoCount, String rootInfo, String detail,
                               boolean force) {
        long now = System.currentTimeMillis();
        String safeRoot = rootInfo == null ? "-"
                : rootInfo.replace('|', '/').replace('\n', ' ');
        String safeDetail = detail == null ? ""
                : detail.replace('|', '/').replace('\n', ' ');
        String line = now + "|" + reason + "|" + nodeCount + "|" + hongbaoCount
                + "|" + safeRoot + "|" + safeDetail;
        SharedPreferences prefs = get(c);
        String existing = prefs.getString("diag_history", "");
        java.util.List<String> lines = new java.util.ArrayList<>();
        if (existing != null && !existing.isEmpty()) {
            for (String l : existing.split("\n")) {
                if (!l.isEmpty()) lines.add(l);
            }
        }
        boolean merged = false;
        if (!force && !lines.isEmpty()) {
            String[] last = lines.get(lines.size() - 1).split("\\|", -1);
            String lastDetail = last.length >= 6 ? last[5] : "";
            if (last.length >= 5 && last[1].equals(reason)
                    && last[3].equals(String.valueOf(hongbaoCount))
                    && last[4].equals(safeRoot)
                    && lastDetail.equals(safeDetail)) {
                lines.set(lines.size() - 1, line);
                merged = true;
            }
        }
        if (!merged) lines.add(line);
        while (lines.size() > 8) lines.remove(0);
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(l);
        }
        prefs.edit()
                .putString("diag_history", sb.toString())
                .putString("diag_last_reason", reason)
                .putLong("diag_last_scan_at", now)
                .apply();
    }
}
