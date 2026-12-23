package com.clean.hongbao;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 设置页：原生控件，零第三方 UI 库。 */
public class MainActivity extends Activity {

    private TextView statusView;
    private TextView countView;
    private TextView diagView;
    private TextView calibView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);

        root.addView(title("微信红包助手"));
        root.addView(body("纯净版：不联网、无推送/统计/广告，只在微信里模拟点击红包。"
                + "记录只存本机计数，不保存聊天内容。"));

        statusView = body("");
        root.addView(statusView);

        root.addView(button("去开启无障碍服务（必需）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        }));
        root.addView(button("去开启通知使用权（可选，通知跳转）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        }));

        final SharedPreferences prefs = Prefs.get(this);

        root.addView(switchRow("总开关", Prefs.enabled(this), new Switch.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                prefs.edit().putBoolean("enabled", checked).apply();
            }
        }));
        root.addView(switchRow("拆完自动返回聊天页", Prefs.autoReturn(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("auto_return", checked).apply();
                    }
                }));
        root.addView(switchRow("通知跳转（收到微信红包通知自动进聊天）", Prefs.notifyJump(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("notify_jump", checked).apply();
                    }
                }));
        boolean shotSupported = android.os.Build.VERSION.SDK_INT >= 30;
        root.addView(switchRow("截图识别（主路径，找橙色红包卡片）"
                        + (shotSupported ? "" : "（本机系统低于 Android 11，不可用）"),
                Prefs.screenshotMode(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("screenshot_mode", checked).apply();
                    }
                }));
        root.addView(body("截图识别说明：微信对普通无障碍服务会把节点树抹成空壳，"
                + "所以 v2.0 改用无障碍截图在本机内存里分析像素（找橙色卡片、"
                + "弹窗红色占比），截图不保存、不外传（本应用无网络权限）。"
                + "覆盖安装后需把无障碍服务关掉再打开，截图能力才生效。"));
        root.addView(switchRow("极速模式（默认开，关掉回稳妥时序）", Prefs.fastMode(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("fast_mode", checked).apply();
                    }
                }));
        root.addView(body("极速模式说明：发现和点击都提速，点卡片后约 0.35 秒先盲点一次“开”、"
                + "约 0.7 秒截图验证；弹窗还在就定位金色“开”按钮本身点其中心，"
                + "找不到金色按钮依次补点 Y58%/66%/54%，拆开即停。风险：弹窗还没打开时"
                + "会在聊天页多点一次屏幕中央（点空白无害，但可能点中其他消息）；"
                + "介意就关掉，关掉后恢复先截图确认弹窗再点“开”的稳妥时序"
                + "（稳妥模式同样优先定位金色按钮中心）。"));

        // 拆红包延迟 0–5 秒，步进 0.1 秒（v2.1 默认 0.2 秒）
        final TextView delayLabel = body("");
        root.addView(delayLabel);
        SeekBar delayBar = new SeekBar(this);
        delayBar.setMax(50);
        delayBar.setProgress(Prefs.delayMs(this) / 100);
        updateDelayLabel(delayLabel, Prefs.delayMs(this));
        delayBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int ms = progress * 100;
                prefs.edit().putInt("delay_ms", ms).apply();
                updateDelayLabel(delayLabel, ms);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(delayBar);

        // 拆按钮坐标兜底（百分比）
        final TextView xLabel = body("");
        root.addView(xLabel);
        SeekBar xBar = percentBar(Prefs.openXPercent(this));
        updatePercentLabel(xLabel, "拆按钮横坐标 X", Prefs.openXPercent(this));
        xBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int v = progress + 5;
                prefs.edit().putInt("open_x", v).apply();
                if (fromUser) Prefs.clearCalibration(MainActivity.this);
                updatePercentLabel(xLabel, "拆按钮横坐标 X", v);
                refreshCalibration();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(xBar);

        final TextView yLabel = body("");
        root.addView(yLabel);
        SeekBar yBar = percentBar(Prefs.openYPercent(this));
        updatePercentLabel(yLabel, "拆按钮纵坐标 Y", Prefs.openYPercent(this));
        yBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                int v = progress + 5;
                prefs.edit().putInt("open_y", v).apply();
                if (fromUser) Prefs.clearCalibration(MainActivity.this);
                updatePercentLabel(yLabel, "拆按钮纵坐标 Y", v);
                refreshCalibration();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(yBar);
        root.addView(body("坐标说明：盲点“开”时用的坐标，默认 X=50%、Y=62%。"
                + "弹窗截图定位到金色“开”按钮后会自动学到校准坐标并优先使用，"
                + "一般不用手动调；手动拖动上面 X/Y 滑杆会以手动为准并清除校准。"));
        calibView = body("");
        root.addView(calibView);
        root.addView(button("重置校准坐标", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.clearCalibration(MainActivity.this);
                refreshCalibration();
            }
        }));

        countView = body("");
        root.addView(countView);
        root.addView(button("清零计数", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putInt("count_clicked", 0).putInt("count_opened", 0).apply();
                refreshStatus();
            }
        }));

        root.addView(title("本机诊断"));
        root.addView(body("只记录服务状态、最近事件时间和最近 8 条扫描记录"
                + "（节点模式记节点数，截图模式记橙簇/红占比/金簇中心/点开坐标来源和各阶段耗时毫秒），"
                + "不保存聊天内容和截图。"
                + "抢不到或觉得慢时把下面历史 8 行截图反馈，即可判断卡在哪一步。"));
        diagView = body("");
        root.addView(diagView);
        root.addView(button("刷新诊断", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshStatus();
            }
        }));

        TextView risk = body("风险提示：自动抢红包可能违反微信使用规则，"
                + "存在被限制功能甚至封号的风险，请自行权衡。无障碍服务能读取微信窗口内容并截图"
                + "（本应用只在本机内存识别红包、不联网、不保存聊天文本和截图）。"
                + "锁屏/息屏时不能抢；建议先用小额红包测试。");
        risk.setTextColor(Color.rgb(183, 28, 28));
        root.addView(risk);

        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
    }

    private void refreshCalibration() {
        if (calibView == null) return;
        if (Prefs.hasCalibration(this)) {
            int x = Prefs.calibXPermille(this);
            int y = Prefs.calibYPermille(this);
            calibView.setText("已校准“开”按钮坐标：X" + (x / 10) + "." + (x % 10)
                    + "% Y" + (y / 10) + "." + (y % 10)
                    + "%（盲点优先用此坐标，手动改滑杆或点重置可清除）");
        } else {
            calibView.setText("已校准“开”按钮坐标：暂无（下次弹窗截图定位到金色按钮后自动学习，"
                    + "此前盲点用上面手动坐标）");
        }
    }

    private void refreshStatus() {
        refreshCalibration();
        if (statusView == null) return;
        boolean a11y = isAccessibilityEnabled();
        boolean notif = isNotificationListenerEnabled();
        statusView.setText("授权状态：无障碍服务 " + (a11y ? "已开启 ✓" : "未开启 ✗（必需）")
                + "\n通知使用权 " + (notif ? "已开启 ✓" : "未开启（可选）"));
        SharedPreferences prefs = Prefs.get(this);
        if (countView != null) {
            countView.setText("本机计数：已点红包卡片 " + prefs.getInt("count_clicked", 0)
                    + " 次，已拆开 " + prefs.getInt("count_opened", 0) + " 次");
        }
        if (diagView != null) {
            int svc = prefs.getInt("diag_service_state", 0);
            String svcText = svc == 1 ? "已连接 ✓" : (svc == 2 ? "已断开 ✗" : "未知（还没连上过）");
            StringBuilder sb = new StringBuilder();
            sb.append("无障碍服务：").append(svcText);
            sb.append("\n服务连接时间：")
                    .append(fmtTime(prefs.getLong("diag_service_connected_at", 0)));
            sb.append("\n最近微信事件：")
                    .append(fmtTime(prefs.getLong("diag_last_event_at", 0)));
            sb.append("\n最近扫描记录（旧→新）：");
            String history = prefs.getString("diag_history", "");
            if (history == null || history.isEmpty()) {
                sb.append("\n暂无记录");
            } else {
                for (String line : history.split("\n")) {
                    String[] f = line.split("\\|", -1);
                    if (f.length < 5) continue;
                    long at = 0;
                    try {
                        at = Long.parseLong(f[0]);
                    } catch (NumberFormatException ignored) {
                    }
                    sb.append("\n").append(fmtClock(at)).append(" ").append(f[1]);
                    String detail = f.length >= 6 ? f[5] : "";
                    if (!detail.isEmpty()) {
                        // 截图模式记录：第 6 段是橙簇/红占比等固定文案+数字
                        sb.append(" ").append(detail);
                    } else {
                        sb.append(" 节点").append(f[2])
                                .append(" 红包节点").append(f[3])
                                .append(" ").append(f[4]);
                    }
                }
            }
            diagView.setText(sb.toString());
        }
    }

    private String fmtClock(long millis) {
        if (millis <= 0) return "--:--:--";
        return new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA)
                .format(new java.util.Date(millis));
    }

    private String fmtTime(long millis) {
        if (millis <= 0) return "从未";
        return new java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.CHINA)
                .format(new java.util.Date(millis));
    }

    private boolean isAccessibilityEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName me = new ComponentName(this, HongbaoAccessibilityService.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while (splitter.hasNext()) {
            ComponentName cn = ComponentName.unflattenFromString(splitter.next());
            if (me.equals(cn)) return true;
        }
        return false;
    }

    private boolean isNotificationListenerEnabled() {
        String enabled = Settings.Secure.getString(
                getContentResolver(), "enabled_notification_listeners");
        if (TextUtils.isEmpty(enabled)) return false;
        ComponentName me = new ComponentName(this, HongbaoNotificationListener.class);
        TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
        splitter.setString(enabled);
        while (splitter.hasNext()) {
            ComponentName cn = ComponentName.unflattenFromString(splitter.next());
            if (me.equals(cn)) return true;
        }
        return false;
    }

    private void updateDelayLabel(TextView label, int ms) {
        label.setText("拆红包延迟：" + (ms / 1000.0) + " 秒（默认 0.2 秒；极速模式下点“开”前总等待不超过约 0.5 秒）");
    }

    private void updatePercentLabel(TextView label, String name, int percent) {
        label.setText(name + "：" + percent + "%");
    }

    private SeekBar percentBar(int value) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(90); // 5%–95%
        bar.setProgress(Math.max(0, Math.min(90, value - 5)));
        return bar;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView title(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(24);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView body(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15);
        tv.setPadding(0, dp(8), 0, dp(8));
        return tv;
    }

    private Button button(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private Switch switchRow(String text, boolean checked,
                             Switch.OnCheckedChangeListener listener) {
        Switch s = new Switch(this);
        s.setText(text);
        s.setTextSize(16);
        s.setChecked(checked);
        s.setOnCheckedChangeListener(listener);
        s.setPadding(0, dp(10), 0, dp(10));
        return s;
    }
}
