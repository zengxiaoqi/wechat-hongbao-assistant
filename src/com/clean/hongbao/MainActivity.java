package com.clean.hongbao;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置页：原生控件，零第三方 UI 库。
 * UI 按 app-craft-pro-design（光场/二八配色/同心圆角/物理反馈）与
 * ui-ux-pro-max（触控≥44dp、对比度≥4.5:1、层级、按压反馈）美化：
 * 暖奶油底 + 红包红渐变头卡（全屏唯一彩色块，二八法则），其余白卡分组；
 * 外卡圆角 24dp、内嵌元素 24-16=8~16dp 同心圆角；按钮 ripple 按压反馈；
 * 计数等宽大数字。深色模式跟随系统 uiMode 换暖深色配色。
 * 只改呈现层：逻辑、SharedPreferences 键名与默认值不变。
 */
public class MainActivity extends Activity {

    // ---- 配色（浅色 / 深色两套，onCreate 时按 uiMode 选定） ----
    private boolean dark;
    private int cBg, cCard, cInk, cMuted, cHairline, cInset;
    private static final int RED = Color.rgb(230, 67, 64);        // #E64340 红包红
    private static final int RED_DEEP = Color.rgb(178, 34, 34);   // #B22222
    private static final int GOLD = Color.rgb(232, 179, 75);      // #E8B34B
    private static final int CREAM_GOLD = Color.rgb(240, 210, 154); // #F0D29A 開按钮奶油金
    private static final int GREEN = Color.rgb(46, 160, 90);

