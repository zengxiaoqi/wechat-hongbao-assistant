package com.clean.hongbao;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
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
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * 设置页：原生控件，零第三方 UI 库。
 * UI 按 app-craft-pro-design（光场/二八配色/同心圆角/物理反馈）与
 * ui-ux-pro-max（触控≥44dp、对比度≥4.5:1、层级、按压反馈）美化：
 * 苹果毛玻璃：固定柔光光场（红/金/桃粉低饱和光晕，低分辨率预渲染后放大插值
 * 近似重模糊）垫底，卡片为半透明玻璃（顶边白色镜面高光棱 + 发丝边 + 暖色柔影），
 * 滚动时卡片滑过光晕透出颜色变化；头卡为红色玻璃（二八法则唯一彩色块）。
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
    private LinearLayout authCard;
    private Button btnAuthA11y;
    private Button btnAuthNotif;
    private ScrollView diagScroll;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dark = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            cBg = Color.rgb(23, 16, 11);        // 暖深棕光场底
            cCard = Color.argb(150, 56, 42, 30); // 深色玻璃
            cInk = Color.rgb(248, 238, 222);
            cMuted = Color.rgb(205, 184, 158);
            cHairline = Color.argb(70, 255, 230, 200);
            cInset = Color.argb(110, 30, 22, 16);
        } else {
            cBg = Color.rgb(255, 244, 230);     // 暖奶油光场底
            cCard = Color.argb(158, 255, 255, 255); // 毛玻璃白 ~62%
            cInk = Color.rgb(43, 33, 24);
            cMuted = Color.rgb(110, 92, 76);
            cHairline = Color.argb(90, 255, 255, 255);
            cInset = Color.argb(120, 255, 250, 240);
        }

        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        int uiFlags = View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (!dark) uiFlags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        window.getDecorView().setSystemUiVisibility(uiFlags);

        final SharedPreferences prefs = Prefs.get(this);

        // 光场固定垫底，滚动层透明：玻璃卡滑过光晕时透色随之变化
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(cBg);
        frame.addView(new LightFieldView(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.TRANSPARENT);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(44), dp(16), dp(28)); // 顶部让出状态栏
        scroll.addView(root);
        frame.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // ============ 头卡：红包红渐变（全屏唯一彩色块） ============
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(22), dp(20), dp(18));
        header.setBackground(new GlassDrawable(dp(24),
                Color.argb(222, 238, 84, 76), Color.argb(228, 178, 34, 34),
                Color.argb(200, 255, 255, 255)));
        header.setElevation(dp(8));
        warmShadow(header);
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

        // 授权入口小按钮：授权卡智能隐藏后，仍可从头卡继续操作授权（关掉再开/排查）
        LinearLayout authEntryRow = new LinearLayout(this);
        authEntryRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams authEntryLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        authEntryLp.topMargin = dp(10);
        Button entryA11y = headerGlassButton("无障碍设置", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        Button entryNotif = headerGlassButton("通知设置", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }
        });
        authEntryRow.addView(entryA11y, new LinearLayout.LayoutParams(
                0, dp(44), 1f));
        LinearLayout.LayoutParams entryLp2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        entryLp2.leftMargin = dp(8);
        authEntryRow.addView(entryNotif, entryLp2);
        header.addView(authEntryRow, authEntryLp);

        // 总开关大行（半透明白底，内圆角 24-20≈16 同心）
        LinearLayout masterRow = new LinearLayout(this);
        masterRow.setOrientation(LinearLayout.HORIZONTAL);
        masterRow.setGravity(Gravity.CENTER_VERTICAL);
        masterRow.setPadding(dp(16), dp(6), dp(10), dp(6));
        masterRow.setBackground(new GlassDrawable(dp(16),
                Color.argb(64, 255, 255, 255), Color.argb(34, 255, 255, 255),
                Color.argb(150, 255, 255, 255)));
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
        authCard = card();
        authCard.addView(sectionTitle("授权"));
        btnAuthA11y = primaryButton("去开启无障碍服务（必需）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        authCard.addView(btnAuthA11y);
        btnAuthNotif = secondaryButton("去开启通知使用权（可选，通知跳转）",
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    }
                });
        authCard.addView(btnAuthNotif);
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
        // 固定高度约 190dp 的内嵌滚动框：日志再长也不撑高页面，最新在底部
        diagScroll = new ScrollView(this);
        diagScroll.setBackground(new GlassDrawable(dp(16),
                cInset, Color.argb(dark ? 70 : 80, 255, 246, 232),
                dark ? Color.argb(60, 255, 230, 200) : Color.argb(170, 255, 255, 255)));
        diagScroll.setClipToPadding(true);
        diagScroll.addView(diagView, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        // 嵌套滚动：手指在诊断框内时不让外层页面抢触摸
        diagScroll.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent event) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                return false;
            }
        });
        LinearLayout.LayoutParams diagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(190));
        diagLp.topMargin = dp(6);
        diagCard.addView(diagScroll, diagLp);
        LinearLayout diagBtnRow = new LinearLayout(this);
        diagBtnRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnRefreshDiag = secondaryButton("刷新诊断", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refreshStatus();
            }
        });
        Button btnClearDiag = secondaryButton("清空诊断", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 只清诊断历史，不清计数与设置
                Prefs.get(MainActivity.this).edit()
                        .remove("diag_history")
                        .remove("diag_last_reason")
                        .remove("diag_last_scan_at")
                        .remove("diag_last_event_at")
                        .apply();
                refreshStatus();
            }
        });
        diagBtnRow.addView(btnRefreshDiag, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clearLp.leftMargin = dp(8);
        diagBtnRow.addView(btnClearDiag, clearLp);
        diagCard.addView(diagBtnRow);
        root.addView(diagCard);

        // ============ 风险提示卡 ============
        LinearLayout riskCard = new LinearLayout(this);
        riskCard.setOrientation(LinearLayout.VERTICAL);
        riskCard.setPadding(dp(18), dp(14), dp(18), dp(14));
        riskCard.setBackground(new GlassDrawable(dp(24),
                dark ? Color.argb(150, 84, 40, 34) : Color.argb(150, 255, 228, 220),
                dark ? Color.argb(130, 62, 30, 26) : Color.argb(125, 255, 240, 234),
                dark ? Color.argb(80, 255, 190, 170) : Color.argb(190, 255, 255, 255)));
        riskCard.setElevation(dp(4));
        warmShadow(riskCard);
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

        setContentView(frame);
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
        // 授权卡智能隐藏：都开整卡隐藏；只缺一项只显示缺的那项；无障碍未开整卡显示
        if (authCard != null) {
            if (a11y && notif) {
                authCard.setVisibility(View.GONE);
            } else {
                authCard.setVisibility(View.VISIBLE);
                if (btnAuthA11y != null) {
                    btnAuthA11y.setVisibility(a11y ? View.GONE : View.VISIBLE);
                }
                if (btnAuthNotif != null) {
                    btnAuthNotif.setVisibility(notif ? View.GONE : View.VISIBLE);
                }
            }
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
                sb.append("\n暂无诊断记录（清空后或还没扫描过，新的扫描会重新记录）");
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
            if (diagScroll != null) {
                diagScroll.post(new Runnable() {
                    @Override
                    public void run() {
                        diagScroll.fullScroll(View.FOCUS_DOWN);
                    }
                });
            }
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

    /** 毛玻璃分组卡：半透明渐变 + 顶边镜面高光棱 + 发丝边 + 暖色焦散柔影。 */
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        card.setBackground(new GlassDrawable(dp(24),
                dark ? Color.argb(168, 64, 48, 34) : Color.argb(172, 255, 255, 255),
                dark ? Color.argb(132, 44, 33, 24) : Color.argb(128, 255, 252, 246),
                dark ? Color.argb(90, 255, 230, 200) : Color.argb(215, 255, 255, 255)));
        card.setElevation(dp(5));
        warmShadow(card);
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
        v.setBackgroundColor(dark ? Color.argb(60, 255, 230, 200) : Color.argb(110, 214, 192, 168));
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
        if (on) {
            tv.setBackground(new GlassDrawable(dp(999),
                    Color.argb(235, 246, 220, 168), Color.argb(225, 240, 210, 154),
                    Color.argb(220, 255, 255, 255)));
            tv.setTextColor(Color.rgb(122, 72, 10));
        } else {
            tv.setBackground(new GlassDrawable(dp(999),
                    Color.argb(70, 255, 255, 255), Color.argb(40, 255, 255, 255),
                    Color.argb(160, 255, 255, 255)));
            tv.setTextColor(Color.WHITE);
        }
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

    /** 头卡上的小玻璃胶囊按钮（授权入口），热区 44dp。 */
    private Button headerGlassButton(String s, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextSize(14);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        b.setMinHeight(dp(44));
        b.setStateListAnimator(null);
        b.setPadding(dp(8), 0, dp(8), 0);
        Drawable shape = new GlassDrawable(dp(999),
                Color.argb(80, 255, 255, 255), Color.argb(44, 255, 255, 255),
                Color.argb(190, 255, 255, 255));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(999));
        b.setBackground(new RippleDrawable(
                ColorStateList.valueOf(Color.argb(80, 255, 255, 255)), shape, mask));
        b.setOnClickListener(listener);
        return b;
    }

    /** 玻璃按钮底 + ripple 按压反馈（物理手感），热区 ≥52dp。 */
    private Drawable buttonBg(int top, int bottom, int highlight) {
        Drawable shape = new GlassDrawable(dp(16), top, bottom, highlight);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(16));
        return new RippleDrawable(
                ColorStateList.valueOf(Color.argb(70, 255, 255, 255)), shape, mask);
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
        b.setBackground(buttonBg(Color.argb(232, 240, 92, 84),
                Color.argb(235, 214, 48, 44), Color.argb(200, 255, 255, 255)));
        b.setElevation(dp(3));
        return b;
    }

    private Button secondaryButton(String s, View.OnClickListener listener) {
        Button b = baseButton(s, listener);
        b.setTextColor(dark ? Color.rgb(255, 196, 178) : RED_DEEP);
        b.setBackground(buttonBg(
                dark ? Color.argb(140, 70, 52, 38) : Color.argb(150, 255, 255, 255),
                dark ? Color.argb(110, 50, 38, 28) : Color.argb(115, 255, 244, 234),
                dark ? Color.argb(80, 255, 230, 200) : Color.argb(200, 255, 255, 255)));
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
                new int[]{Color.argb(215, Color.red(onColor), Color.green(onColor),
                        Color.blue(onColor)),
                        dark ? Color.argb(140, 110, 90, 72) : Color.argb(150, 214, 196, 178)}));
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
        bar.setProgressTintList(ColorStateList.valueOf(Color.argb(220, 230, 67, 64)));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(
                dark ? Color.argb(130, 110, 90, 72) : Color.argb(140, 226, 206, 184)));
        bar.setThumbTintList(ColorStateList.valueOf(GOLD));
        bar.setPadding(dp(6), dp(8), dp(6), dp(8));
        return bar;
    }

    /** 暖色焦散柔影（API 28+ 可给阴影染色，低版本忽略）。 */
    private void warmShadow(View v) {
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            int tint = dark ? Color.argb(120, 120, 50, 30) : Color.argb(110, 230, 140, 100);
            v.setOutlineAmbientShadowColor(tint);
            v.setOutlineSpotShadowColor(tint);
        }
    }

    /**
     * 毛玻璃 Drawable：半透明纵向渐变（上亮下透）+ 描边渐变
     * （顶/左白色镜面高光棱，向下渐隐为发丝边），近似苹果液态玻璃厚度。
     */
    private static class GlassDrawable extends Drawable {
        private final float radius;
        private final int topColor, bottomColor, highlightColor;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        GlassDrawable(float radius, int topColor, int bottomColor, int highlightColor) {
            this.radius = radius;
            this.topColor = topColor;
            this.bottomColor = bottomColor;
            this.highlightColor = highlightColor;
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override
        public void draw(Canvas canvas) {
            RectF r = new RectF(getBounds());
            float rad = Math.min(radius, Math.min(r.width(), r.height()) / 2f);
            path.reset();
            path.addRoundRect(r, rad, rad, Path.Direction.CW);
            fill.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    topColor, bottomColor, Shader.TileMode.CLAMP));
            canvas.drawPath(path, fill);
            // 高光棱：描边颜色自顶向下由纯白高光渐隐
            float density = Math.max(1f, r.width() / 360f);
            stroke.setStrokeWidth(Math.max(1.2f, density * 1.2f));
            RectF inset = new RectF(r.left + stroke.getStrokeWidth() / 2f,
                    r.top + stroke.getStrokeWidth() / 2f,
                    r.right - stroke.getStrokeWidth() / 2f,
                    r.bottom - stroke.getStrokeWidth() / 2f);
            Path sp = new Path();
            sp.addRoundRect(inset, rad, rad, Path.Direction.CW);
            stroke.setShader(new LinearGradient(r.left, r.top, r.left, r.bottom,
                    new int[]{highlightColor,
                            Color.argb(Color.alpha(highlightColor) / 3,
                                    Color.red(highlightColor), Color.green(highlightColor),
                                    Color.blue(highlightColor)),
                            Color.argb(24, 255, 255, 255)},
                    new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawPath(sp, stroke);
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
        @Override public void setColorFilter(android.graphics.ColorFilter cf) {
            fill.setColorFilter(cf);
        }
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /**
     * 柔光光场背景：小尺寸位图上画 4 团低饱和径向光晕（红/金/桃粉/蜜桃），
     * 放大到全屏时双线性插值即近似重模糊——预渲染模糊，零每帧开销，
     * 全 API 版本可用（无需 RenderEffect）；玻璃卡半透明透出光晕颜色。
     */
    private class LightFieldView extends View {
        private Bitmap field;
        private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);

        LightFieldView() {
            super(MainActivity.this);
            field = renderField();
        }

        private Bitmap renderField() {
            int w = 90, h = 160; // 低分辨率预渲染，放大插值 = 模糊
            Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            c.drawColor(cBg);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            // 光晕：中心坐标(比例) / 半径(比例) / 颜色
            Object[][] blobs = dark
                    ? new Object[][]{
                        {0.12f, 0.06f, 0.75f, Color.argb(150, 150, 44, 36)},
                        {0.95f, 0.28f, 0.65f, Color.argb(120, 150, 96, 32)},
                        {0.05f, 0.62f, 0.70f, Color.argb(110, 128, 52, 66)},
                        {0.85f, 0.95f, 0.80f, Color.argb(130, 140, 60, 30)}}
                    : new Object[][]{
                        {0.10f, 0.04f, 0.78f, Color.argb(140, 248, 150, 128)},
                        {0.98f, 0.26f, 0.66f, Color.argb(135, 250, 205, 130)},
                        {0.02f, 0.60f, 0.72f, Color.argb(120, 250, 178, 168)},
                        {0.88f, 0.96f, 0.82f, Color.argb(130, 252, 196, 140)}};
            for (Object[] b : blobs) {
                float cx = (Float) b[0] * w, cy = (Float) b[1] * h;
                float rad = (Float) b[2] * w;
                int col = (Integer) b[3];
                p.setShader(new RadialGradient(cx, cy, rad,
                        new int[]{col, Color.argb(0, Color.red(col),
                                Color.green(col), Color.blue(col))},
                        new float[]{0f, 1f}, Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, rad, p);
            }
            return bmp;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (field != null) {
                canvas.drawBitmap(field, null,
                        new RectF(0, 0, getWidth(), getHeight()), paint);
            }
        }
    }
}