    private TextView pillA11y;
    private TextView pillNotif;
    private TextView countClickedView;
    private TextView countOpenedView;
    private TextView diagView;
    private TextView calibView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            cBg = Color.rgb(29, 23, 18);        // 暖深棕底，不刺眼
            cCard = Color.rgb(42, 33, 26);
            cInk = Color.rgb(245, 234, 217);
            cMuted = Color.rgb(196, 174, 150);
            cHairline = Color.rgb(64, 51, 40);
            cInset = Color.rgb(35, 27, 21);
        } else {
            cBg = Color.rgb(255, 246, 236);     // 暖奶油底 #FFF6EC
            cCard = Color.WHITE;
            cInk = Color.rgb(43, 33, 24);
            cMuted = Color.rgb(122, 106, 92);
            cHairline = Color.rgb(240, 226, 208);
            cInset = Color.rgb(253, 243, 229);
        }

        Window window = getWindow();
        window.setStatusBarColor(cBg);
        if (!dark) {
            window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        final SharedPreferences prefs = Prefs.get(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(cBg);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroll.addView(root);

        // ============ 头卡：红包红渐变（全屏唯一彩色块） ============
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(22), dp(20), dp(18));
        GradientDrawable headerBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{RED, RED_DEEP});
        headerBg.setCornerRadius(dp(24));
        headerBg.setStroke(dp(1), Color.argb(90, 255, 255, 255)); // 顶边镜面高光近似
        header.setBackground(headerBg);
        header.setElevation(dp(6));
        header.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(24));
            }
        });
        header.setClipToOutline(true);

        TextView appTitle = text("微信红包助手", 27, Color.WHITE, true);
        header.addView(appTitle);
        TextView appSub = text("纯净版 · 不联网 · 无推送/统计/广告\n只在微信里模拟点击红包，记录只存本机计数",
                13, Color.rgb(255, 226, 205), false);
        appSub.setPadding(0, dp(6), 0, dp(14));
        appSub.setLineSpacing(0, 1.25f);
        header.addView(appSub);

        // 状态胶囊行
        LinearLayout pillRow = new LinearLayout(this);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        pillA11y = pill("无障碍 …");
        pillNotif = pill("通知 …");
        pillRow.addView(pillA11y);
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = dp(8);
        pillRow.addView(pillNotif, pillLp);
        header.addView(pillRow);

        // 总开关大行（半透明白底，内圆角 24-20≈16 同心）
        LinearLayout masterRow = new LinearLayout(this);
        masterRow.setOrientation(LinearLayout.HORIZONTAL);
        masterRow.setGravity(Gravity.CENTER_VERTICAL);
        masterRow.setPadding(dp(16), dp(6), dp(10), dp(6));
        GradientDrawable masterBg = new GradientDrawable();
        masterBg.setColor(Color.argb(38, 255, 255, 255));
        masterBg.setCornerRadius(dp(16));
        masterBg.setStroke(dp(1), Color.argb(70, 255, 255, 255));
        masterRow.setBackground(masterBg);
        LinearLayout.LayoutParams masterLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        masterLp.topMargin = dp(16);
        TextView masterLabel = text("总开关", 18, Color.WHITE, true);
        masterRow.addView(masterLabel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        Switch masterSwitch = styledSwitch(Prefs.enabled(this), GOLD,
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("enabled", checked).apply();
                    }
                });
        masterSwitch.setScaleX(1.25f);
        masterSwitch.setScaleY(1.25f);
        masterRow.addView(masterSwitch);
        header.addView(masterRow, masterLp);
        root.addView(header);

        // ============ 授权卡 ============
        LinearLayout authCard = card();
        authCard.addView(sectionTitle("授权"));
        authCard.addView(primaryButton("去开启无障碍服务（必需）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        }));
        authCard.addView(secondaryButton("去开启通知使用权（可选，通知跳转）",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    }
                }));
        root.addView(authCard);

        // ============ 功能开关卡 ============
        LinearLayout switchCard = card();
        switchCard.addView(sectionTitle("功能开关"));
        switchCard.addView(switchRow("拆完自动返回聊天页", Prefs.autoReturn(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("auto_return", checked).apply();
                    }
                }));
        switchCard.addView(divider());
        switchCard.addView(switchRow("通知跳转（收到微信红包通知自动进聊天）",
                Prefs.notifyJump(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("notify_jump", checked).apply();
                    }
                }));
        switchCard.addView(divider());
        boolean shotSupported = android.os.Build.VERSION.SDK_INT >= 30;
        switchCard.addView(switchRow("截图识别（主路径，找橙色红包卡片）"
                        + (shotSupported ? "" : "（本机系统低于 Android 11，不可用）"),
                Prefs.screenshotMode(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("screenshot_mode", checked).apply();
                    }
                }));
        switchCard.addView(note("截图识别说明：微信对普通无障碍服务会把节点树抹成空壳，"
                + "所以 v2.0 改用无障碍截图在本机内存里分析像素（找橙色卡片、"
                + "弹窗红色占比），截图不保存、不外传（本应用无网络权限）。"
                + "覆盖安装后需把无障碍服务关掉再打开，截图能力才生效。"));
        switchCard.addView(divider());
        switchCard.addView(switchRow("极速模式（默认开，关掉回稳妥时序）", Prefs.fastMode(this),
                new Switch.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(android.widget.CompoundButton b, boolean checked) {
                        prefs.edit().putBoolean("fast_mode", checked).apply();
                    }
                }));
        switchCard.addView(note("极速模式说明：发现和点击都提速，点卡片后约 0.35 秒先盲点一次“开”、"
                + "约 0.7 秒截图验证；弹窗还在就定位金色“开”按钮本身点其中心，"
                + "找不到金色按钮依次补点 Y58%/66%/54%，拆开即停。风险：弹窗还没打开时"
                + "会在聊天页多点一次屏幕中央（点空白无害，但可能点中其他消息）；"
                + "介意就关掉，关掉后恢复先截图确认弹窗再点“开”的稳妥时序"
                + "（稳妥模式同样优先定位金色按钮中心）。"));
        root.addView(switchCard);

        // ============ 速度与坐标卡 ============
        LinearLayout speedCard = card();
        speedCard.addView(sectionTitle("速度与坐标"));

        final TextView delayLabel = sliderLabel("");
        speedCard.addView(delayLabel);
        SeekBar delayBar = styledSeekBar();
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
        speedCard.addView(delayBar);

        final TextView xLabel = sliderLabel("");
        speedCard.addView(xLabel);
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
        speedCard.addView(xBar);

        final TextView yLabel = sliderLabel("");
        speedCard.addView(yLabel);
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
        speedCard.addView(yBar);
        speedCard.addView(note("坐标说明：盲点“开”时用的坐标，默认 X=50%、Y=62%。"
                + "弹窗截图定位到金色“开”按钮后会自动学到校准坐标并优先使用，"
                + "一般不用手动调；手动拖动上面 X/Y 滑杆会以手动为准并清除校准。"));
        calibView = note("");
        speedCard.addView(calibView);
        speedCard.addView(secondaryButton("重置校准坐标", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Prefs.clearCalibration(MainActivity.this);
                refreshCalibration();
            }
        }));
        root.addView(speedCard);

        // ============ 本机计数卡（等宽大数字） ============
        LinearLayout countCard = card();
        countCard.addView(sectionTitle("本机计数"));
        LinearLayout countRow = new LinearLayout(this);
        countRow.setOrientation(LinearLayout.HORIZONTAL);
        countClickedView = bigNumber("0");
        countOpenedView = bigNumber("0");
        countRow.addView(numberBlock(countClickedView, "已点红包卡片"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        countRow.addView(numberBlock(countOpenedView, "已拆开"),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        countCard.addView(countRow);
        countCard.addView(secondaryButton("清零计数", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                prefs.edit().putInt("count_clicked", 0).putInt("count_opened", 0).apply();
                refreshStatus();
            }
        }));
        root.addView(countCard);

        // ============ 诊断卡 ============
        LinearLayout diagCard = card();
        diagCard.addView(sectionTitle("本机诊断"));
        diagCard.addView(note("只记录服务状态、最近事件时间和最近 8 条扫描记录"
                + "（节点模式记节点数，截图模式记橙簇/红占比/金簇中心/点开坐标来源和各阶段耗时毫秒），"
                + "不保存聊天内容和截图。"
                + "抢不到或觉得慢时把下面历史 8 行截图反馈，即可判断卡在哪一步。"));
        diagView = new TextView(this);
        diagView.setTextSize(12.5f);
        diagView.setTextColor(cInk);
        diagView.setTypeface(Typeface.MONOSPACE);
        diagView.setLineSpacing(0, 1.35f);
        diagView.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable diagBg = new GradientDrawable();
        diagBg.setColor(cInset);
        diagBg.setCornerRadius(dp(16)); // 外卡 24 - 内边距 16 → 同心 8~16
        diagBg.setStroke(dp(1), cHairline);
        diagView.setBackground(diagBg);
        LinearLayout.LayoutParams diagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        diagLp.topMargin = dp(6);
        diagCard.addView(diagView, diagLp);
        diagCard.addView(secondaryButton("刷新诊断", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshStatus();
            }
        }));
        root.addView(diagCard);

        // ============ 风险提示卡 ============
        LinearLayout riskCard = new LinearLayout(this);
        riskCard.setOrientation(LinearLayout.VERTICAL);
        riskCard.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable riskBg = new GradientDrawable();
        riskBg.setColor(dark ? Color.rgb(58, 32, 28) : Color.rgb(253, 236, 232));
        riskBg.setCornerRadius(dp(24));
        riskBg.setStroke(dp(1), dark ? Color.rgb(96, 52, 44) : Color.rgb(246, 205, 196));
        riskCard.setBackground(riskBg);
        LinearLayout.LayoutParams riskLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        riskLp.topMargin = dp(14);
        TextView risk = text("风险提示：自动抢红包可能违反微信使用规则，"
                + "存在被限制功能甚至封号的风险，请自行权衡。无障碍服务能读取微信窗口内容并截图"
                + "（本应用只在本机内存识别红包、不联网、不保存聊天文本和截图）。"
                + "锁屏/息屏时不能抢；建议先用小额红包测试。",
                13.5f, dark ? Color.rgb(255, 196, 178) : Color.rgb(150, 40, 32), false);
        risk.setLineSpacing(0, 1.35f);
        riskCard.addView(risk);
        root.addView(riskCard, riskLp);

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
        boolean a11y = isAccessibilityEnabled();
        boolean notif = isNotificationListenerEnabled();
        if (pillA11y != null) {
            setPill(pillA11y, "无障碍 " + (a11y ? "已开启 ✓" : "未开启 ✗（必需）"), a11y);
        }
        if (pillNotif != null) {
            setPill(pillNotif, "通知 " + (notif ? "已开启 ✓" : "未开启（可选）"), notif);
        }
        SharedPreferences prefs = Prefs.get(this);
        if (countClickedView != null) {
            countClickedView.setText(String.valueOf(prefs.getInt("count_clicked", 0)));
        }
        if (countOpenedView != null) {
            countOpenedView.setText(String.valueOf(prefs.getInt("count_opened", 0)));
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
        SeekBar bar = styledSeekBar();
        bar.setMax(90); // 5%–95%
        bar.setProgress(Math.max(0, Math.min(90, value - 5)));
        return bar;
    }

    // ================= UI 构建小件 =================

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sizeSp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    /** 白色圆角分组卡：24dp 圆角 + 发丝描边 + 柔影（暖色底上近似彩色焦散）。 */
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(cCard);
        bg.setCornerRadius(dp(24));
        bg.setStroke(dp(1), cHairline);
        card.setBackground(bg);
        card.setElevation(dp(2));
        card.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(24));
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        card.setLayoutParams(lp);
        return card;
    }

    private TextView sectionTitle(String s) {
        TextView tv = text(s, 17, cInk, true);
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView note(String s) {
        TextView tv = text(s, 13, cMuted, false);
        tv.setLineSpacing(0, 1.35f);
        tv.setPadding(0, dp(4), 0, dp(8));
        return tv;
    }

    private TextView sliderLabel(String s) {
        TextView tv = text(s, 15, cInk, false);
        tv.setPadding(0, dp(10), 0, 0);
        tv.setFontFeatureSettings("tnum");
        return tv;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(cHairline);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2));
        lp.topMargin = dp(2);
        lp.bottomMargin = dp(2);
        v.setLayoutParams(lp);
        return v;
    }

    /** 头卡上的状态胶囊：开启=奶油金底深字，关闭=半透明白底白字。 */
    private TextView pill(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(13);
        tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        return tv;
    }

    private void setPill(TextView tv, String s, boolean on) {
        tv.setText(s);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        if (on) {
            bg.setColor(CREAM_GOLD);
            tv.setTextColor(Color.rgb(122, 72, 10));
        } else {
            bg.setColor(Color.argb(46, 255, 255, 255));
            bg.setStroke(dp(1), Color.argb(90, 255, 255, 255));
            tv.setTextColor(Color.WHITE);
        }
        tv.setBackground(bg);
    }

    private TextView bigNumber(String s) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(36);
        tv.setTextColor(RED_DEEP);
        if (dark) tv.setTextColor(Color.rgb(255, 138, 122));
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD); // 等宽数字不乱晃
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private LinearLayout numberBlock(TextView number, String label) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setGravity(Gravity.CENTER_HORIZONTAL);
        block.setPadding(0, dp(4), 0, dp(8));
        block.addView(number);
        TextView lab = text(label, 13, cMuted, false);
        lab.setGravity(Gravity.CENTER);
        block.addView(lab);
        return block;
    }

    /** 圆角按钮底 + ripple 按压反馈（物理手感），热区 ≥52dp。 */
    private Drawable buttonBg(int fill, int stroke) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(16)); // 外卡 24 - 内边距 ≈ 同心
        if (stroke != 0) shape.setStroke(dp(1), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(16));
        return new RippleDrawable(
                ColorStateList.valueOf(Color.argb(60, 230, 67, 64)), shape, mask);
    }

    private Button baseButton(String s, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(15.5f);
        b.setAllCaps(false);
        b.setMinHeight(dp(52));
        b.setStateListAnimator(null);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private Button primaryButton(String s, View.OnClickListener listener) {
        Button b = baseButton(s, listener);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setBackground(buttonBg(RED, 0));
        b.setElevation(dp(3));
        return b;
    }

    private Button secondaryButton(String s, View.OnClickListener listener) {
        Button b = baseButton(s, listener);
        b.setTextColor(dark ? Color.rgb(255, 196, 178) : RED_DEEP);
        b.setBackground(buttonBg(dark ? cInset : Color.rgb(255, 243, 236),
                dark ? cHairline : Color.rgb(246, 205, 196)));
        return b;
    }

    /** 自定义开关轨道色：开=红包红，关=暖灰；拇指奶油白。 */
    private Switch styledSwitch(boolean checked, Switch.OnCheckedChangeListener listener) {
        return styledSwitch(checked, RED, listener);
    }

    private Switch styledSwitch(boolean checked, int onColor,
                                Switch.OnCheckedChangeListener listener) {
        Switch s = new Switch(this);
        s.setChecked(checked);
        s.setOnCheckedChangeListener(listener);
        int[][] states = new int[][]{
                new int[]{android.R.attr.state_checked},
                new int[]{-android.R.attr.state_checked}};
        s.setTrackTintList(new ColorStateList(states,
                new int[]{onColor, dark ? Color.rgb(92, 76, 62) : Color.rgb(229, 217, 204)}));
        s.setThumbTintList(new ColorStateList(states,
                new int[]{Color.WHITE, Color.WHITE}));
        return s;
    }

    private LinearLayout switchRow(String label, boolean checked,
                                   Switch.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52)); // 触控热区 ≥44dp
        row.setPadding(0, dp(4), 0, dp(4));
        TextView tv = text(label, 15.5f, cInk, false);
        tv.setLineSpacing(0, 1.25f);
        row.addView(tv, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(styledSwitch(checked, listener));
        // 点整行也能切换（热区放大）
        final Switch sw = (Switch) row.getChildAt(1);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });
        return row;
    }

    private SeekBar styledSeekBar() {
        SeekBar bar = new SeekBar(this);
        bar.setMinimumHeight(dp(44));
        bar.setProgressTintList(ColorStateList.valueOf(RED));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(
                dark ? Color.rgb(92, 76, 62) : Color.rgb(240, 226, 208)));
        bar.setThumbTintList(ColorStateList.valueOf(GOLD));
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
        return bar;
    }
}
