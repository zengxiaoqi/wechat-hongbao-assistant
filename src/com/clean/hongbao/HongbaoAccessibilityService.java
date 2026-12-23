package com.clean.hongbao;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.ColorSpace;
import android.graphics.Path;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 干净版抢红包核心：仅监听微信窗口（清单 xml 已限定 packageNames=com.tencent.mm）。
 *
 * 识别策略不依赖微信控件 viewId（版本一变就失效），只用节点文本/contentDescription。
 *
 * v1.1 修复：v1.0 用“恭喜发财”等祝福语判断拆红包弹窗，而红包卡片默认祝福语
 * 就是“恭喜发财，大吉大利”，聊天页一扫就误判为弹窗、坐标乱点后卡在 OPENED，
 * 永远走不到点卡片。v1.1 判定原则：
 * 1) 聊天页优先点卡片：含“微信红包/领取红包”的节点，向上找可点击祖先点击，
 *    找不到祖先就手势点节点中心；跳过已领取/已被领完/手慢了/已过期，去重冷却。
 * 2) 只有以下情况才进拆红包流程：已点卡片（state=CLICKED_CARD）、找到明确拆按钮
 *    节点（拆红包/打开红包/拆开红包，或单字“开”且带弹窗特征）、窗口类名含
 *    LuckyMoney。祝福语一律不作弹窗依据。
 * 3) 坐标兜底前复查：若窗口里仍是红包卡片且无弹窗特征，说明点卡片没进弹窗，
 *    不坐标乱点，复位状态并允许重试一次。
 * 4) 收到微信事件后约 0/500/1200ms 各扫一次，防卡片晚渲染。
 *
 * v1.2：诊断改环形历史（最近 8 条：时间+原因+节点数+含红包节点数+root 包/类），
 * 切回助手后的扫描不再覆盖微信内记录；窗口三路获取（事件 source / 活跃窗口 /
 * getWindows 遍历，配合 flagRetrieveInteractiveWindows）；节点上限 900→3000；
 * 停留微信时每约 1.5 秒持续复扫（离开微信即停）；卡片匹配加 viewId 辅助候选；
 * 已领取判定只看卡片自身子树内可见节点，系统领取消息不误伤。
 *
 * v1.3：修复 v1.2 引入的节点空壳 bug——事件 source 向上找的 root 被存起来
 * 供延迟扫描复用，延迟时该 AccessibilityNodeInfo 已被回收、子节点数为 0，
 * 每次只扫到 1 个节点。v1.3 删除存储复用：event.getSource() 只在事件回调内
 * 同步参与一次立即扫描；延迟/心跳扫描改走多路候选选最优（活跃窗口 +
 * getWindows 里所有微信 root 全部 collect，选节点数最多的），诊断每行带
 * root 来源标记（active/windows/event）。xml flags 增加
 * flagIncludeNotImportantViews，防微信控件被标为不重要而被无障碍树剪掉
 * （覆盖安装后需把无障碍服务关掉再打开新 flags 才生效）。
 *
 * v2.0：实测微信 8.0.69 对非白名单无障碍服务把节点树抹成空壳
 * （active/windows 两路 root 都是节点 1、类名空），节点识别在该机走不通，
 * 改走像素识别：canTakeScreenshot 截图后在本机内存降采样分析——
 * 橙色簇找红包卡片（已领取的浅色卡片被阈值排除）、弹窗中央红色占比
 * 确认后再点“开”。截图不保存、不外传，Bitmap 用完回收。节点模式保留
 * 并行尝试，两路共用状态机与去重冷却。覆盖安装后需关开无障碍才生效。
 *
 * v2.1 极速版（极速模式默认开，关掉回 v2.0 稳妥时序）：事件后 80ms 截图、
 * 心跳 700ms、截图最小间隔 350ms 自适应退避、降采样宽 270、点击手势 50ms；
 * 点卡片后不等截图确认弹窗，等约 320ms 直接按坐标点“开”，再截图验证结果
 * （红占比消失且无橙卡=已拆开、仍大面积红=补点一次、橙卡还在=没进弹窗复位重试）。
 * 诊断记录各阶段耗时毫秒。延迟默认改 0.2 秒（旧默认 1.0 一次性迁移）。
 *
 * v2.2：用户真机反馈 v2.1 能打开红包但点不到“开”——Y62% 盲点没中
 * （按钮实际位置不符或 320ms 动画未完）。改定位按钮本身：弹窗验证截图
 * 在中央区检测金黄色圆钮簇（#F6C453 一带，与弹窗红/卡片橙区分），
 * 取簇中心点“开”并存为本机校准坐标，下次盲点优先用校准值；
 * 极速序列：点卡片后约 350ms 盲点一次保速度，约 700ms 截图验证，
 * 红仍高先点金簇中心、找不到金簇依次补点 Y58%/66%/54%，红消失即停。
 * 稳妥模式同样优先金簇中心。手动改 X/Y 清校准。
 *
 * v2.3：用户弹窗截图离线实测“開”按钮是浅奶油金 RGB≈(235,205,153)，
 * 不是 v2.2 假设的饱和金 #F6C453，旧阈值 B<140 把按钮排除了（诊断全是
 * “金簇无”）。金阈值改按实测奶油金，簇形过滤排除奶油色文字行；
 * 按钮中心约 X50%/Y62% 盲点坐标本身没错，盲点延迟 350→500ms 等弹窗
 * 动画，点“开”手势 50→90ms；验证红仍高先金簇、再校准/中心重复点
 * 一次（间隔约 400ms）、再 Y58/66/54 补点。无金簇时诊断记奶油像素数。
 *
 * 不联网（无 INTERNET 权限），不保存任何聊天文本；本机诊断只记固定原因枚举与计数。
 */
public class HongbaoAccessibilityService extends AccessibilityService {

    private static final String WECHAT_PACKAGE = "com.tencent.mm";

    private static final int STATE_IDLE = 0;
    private static final int STATE_CLICKED_CARD = 1;
    private static final int STATE_OPENED = 2;

    private static final long CARD_DEDUP_MS = 6000;
    private static final long OPEN_COOLDOWN_MS = 2500;
    private static final long RETURN_COOLDOWN_MS = 3000;
    private static final long STATE_TIMEOUT_MS = 9000;
    /** 点卡片后等弹窗的最长时间，超时复位（可重试一次）。 */
    private static final long POPUP_WAIT_MS = 2500;

    // 诊断原因枚举（固定字符串，不含聊天原文）
    private static final String R_DISABLED = "总开关关闭";
    private static final String R_NO_WINDOW = "无窗口内容或窗口不是微信";
    private static final String R_TOO_FEW = "窗口节点过少";
    private static final String R_NOT_FOUND = "未发现红包文本";
    private static final String R_CLICKED_CARD = "发现卡片已点击";
    private static final String R_DEAD = "卡片已领取/过期跳过";
    private static final String R_DEDUP = "卡片冷却去重跳过";
    private static final String R_WAIT_POPUP = "已点卡片，等待弹窗出现";
    private static final String R_NO_POPUP = "点卡片后未见弹窗，已复位等待";
    private static final String R_OPEN_NODE = "已进入拆红包（点拆按钮）";
    private static final String R_OPEN_COORD = "坐标兜底点击拆按钮";
    private static final String R_OPENED = "已拆开";
    private static final String R_DETAIL = "详情页（非本应用拆开，不处理）";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Long> clickedCards = new HashMap<>();
    private final Object scanToken = new Object();

    private int state = STATE_IDLE;
    private long stateSince = 0;
    private long lastOpenAttempt = 0;
    private long lastReturn = 0;
    private boolean openScheduled = false;
    private String lastWindowClass = "";
    /** 事件回调内同步立即扫描的节流时间戳（防 contentChanged 高频触发全量 collect）。 */
    private long lastImmediateScanAt = 0;
    private boolean lastScanWasWechat = false;
    private boolean heartbeatActive = false;
    // 本次扫描的诊断计数（只记数字，不记文本）
    private int curNodeCount = 0;
    private int curHongbaoCount = 0;
    private String curRootInfo = "-";
    private String lastCardKey = null;
    private int cardRetry = 0;
    // ---- v2.0 截图识别状态 ----
    private long lastWechatEventAt = 0;
    private boolean shotInFlight = false;
    private long lastShotAt = 0;
    private long shotBackoffUntil = 0;
    private boolean shotHeartbeatActive = false;
    private int openTapRetry = 0;
    // ---- v2.2 金簇定位/补点序列状态 ----
    /** 本次抢包已点“开”总次数（盲点+金簇+补点），上限防乱点。 */
    private int openTapCount = 0;
    /** 本次抢包已点金簇次数（上限 2，防动画期同点反复点）。 */
    private int goldTapCount = 0;
    /** Y 补点序列下标（58/66/54）。 */
    private int fallbackYIndex = 0;
    /** v2.3：金簇后是否已在校准/中心坐标重复点过一次。 */
    private boolean centerRepeatDone = false;
    /** 上一张验证截图红占比（诊断记变化），-1 无。 */
    private int prevRedPercent = -1;
    private static final int[] FALLBACK_Y_PERCENTS = {58, 66, 54};
    private static final int MAX_OPEN_TAPS = 6;
    // ---- v2.1 极速模式状态 ----
    /** 极速模式自适应截图最小间隔：350 起，遇间隔太短错误码 3 步进 +150（上限 1200），成功缓慢回落。 */
    private long adaptiveShotIntervalMs = 350;
    private boolean shotRetryScheduled = false;
    // 本次抢包各阶段时间戳（只记毫秒数写诊断，不含内容）
    private long grabEventAt = 0;
    private long grabShotReqAt = 0;
    private long grabCardTapAt = 0;
    private long grabOpenTapAt = 0;
    /** 极速模式点卡片后盲点“开”的待执行任务（弹窗先被截图确认时取消，防重复点）。 */
    private final Runnable fastOpenRunnable = new Runnable() {
        @Override
        public void run() {
            if (state != STATE_CLICKED_CARD || !Prefs.fastMode(HongbaoAccessibilityService.this)) return;
            if (!foregroundLooksWechat()) {
                // 已切到别的 App：绝不盲点，复位
                diagShot("截图识别", "极速点开前发现不在微信已复位", true);
                setState(STATE_IDLE);
                cardRetry = 0;
                return;
            }
            String src = blindTapSource();
            tapOpenCoord();
            diagShot("截图识别", "极速盲点开 " + coordDetail(
                    Prefs.effectiveOpenXPermille(HongbaoAccessibilityService.this),
                    Prefs.effectiveOpenYPermille(HongbaoAccessibilityService.this), src)
                    + " " + timingDetail(), true);
            setState(STATE_OPENED);
            // 点卡片后约 850ms 截图验证（盲点在约 500ms，此处再等约 350ms）
            scheduleVerifyShot(350);
        }
    };

    private boolean fast() {
        return Prefs.fastMode(this);
    }

    /** 阶段耗时文案：事件→截图 / 截图→点卡 / 点卡→点开 / 总（缺失阶段不写）。 */
    private String timingDetail() {
        StringBuilder sb = new StringBuilder("耗时");
        if (grabEventAt > 0 && grabShotReqAt >= grabEventAt) {
            sb.append(" 事件→截图").append(grabShotReqAt - grabEventAt).append("ms");
        }
        if (grabShotReqAt > 0 && grabCardTapAt >= grabShotReqAt) {
            sb.append(" 截图→点卡").append(grabCardTapAt - grabShotReqAt).append("ms");
        }
        if (grabCardTapAt > 0 && grabOpenTapAt >= grabCardTapAt) {
            sb.append(" 点卡→点开").append(grabOpenTapAt - grabCardTapAt).append("ms");
        }
        if (grabEventAt > 0 && grabOpenTapAt >= grabEventAt) {
            sb.append(" 总").append(grabOpenTapAt - grabEventAt).append("ms");
        }
        return sb.toString();
    }

    /** 盲点来源文案：有校准坐标用校准，否则手动设置坐标。 */
    private String blindTapSource() {
        return Prefs.hasCalibration(this) ? "盲点校准坐标" : "盲点设置坐标";
    }

    /** 坐标诊断文案：来源 + 百分比（一位小数）。 */
    private String coordDetail(int xPermille, int yPermille, String source) {
        return source + " X" + (xPermille / 10) + "." + (xPermille % 10)
                + "% Y" + (yPermille / 10) + "." + (yPermille % 10) + "%";
    }

    /** 按千分比坐标点“开”（手势 90ms，v2.3 加长防按钮不认短触），记录时间戳与次数。 */
    private void tapOpenPercent(int xPermille, int yPermille) {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        tap(dm.widthPixels * xPermille / 1000f,
                dm.heightPixels * yPermille / 1000f, 90);
        lastOpenAttempt = System.currentTimeMillis();
        grabOpenTapAt = lastOpenAttempt;
        openTapCount++;
    }

    /** 按有效坐标（校准优先）盲点“开”。 */
    private void tapOpenCoord() {
        tapOpenPercent(Prefs.effectiveOpenXPermille(this),
                Prefs.effectiveOpenYPermille(this));
    }

    /** 新一轮抢包开始时重置点“开”序列计数。 */
    private void resetOpenSequence() {
        openTapCount = 0;
        goldTapCount = 0;
        fallbackYIndex = 0;
        centerRepeatDone = false;
        openTapRetry = 0;
        prevRedPercent = -1;
    }

    /** 活跃窗口包名明确不是微信时返回 false；拿不到包名时不拦（空壳 root 包名仍是微信）。 */
    private boolean foregroundLooksWechat() {
        try {
            AccessibilityNodeInfo active = getRootInActiveWindow();
            if (active == null) return true;
            CharSequence pkg = active.getPackageName();
            return pkg == null || WECHAT_PACKAGE.contentEquals(pkg);
        } catch (Exception e) {
            return true;
        }
    }

    private void scheduleVerifyShot(long delayMs) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                requestScreenshot();
            }
        }, delayMs);
    }

    /** 停留微信时持续复扫：静态聊天页没有新事件也能发现卡片；离开微信立即停。 */
    private final Runnable heartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (!Prefs.enabled(HongbaoAccessibilityService.this)) {
                heartbeatActive = false;
                return;
            }
            scan();
            if (lastScanWasWechat) {
                handler.postDelayed(this, 1500);
            } else {
                heartbeatActive = false;
            }
        }
    };

    private void startHeartbeat() {
        if (heartbeatActive) return;
        heartbeatActive = true;
        handler.postDelayed(heartbeatRunnable, 1500);
    }

    /** 截图心跳：停留微信时约每 2 秒截一次找卡片；离开微信/关开关即停。 */
    private final Runnable shotHeartbeatRunnable = new Runnable() {
        @Override
        public void run() {
            if (!screenshotUsable()
                    || System.currentTimeMillis() - lastWechatEventAt > 20000
                    && !lastScanWasWechat) {
                shotHeartbeatActive = false;
                return;
            }
            requestScreenshot();
            handler.postDelayed(this, fast() ? 700 : 2000);
        }
    };

    private void startShotHeartbeat() {
        if (shotHeartbeatActive || !screenshotUsable()) return;
        shotHeartbeatActive = true;
        handler.postDelayed(shotHeartbeatRunnable, fast() ? 300 : 600);
    }

    private boolean screenshotUsable() {
        return Build.VERSION.SDK_INT >= 30
                && Prefs.enabled(this)
                && Prefs.screenshotMode(this);
    }

    /** 写一条诊断历史（固定原因 + 计数 + root 简写，不含聊天原文）。 */
    private void diag(String reason, boolean force) {
        Prefs.addDiagHistory(this, reason, curNodeCount, curHongbaoCount, curRootInfo, force);
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        setState(STATE_IDLE);
        Prefs.setServiceConnected(this);
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        Prefs.setServiceDisconnected(this);
        handler.removeCallbacksAndMessages(null);
        return super.onUnbind(intent);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null || !WECHAT_PACKAGE.contentEquals(pkg)) return;
        Prefs.touchWechatEvent(this);
        lastWechatEventAt = System.currentTimeMillis();
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence cls = event.getClassName();
            lastWindowClass = cls == null ? "" : cls.toString();
        }
        if (!Prefs.enabled(this)) {
            curNodeCount = 0;
            curHongbaoCount = 0;
            curRootInfo = "mm/-@event";
            diag(R_DISABLED, false);
            return;
        }
        scheduleScanBatch();
        startHeartbeat();
        startShotHeartbeat();
        // 事件后稍等卡片渲染再截一次（与心跳共用限流，不会连环截）
        // 极速 80ms / 稳妥 450ms
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                requestScreenshot();
            }
        }, fast() ? 80 : 450);
        // event.getSource() 只能在回调内同步使用：向上找 root 后立即扫一次，
        // 绝不存起来供延迟扫描复用（延迟时节点已被回收，只剩 1 个空壳节点，
        // 这正是 v1.2 “节点1”的根因）。节流 300ms 防高频事件全量 collect。
        long now = System.currentTimeMillis();
        if (now - lastImmediateScanAt >= 300) {
            lastImmediateScanAt = now;
            AccessibilityNodeInfo eventRoot = null;
            try {
                AccessibilityNodeInfo src = event.getSource();
                if (src != null) {
                    AccessibilityNodeInfo top = src;
                    for (int i = 0; i < 30; i++) {
                        AccessibilityNodeInfo parent = top.getParent();
                        if (parent == null) break;
                        top = parent;
                    }
                    if (isWechatRoot(top)) eventRoot = top;
                }
            } catch (Exception ignored) {
                // source 可能已被回收，忽略，立即扫描仍走 active/windows 多路候选
            }
            scan(eventRoot);
        }
    }

    @Override
    public void onInterrupt() {
        // 无需处理
    }

    @Override
    public void onDestroy() {
        Prefs.setServiceDisconnected(this);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** 事件后约 0/500/1200ms 各扫一次，防红包卡片晚渲染；新事件重置批次防堆积。 */
    private void scheduleScanBatch() {
        handler.removeCallbacksAndMessages(scanToken);
        long[] delays = {0, 500, 1200};
        for (long d : delays) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    scan();
                }
            }, scanToken, d);
        }
    }

    private void scheduleScanDelayed(long delayMs) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                scan();
            }
        }, scanToken, delayMs);
    }

    private void setState(int s) {
        state = s;
        stateSince = System.currentTimeMillis();
    }

    private void scan() {
        scan(null);
    }

    /**
     * @param eventRoot 仅事件回调内同步传入的 source root（可为 null）；
     *                  延迟/心跳扫描传 null，绝不复用已回收的事件节点。
     */
    private void scan(AccessibilityNodeInfo eventRoot) {
        if (!Prefs.enabled(this)) {
            curNodeCount = 0;
            curHongbaoCount = 0;
            curRootInfo = "-";
            diag(R_DISABLED, false);
            lastScanWasWechat = false;
            return;
        }
        long now = System.currentTimeMillis();
        if (state != STATE_IDLE && now - stateSince > STATE_TIMEOUT_MS) {
            setState(STATE_IDLE);
            cardRetry = 0;
        }

        RootPick pick = acquireBestWechatRoot(eventRoot);
        if (pick == null) {
            curNodeCount = 0;
            curHongbaoCount = 0;
            // curRootInfo 已由 acquireBestWechatRoot 写明实际活跃窗口，便于区分
            // “切回助手”与“在微信里却拿不到窗口”
            diag(R_NO_WINDOW, false);
            lastScanWasWechat = false;
            return;
        }
        lastScanWasWechat = true;
        AccessibilityNodeInfo root = pick.root;
        List<AccessibilityNodeInfo> nodes = pick.nodes;
        List<String> texts = pick.texts;
        curNodeCount = nodes.size();
        curHongbaoCount = pick.hongbaoCount;
        curRootInfo = rootInfo(root) + "@" + pick.source;
        CharSequence rootCls = root.getClassName();
        String windowClass = rootCls != null && rootCls.length() > 0
                ? rootCls.toString() : lastWindowClass;
        boolean luckyMoneyWindow = windowClass.contains("LuckyMoney");

        // 多路候选里节点最多的仍 <10 且无可操作内容：窗口是空壳，记诊断等下轮
        if (nodes.size() < 10 && pick.hongbaoCount == 0
                && findExplicitOpenNode(nodes, texts) == null) {
            diag(R_TOO_FEW, false);
            return;
        }

        boolean detailPage = containsAny(texts, "红包详情")
                || containsAny(texts, "已存入零钱");

        // 详情页：只有我们刚拆完时才自动返回，避免干扰手动查看
        if (detailPage && state == STATE_OPENED) {
            Prefs.incOpened(this);
            diag(R_OPENED, true);
            setState(STATE_IDLE);
            cardRetry = 0;
            if (Prefs.autoReturn(this) && now - lastReturn > RETURN_COOLDOWN_MS) {
                lastReturn = now;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                }, 900);
            }
            return;
        }
        if (detailPage) {
            diag(R_DETAIL, false);
            return;
        }

        // 明确拆按钮节点（不含祝福语判定）
        AccessibilityNodeInfo explicitOpen = findExplicitOpenNode(nodes, texts);
        boolean popupFeature = luckyMoneyWindow
                || containsAny(texts, "查看领取详情");
        AccessibilityNodeInfo singleOpen = findSingleOpenNode(nodes, texts);
        boolean hasCard = hasCardCandidate(texts);

        // 拆红包流程：明确拆按钮 / 单字“开”+弹窗特征 / LuckyMoney 窗口
        if (explicitOpen != null
                || (singleOpen != null && (popupFeature || state == STATE_CLICKED_CARD))
                || (luckyMoneyWindow && state == STATE_CLICKED_CARD)) {
            scheduleOpen();
            return;
        }

        // 已点卡片、等弹窗
        if (state == STATE_CLICKED_CARD) {
            if (hasCard) {
                // 窗口里仍是卡片且无弹窗特征：弹窗还没来或点击没生效
                if (now - stateSince > POPUP_WAIT_MS) {
                    resetAfterNoPopup();
                } else {
                    diag(R_WAIT_POPUP, false);
                    scheduleScanDelayed(700);
                }
                return;
            }
            // 卡片消失、无明确拆按钮：多半已是弹窗（按钮无文本），坐标兜底
            if (now - stateSince > 700) {
                scheduleOpen();
            } else {
                diag(R_WAIT_POPUP, false);
                scheduleScanDelayed(700);
            }
            return;
        }

        // 聊天页优先点卡片（OPENED 状态等详情页/超时，不乱点）
        if (state == STATE_IDLE) {
            tryClickCard(nodes, texts, now);
        }
    }

    /** 点卡片后没进弹窗：复位，清除该卡片去重允许重试一次，防死循环。 */
    private void resetAfterNoPopup() {
        diag(R_NO_POPUP, true);
        setState(STATE_IDLE);
        if (cardRetry < 1 && lastCardKey != null) {
            cardRetry++;
            clickedCards.remove(lastCardKey);
            scheduleScanBatch();
        } else {
            cardRetry = 0;
        }
    }

    /** 极速点卡片后盲点“开”的等待：约 500ms 等弹窗动画，延迟设置作下限参考，封顶约 650ms。 */
    private long fastOpenWaitMs() {
        return Math.min(650, Math.max(500, Prefs.delayMs(this)));
    }

    private void scheduleOpen() {
        long now = System.currentTimeMillis();
        if (openScheduled || now - lastOpenAttempt < OPEN_COOLDOWN_MS) return;
        openScheduled = true;
        int delay = Prefs.delayMs(this);
        if (fast()) delay = (int) Math.min(650, Math.max(500, delay));
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                openScheduled = false;
                doOpen();
            }
        }, delay);
    }

    private void doOpen() {
        if (!Prefs.enabled(this)) {
            diag(R_DISABLED, false);
            return;
        }
        lastOpenAttempt = System.currentTimeMillis();
        // v2.1 极速：不等截图确认，弹窗动画时间已在 scheduleOpen 延迟里等过，
        // 直接按坐标点“开”再截图验证（不在微信前台则不盲点）。
        if (fast() && screenshotUsable() && state == STATE_CLICKED_CARD) {
            if (!foregroundLooksWechat()) {
                diagShot("截图识别", "极速点开前发现不在微信已复位", true);
                setState(STATE_IDLE);
                cardRetry = 0;
                return;
            }
            String src = blindTapSource();
            tapOpenCoord();
            diagShot("截图识别", "极速盲点开 " + coordDetail(
                    Prefs.effectiveOpenXPermille(this),
                    Prefs.effectiveOpenYPermille(this), src)
                    + " " + timingDetail(), true);
            setState(STATE_OPENED);
            scheduleVerifyShot(350);
            return;
        }
        // v2.0 稳妥：截图模式下拆红包先截屏确认弹窗红色占比，确认了才点“开”，
        // 不再靠节点空壳/坐标盲点（节点模式的拆按钮点击仍在 scan 里并行）。
        if (screenshotUsable()) {
            requestScreenshot();
            return;
        }

        RootPick pick = acquireBestWechatRoot(null);
        if (pick == null) {
            // 拿不到微信窗口时绝不坐标乱点（可能已切到别的 App）
            curNodeCount = 0;
            curHongbaoCount = 0;
            diag(R_NO_WINDOW, false);
            lastScanWasWechat = false;
            setState(STATE_IDLE);
            cardRetry = 0;
            return;
        }
        {
            lastScanWasWechat = true;
            AccessibilityNodeInfo root = pick.root;
            List<AccessibilityNodeInfo> nodes = pick.nodes;
            List<String> texts = pick.texts;
            curNodeCount = nodes.size();
            curHongbaoCount = pick.hongbaoCount;
            curRootInfo = rootInfo(root) + "@" + pick.source;
            CharSequence rootCls = root.getClassName();
            String windowClass = rootCls != null && rootCls.length() > 0
                    ? rootCls.toString() : lastWindowClass;
            boolean luckyMoneyWindow = windowClass.contains("LuckyMoney");
            // 节点空壳时不坐标乱点，记诊断复位等心跳/事件再扫
            if (nodes.size() < 10 && pick.hongbaoCount == 0
                    && findExplicitOpenNode(nodes, texts) == null) {
                diag(R_TOO_FEW, false);
                setState(STATE_IDLE);
                cardRetry = 0;
                return;
            }

            AccessibilityNodeInfo openNode = findExplicitOpenNode(nodes, texts);
            if (openNode == null) {
                AccessibilityNodeInfo single = findSingleOpenNode(nodes, texts);
                if (single != null && (luckyMoneyWindow
                        || containsAny(texts, "查看领取详情")
                        || state == STATE_CLICKED_CARD)) {
                    openNode = single;
                }
            }
            if (openNode != null && clickNodeOrAncestor(openNode)) {
                diag(R_OPEN_NODE, true);
                setState(STATE_OPENED);
                scheduleScanBatch();
                return;
            }
            // 复查：仍是卡片页且无弹窗特征时不坐标乱点（v1.0 的主 bug）
            if (hasCardCandidate(texts) && !luckyMoneyWindow
                    && !containsAny(texts, "查看领取详情")) {
                resetAfterNoPopup();
                return;
            }
        }
        // 文本节点找不到：坐标兜底（校准优先，其次设置页手动坐标）
        String src = blindTapSource();
        tapOpenCoord();
        diag(R_OPEN_COORD + " " + coordDetail(
                Prefs.effectiveOpenXPermille(this),
                Prefs.effectiveOpenYPermille(this), src), true);
        setState(STATE_OPENED);
        scheduleScanBatch();
    }

    /** 返回是否点中卡片；诊断原因在此记录。 */
    private boolean tryClickCard(List<AccessibilityNodeInfo> nodes, List<String> texts, long now) {
        pruneClicked(now);
        boolean sawDead = false;
        boolean sawDedup = false;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        Rect screen = new Rect(0, 0, dm.widthPixels, dm.heightPixels);
        for (int i = 0; i < nodes.size(); i++) {
            String t = texts.get(i);
            AccessibilityNodeInfo node = nodes.get(i);
            boolean textCandidate = isCardText(t);
            boolean idCandidate = !textCandidate && isCardViewId(node);
            if (!textCandidate && !idCandidate) continue;
            if (textCandidate && isDeadText(t)) {
                sawDead = true;
                continue;
            }

            Rect nodeBounds = new Rect();
            node.getBoundsInScreen(nodeBounds);
            if (nodeBounds.width() <= 0 || nodeBounds.height() <= 0) continue;
            if (!Rect.intersects(nodeBounds, screen)) continue;
            if (idCandidate) {
                // viewId 只作辅助：尺寸须像一张卡片，防 id 复用误点
                if (nodeBounds.width() < dm.widthPixels * 0.3f
                        || nodeBounds.height() < dp(36)
                        || nodeBounds.height() > dm.heightPixels * 0.4f) {
                    continue;
                }
            }

            AccessibilityNodeInfo card = clickableAncestor(node, 10);
            Rect tapBounds = nodeBounds;
            boolean useAncestorClick = false;
            if (card != null) {
                Rect cardBounds = new Rect();
                card.getBoundsInScreen(cardBounds);
                // 祖先过大（疑似整个列表）时不点祖先、也不用其子树判死，
                // 直接手势点卡片文本节点中心
                if (cardBounds.width() > 0 && cardBounds.height() > 0
                        && cardBounds.height() <= dm.heightPixels * 0.4f) {
                    if (subtreeHasDeadText(card)) {
                        sawDead = true;
                        continue;
                    }
                    tapBounds = cardBounds;
                    useAncestorClick = true;
                }
            }

            String key = (tapBounds.centerX() / 40) + ":" + (tapBounds.centerY() / 40)
                    + ":" + tapBounds.width() / 40 + "x" + tapBounds.height() / 40;
            Long last = clickedCards.get(key);
            if (last != null && now - last < CARD_DEDUP_MS) {
                sawDedup = true;
                continue;
            }

            clickedCards.put(key, now);
            lastCardKey = key;
            boolean ok = useAncestorClick
                    && card.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            if (!ok) tap(tapBounds.centerX(), tapBounds.centerY());
            Prefs.incClicked(this);
            grabEventAt = lastWechatEventAt;
            grabCardTapAt = System.currentTimeMillis();
            grabOpenTapAt = 0;
            resetOpenSequence();
            diag(R_CLICKED_CARD, true);
            setState(STATE_CLICKED_CARD);
            scheduleScanBatch();
            if (fast() && screenshotUsable()) {
                // 极速：等弹窗动画约 500ms 直接点“开”（延迟设置作下限参考，封顶 650ms）
                handler.removeCallbacks(fastOpenRunnable);
                handler.postDelayed(fastOpenRunnable, fastOpenWaitMs());
            }
            return true; // 一次只点一个
        }
        if (sawDead) {
            diag(R_DEAD, false);
        } else if (sawDedup) {
            diag(R_DEDUP, false);
        } else {
            diag(R_NOT_FOUND, false);
        }
        return false;
    }

    private boolean isCardText(String t) {
        return t.contains("微信红包") || t.contains("领取红包");
    }

    private boolean hasCardCandidate(List<String> texts) {
        for (String t : texts) {
            if (isCardText(t) && !isDeadText(t)) return true;
        }
        return false;
    }

    /** 明确拆按钮：整段文本就是拆按钮字样，避免聊天内容误匹配。 */
    private AccessibilityNodeInfo findExplicitOpenNode(
            List<AccessibilityNodeInfo> nodes, List<String> texts) {
        for (int i = 0; i < nodes.size(); i++) {
            String t = texts.get(i).trim();
            if (t.equals("拆红包") || t.equals("打开红包")
                    || (t.contains("拆开红包") && t.length() <= 6)) {
                return nodes.get(i);
            }
        }
        return null;
    }

    /** 单字“开”容易误匹配，调用方必须再结合弹窗特征/已点卡片状态采用。 */
    private AccessibilityNodeInfo findSingleOpenNode(
            List<AccessibilityNodeInfo> nodes, List<String> texts) {
        for (int i = 0; i < nodes.size(); i++) {
            if (texts.get(i).trim().equals("开")) return nodes.get(i);
        }
        return null;
    }

    private boolean clickNodeOrAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo target = clickableAncestor(node, 8);
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true;
        }
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (bounds.width() > 0 && bounds.height() > 0) {
            tap(bounds.centerX(), bounds.centerY());
            return true;
        }
        return false;
    }

    private AccessibilityNodeInfo clickableAncestor(AccessibilityNodeInfo node, int maxUp) {
        AccessibilityNodeInfo cur = node;
        for (int i = 0; i <= maxUp && cur != null; i++) {
            if (cur.isClickable() && cur.isEnabled()) return cur;
            cur = cur.getParent();
        }
        return null;
    }

    /**
     * 只看卡片自身子树内“可见”的已领取/过期字样。
     * 系统消息“XX领取了你的红包”在卡片子树外，不会误伤；
     * 子树内不可见的残留节点也不算。
     */
    private boolean subtreeHasDeadText(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> nodes = collect(root, 300);
        for (AccessibilityNodeInfo n : nodes) {
            if (n.isVisibleToUser() && isDeadText(nodeText(n))) return true;
        }
        return false;
    }

    /** 已知红包卡片相关 viewId 后缀（历代微信版本），仅作辅助候选。 */
    private boolean isCardViewId(AccessibilityNodeInfo node) {
        String id = node.getViewIdResourceName();
        if (id == null) return false;
        int slash = id.lastIndexOf('/');
        String suffix = slash >= 0 ? id.substring(slash + 1) : id;
        switch (suffix) {
            case "atb": case "aum": case "bah": case "bal": // 8.0.45/47 一带
            case "aou": case "aq7": case "b5m": case "b5q":
            case "ap9": case "aql": case "b6c": case "b6g":
            case "ar0": case "asb": case "b93": case "b97":
                return true;
            default:
                return false;
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** root 是否可认作微信窗口：包名是微信，或包名为空但类名是微信的。 */
    private boolean isWechatRoot(AccessibilityNodeInfo root) {
        if (root == null) return false;
        CharSequence pkg = root.getPackageName();
        if (pkg != null) return WECHAT_PACKAGE.contentEquals(pkg);
        CharSequence cls = root.getClassName();
        return cls != null && cls.toString().startsWith(WECHAT_PACKAGE);
    }

    /** 多路候选选出的最优 root 及其已 collect 的节点/文本，避免重复遍历。 */
    private static final class RootPick {
        final AccessibilityNodeInfo root;
        final List<AccessibilityNodeInfo> nodes;
        final List<String> texts;
        final int hongbaoCount;
        /** 来源标记：active / windows / event，写进诊断。 */
        final String source;

        RootPick(AccessibilityNodeInfo root, List<AccessibilityNodeInfo> nodes,
                 List<String> texts, int hongbaoCount, String source) {
            this.root = root;
            this.nodes = nodes;
            this.texts = texts;
            this.hongbaoCount = hongbaoCount;
            this.source = source;
        }
    }

    /**
     * 多路候选选最优：事件回调内同步传入的 eventRoot（可为 null）+
     * getRootInActiveWindow() + getWindows() 里所有微信 root，全部 collect
     * 一遍，选节点数最多的（并列时含“红包”节点多者胜，再并列优先
     * active > windows > event）。任一路拿到的是已回收空壳（节点数 1）
     * 都不会再掩盖其他路的完整窗口树——v1.2 的 bug 正是优先用了空壳。
     * 全部落空时把实际活跃窗口简写进 curRootInfo，诊断里能区分
     * “切回助手”与“在微信里拿不到窗口”。
     */
    private RootPick acquireBestWechatRoot(AccessibilityNodeInfo eventRoot) {
        RootPick best = null;
        if (eventRoot != null && isWechatRoot(eventRoot)) {
            best = pickCandidate(eventRoot, "event", best);
        }
        AccessibilityNodeInfo active = null;
        try {
            active = getRootInActiveWindow();
        } catch (Exception ignored) {
        }
        if (isWechatRoot(active)) {
            best = pickCandidate(active, "active", best);
        } else {
            curRootInfo = (active == null ? "null/-" : rootInfo(active)) + "@active";
        }
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            int seen = 0;
            for (AccessibilityWindowInfo w : windows) {
                if (seen >= 6) break;
                AccessibilityNodeInfo r = null;
                try {
                    r = w.getRoot();
                } catch (Exception ignored) {
                }
                if (!isWechatRoot(r)) continue;
                seen++;
                best = pickCandidate(r, "windows", best);
            }
        } catch (Exception ignored) {
            // getWindows 在个别 ROM 上可能抛异常，忽略，靠其他候选
        }
        return best;
    }

    /** collect 一个候选 root，与当前最优比较后返回胜者。 */
    private RootPick pickCandidate(AccessibilityNodeInfo root, String source,
                                   RootPick best) {
        List<AccessibilityNodeInfo> nodes;
        try {
            nodes = collect(root, 3000);
        } catch (Exception e) {
            return best; // 节点已回收等异常：该候选作废
        }
        if (nodes.isEmpty()) return best;
        List<String> texts = new ArrayList<>(nodes.size());
        int hongbao = 0;
        for (AccessibilityNodeInfo n : nodes) {
            String t;
            try {
                t = nodeText(n);
            } catch (Exception e) {
                t = "";
            }
            texts.add(t);
            if (t.contains("红包")) hongbao++;
        }
        RootPick cand = new RootPick(root, nodes, texts, hongbao, source);
        if (best == null) return cand;
        if (cand.nodes.size() != best.nodes.size()) {
            return cand.nodes.size() > best.nodes.size() ? cand : best;
        }
        if (cand.hongbaoCount != best.hongbaoCount) {
            return cand.hongbaoCount > best.hongbaoCount ? cand : best;
        }
        return sourcePriority(cand.source) > sourcePriority(best.source) ? cand : best;
    }

    private int sourcePriority(String source) {
        if ("active".equals(source)) return 3;
        if ("windows".equals(source)) return 2;
        return 1; // event
    }

    /** root 包名/类名简写，如 mm/LauncherUI、clean/MainActivity、null/-。 */
    private String rootInfo(AccessibilityNodeInfo root) {
        if (root == null) return "null/-";
        CharSequence pkg = root.getPackageName();
        String p = pkg == null ? "null"
                : WECHAT_PACKAGE.contentEquals(pkg) ? "mm"
                : lastSegment(pkg.toString());
        CharSequence cls = root.getClassName();
        String c = cls == null ? "-" : lastSegment(cls.toString());
        return p + "/" + c;
    }

    private String lastSegment(String s) {
        int dot = s.lastIndexOf('.');
        return dot >= 0 && dot < s.length() - 1 ? s.substring(dot + 1) : s;
    }

    private boolean isDeadText(String t) {
        return t.contains("已领取") || t.contains("已被领完")
                || t.contains("手慢了") || t.contains("已过期")
                || t.contains("红包已失效");
    }

    private boolean containsAny(List<String> texts, String needle) {
        for (String t : texts) {
            if (t.contains(needle)) return true;
        }
        return false;
    }

    private String nodeText(AccessibilityNodeInfo node) {
        StringBuilder sb = new StringBuilder();
        CharSequence text = node.getText();
        if (text != null) sb.append(text);
        CharSequence desc = node.getContentDescription();
        if (desc != null) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(desc);
        }
        return sb.toString();
    }

    private List<AccessibilityNodeInfo> collect(AccessibilityNodeInfo root, int cap) {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        ArrayDeque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        stack.push(root);
        while (!stack.isEmpty() && out.size() < cap) {
            AccessibilityNodeInfo cur = stack.pop();
            out.add(cur);
            int childCount = cur.getChildCount();
            for (int i = childCount - 1; i >= 0; i--) {
                AccessibilityNodeInfo child = cur.getChild(i);
                if (child != null) stack.push(child);
            }
        }
        return out;
    }

    private void pruneClicked(long now) {
        Iterator<Map.Entry<String, Long>> it = clickedCards.entrySet().iterator();
        while (it.hasNext()) {
            if (now - it.next().getValue() > CARD_DEDUP_MS) it.remove();
        }
    }

    // ================= v2.0 截图识别（像素分析，纯 Java，无 OCR/ML 库） =================
    //
    // 原理：微信把节点树抹成空壳后改看像素。截图降采样到宽 360 后：
    // - 红包卡片是橙色宽矩形（约 #FA9D3B），用 RGB 阈值找橙色连通簇，
    //   已领取卡片是浅米色（蓝通道高）会被阈值排除；
    // - 拆红包弹窗中央大面积红色，红色占比够高才点“开”坐标；
    // - 详情页中央红色消失后才自动返回。
    // 截图只在本机内存分析，Bitmap 用完 recycle，不保存、不外传。

    /** 稳妥模式截图最小间隔（v2.0）；极速模式用 adaptiveShotIntervalMs 自适应。 */
    private static final long SHOT_MIN_INTERVAL_MS = 1200;
    private static final long FAST_SHOT_INTERVAL_MIN_MS = 350;
    private static final long FAST_SHOT_INTERVAL_MAX_MS = 1200;
    /** 降采样宽：稳妥 360 / 极速 270（像素量约减半，分析更快，阈值不变）。 */
    private static final int SHOT_DOWN_WIDTH = 360;
    private static final int FAST_SHOT_DOWN_WIDTH = 270;

    private long currentShotMinIntervalMs() {
        return fast() ? adaptiveShotIntervalMs : SHOT_MIN_INTERVAL_MS;
    }

    /** 请求一次截图（带限流/退避/防重入）。状态决定截后干什么。 */
    private void requestScreenshot() {
        if (!screenshotUsable() || shotInFlight) return;
        long now = System.currentTimeMillis();
        if (now < shotBackoffUntil) return;
        long minInterval = currentShotMinIntervalMs();
        if (now - lastShotAt < minInterval) {
            // 抢包进行中被间隔挡住时排一次补截，别等下一轮心跳（极速验证截图靠这个）
            if (state != STATE_IDLE && !shotRetryScheduled) {
                shotRetryScheduled = true;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        shotRetryScheduled = false;
                        requestScreenshot();
                    }
                }, minInterval - (now - lastShotAt) + 10);
            }
            return;
        }
        // 只在微信前台时截：最近有微信事件，或节点扫描确认微信在前台
        if (now - lastWechatEventAt > 20000 && !lastScanWasWechat) return;
        shotInFlight = true;
        lastShotAt = now;
        if (state == STATE_IDLE) grabShotReqAt = now;
        Executor executor = new Executor() {
            @Override
            public void execute(Runnable command) {
                handler.post(command);
            }
        };
        try {
            takeScreenshot(0, executor, new TakeScreenshotCallback() {
                @Override
                public void onSuccess(ScreenshotResult result) {
                    shotInFlight = false;
                    // 极速自适应间隔：成功后缓慢回落（每次 -25ms，下限 350）
                    if (adaptiveShotIntervalMs > FAST_SHOT_INTERVAL_MIN_MS) {
                        adaptiveShotIntervalMs = Math.max(FAST_SHOT_INTERVAL_MIN_MS,
                                adaptiveShotIntervalMs - 25);
                    }
                    Bitmap bmp = null;
                    try {
                        HardwareBuffer buffer = result.getHardwareBuffer();
                        ColorSpace cs = result.getColorSpace();
                        Bitmap hw = Bitmap.wrapHardwareBuffer(buffer, cs);
                        if (hw != null) {
                            bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                            hw.recycle();
                        }
                        if (buffer != null) buffer.close();
                    } catch (Exception e) {
                        bmp = null;
                    }
                    if (bmp == null) {
                        onShotFailure(-1, "截图结果转换失败");
                        return;
                    }
                    try {
                        analyzeScreenshot(bmp);
                    } finally {
                        bmp.recycle();
                    }
                }

                @Override
                public void onFailure(int errorCode) {
                    shotInFlight = false;
                    onShotFailure(errorCode, shotErrorText(errorCode));
                }
            });
        } catch (Exception e) {
            shotInFlight = false;
            onShotFailure(-2, "截图调用异常");
        }
    }

    private String shotErrorText(int code) {
        switch (code) {
            case ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT:
                return "间隔太短";
            case ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS:
                return "无截图授权(需关开无障碍)";
            case ERROR_TAKE_SCREENSHOT_SECURE_WINDOW:
                return "安全窗口禁止截图";
            case ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY:
                return "显示无效";
            case ERROR_TAKE_SCREENSHOT_INVALID_WINDOW:
                return "窗口无效";
            case ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR:
                return "系统内部错误";
            default:
                return "未知错误";
        }
    }

    private void onShotFailure(int code, String text) {
        long now = System.currentTimeMillis();
        if (code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && fast()) {
            // 极速自适应：间隔步进 +150ms（上限 1.2s），按新间隔退避，不固定死等 2 秒
            adaptiveShotIntervalMs = Math.min(FAST_SHOT_INTERVAL_MAX_MS,
                    adaptiveShotIntervalMs + 150);
            shotBackoffUntil = lastShotAt + adaptiveShotIntervalMs;
            diagShot("截图失败", "码" + code + " " + text
                    + " 截图间隔→" + adaptiveShotIntervalMs + "ms", false);
            return;
        }
        long backoff = code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ? 2000
                : code == ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ? 10000
                : 5000;
        shotBackoffUntil = now + backoff;
        diagShot("截图失败", "码" + code + " " + text + " 退避" + (backoff / 1000) + "s",
                code == ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS);
    }

    private void diagShot(String reason, String detail, boolean force) {
        Prefs.addDiagHistory(this, reason, 0, 0, "shot", detail, force);
    }

    /** 一张截图的分析结果（只含计数/占比/坐标，不含任何文本）。 */
    private static final class ShotResult {
        int validClusters = 0;
        int maxClusterWPercent = 0;
        int maxClusterHPercent = 0;
        int redCenterPercent = 0;
        // 最靠下的合格卡片簇中心（原图坐标），-1 表示没有
        int cardCenterX = -1;
        int cardCenterY = -1;
        String cardKey = null;
        // v2.2 金色“开”按钮簇中心（原图坐标 + 千分比），-1 表示没有
        int goldCenterX = -1;
        int goldCenterY = -1;
        int goldXPermille = 0;
        int goldYPermille = 0;
        int goldWPercent = 0;
        // v2.3 中央区奶油金像素数（无金簇时写诊断帮判阈值）
        int creamPixelCount = 0;
    }

    private void analyzeScreenshot(Bitmap bmp) {
        long now = System.currentTimeMillis();
        if (state != STATE_IDLE && now - stateSince > STATE_TIMEOUT_MS) {
            setState(STATE_IDLE);
            cardRetry = 0;
            openTapRetry = 0;
        }
        ShotResult r = analyzePixels(bmp);
        String base = "橙簇" + r.validClusters
                + " 最大" + r.maxClusterWPercent + "%x" + r.maxClusterHPercent + "%"
                + " 红占比" + r.redCenterPercent + "%"
                + (prevRedPercent >= 0 && state != STATE_IDLE
                        ? "(前" + prevRedPercent + "%)" : "")
                + (r.goldCenterX >= 0
                        ? " 金簇中心 X" + (r.goldXPermille / 10) + "." + (r.goldXPermille % 10)
                                + "% Y" + (r.goldYPermille / 10) + "." + (r.goldYPermille % 10) + "%"
                        : " 金簇无 奶油像素" + r.creamPixelCount);
        // 弹窗确认（红占比够高）时定位到的金簇中心存为校准坐标，下次盲点直接用
        if (r.goldCenterX >= 0 && r.redCenterPercent >= 12
                && state != STATE_IDLE) {
            Prefs.saveCalibration(this, r.goldXPermille, r.goldYPermille);
        }

        if (state == STATE_IDLE) {
            // 中央大面积红色 = 弹窗已打开（手动点的），不把弹窗当卡片点
            if (r.redCenterPercent >= 18) {
                diagShot("截图识别", base + " 疑似弹窗不点卡片", false);
                return;
            }
            if (r.cardCenterX < 0) {
                diagShot("截图识别", base + " 未发现橙色卡片", false);
                return;
            }
            pruneClicked(now);
            Long last = clickedCards.get(r.cardKey);
            if (last != null && now - last < CARD_DEDUP_MS) {
                diagShot("截图识别", base + " 卡片冷却去重跳过", false);
                return;
            }
            clickedCards.put(r.cardKey, now);
            lastCardKey = r.cardKey;
            tap(r.cardCenterX, r.cardCenterY);
            Prefs.incClicked(this);
            grabEventAt = lastWechatEventAt;
            grabCardTapAt = System.currentTimeMillis();
            grabOpenTapAt = 0;
            resetOpenSequence();
            diagShot("截图识别", base + " 已点击卡片 " + timingDetail(), true);
            setState(STATE_CLICKED_CARD);
            if (fast()) {
                // 极速：不等截图确认弹窗，等弹窗动画约 500ms 直接点“开”，再截图验证
                handler.removeCallbacks(fastOpenRunnable);
                handler.postDelayed(fastOpenRunnable, fastOpenWaitMs());
            } else {
                // 稳妥：等弹窗渲染 + 拆红包延迟后再截屏确认弹窗
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        requestScreenshot();
                    }
                }, Prefs.delayMs(this) + 500);
            }
            return;
        }

        if (state == STATE_CLICKED_CARD) {
            if (r.redCenterPercent >= 12) {
                // 弹窗确认：优先点金簇中心（按钮本身），找不到才坐标
                // （极速盲点任务若还没跑，取消防重复点；稳妥模式同样金簇优先）
                handler.removeCallbacks(fastOpenRunnable);
                prevRedPercent = r.redCenterPercent;
                if (r.goldCenterX >= 0) {
                    goldTapCount++;
                    tapOpenPercent(r.goldXPermille, r.goldYPermille);
                    diagShot("截图识别", base + " 弹窗确认点开 "
                            + coordDetail(r.goldXPermille, r.goldYPermille, "金簇中心")
                            + " " + timingDetail(), true);
                } else {
                    String src = blindTapSource();
                    tapOpenCoord();
                    diagShot("截图识别", base + " 弹窗确认点开 "
                            + coordDetail(Prefs.effectiveOpenXPermille(this),
                                    Prefs.effectiveOpenYPermille(this), src)
                            + " " + timingDetail(), true);
                }
                setState(STATE_OPENED);
                scheduleVerifyShot(fast() ? 500 : 1800);
            } else if (now - stateSince > (fast() ? 1500 : POPUP_WAIT_MS + Prefs.delayMs(this))) {
                diagShot("截图识别", base + " 点卡片后未见弹窗已复位", true);
                setState(STATE_IDLE);
                if (cardRetry < 1 && lastCardKey != null) {
                    cardRetry++;
                    clickedCards.remove(lastCardKey);
                    scheduleVerifyShot(fast() ? 300 : 800);
                } else {
                    cardRetry = 0;
                }
            } else {
                diagShot("截图识别", base + " 等待弹窗", false);
                scheduleVerifyShot(fast() ? 350 : 800);
            }
            return;
        }

        // STATE_OPENED 验证（v2.3 点“开”序列）：
        // 红占比消失且无橙卡 ≈ 已进详情页，计数+自动返回，序列停；
        // 红消失但橙卡还在 = 弹窗没打开/已回聊天页，复位允许重试；
        // 红仍高 = 弹窗还在：先点金簇中心一次，再在校准/中心坐标重复
        // 点一次（间隔约 400ms），再依次补点 Y58%/66%/54%，点前确认
        // 微信前台，任一轮红消失即停；轮次用尽/超时复位防乱点。
        if (r.redCenterPercent < 8 && r.cardCenterX >= 0 && fast()) {
            diagShot("截图识别", base + " 点开后未见弹窗/详情已复位 " + timingDetail(), true);
            setState(STATE_IDLE);
            if (cardRetry < 1 && lastCardKey != null) {
                cardRetry++;
                clickedCards.remove(lastCardKey);
                scheduleVerifyShot(300);
            } else {
                cardRetry = 0;
            }
            resetOpenSequence();
            return;
        }
        if (r.redCenterPercent < 8) {
            Prefs.incOpened(this);
            diagShot("截图识别", base + " 已拆开 " + timingDetail(), true);
            setState(STATE_IDLE);
            cardRetry = 0;
            resetOpenSequence();
            if (Prefs.autoReturn(this) && now - lastReturn > RETURN_COOLDOWN_MS) {
                lastReturn = now;
                handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        performGlobalAction(GLOBAL_ACTION_BACK);
                    }
                }, 900);
            }
            return;
        }
        // 红仍高：弹窗还在，继续点“开”序列
        prevRedPercent = r.redCenterPercent;
        if (!fast() && now - stateSince <= 3500 && openTapCount == 0) {
            // 稳妥模式刚点完等详情页渲染，不急着补点（v2.0 行为）
            diagShot("截图识别", base + " 等待详情页", false);
            return;
        }
        if (openTapCount >= MAX_OPEN_TAPS
                || (fallbackYIndex >= FALLBACK_Y_PERCENTS.length
                        && centerRepeatDone
                        && (r.goldCenterX < 0 || goldTapCount >= 1))
                || now - stateSince > STATE_TIMEOUT_MS) {
            diagShot("截图识别", base + " 点开轮次用尽已复位 " + timingDetail(), true);
            setState(STATE_IDLE);
            cardRetry = 0;
            resetOpenSequence();
            return;
        }
        if (!foregroundLooksWechat()) {
            diagShot("截图识别", base + " 补点开前发现不在微信已复位", true);
            setState(STATE_IDLE);
            cardRetry = 0;
            resetOpenSequence();
            return;
        }
        if (r.goldCenterX >= 0 && goldTapCount < 1) {
            goldTapCount++;
            tapOpenPercent(r.goldXPermille, r.goldYPermille);
            diagShot("截图识别", base + " 弹窗仍在点开 "
                    + coordDetail(r.goldXPermille, r.goldYPermille, "金簇中心")
                    + " 第" + openTapCount + "点 " + timingDetail(), true);
            scheduleVerifyShot(fast() ? 400 : 1200);
            return;
        }
        if (!centerRepeatDone) {
            centerRepeatDone = true;
            String src = Prefs.hasCalibration(this) ? "校准坐标重复" : "中心坐标重复";
            tapOpenCoord();
            diagShot("截图识别", base + " 弹窗仍在点开 "
                    + coordDetail(Prefs.effectiveOpenXPermille(this),
                            Prefs.effectiveOpenYPermille(this), src)
                    + " 第" + openTapCount + "点 " + timingDetail(), true);
            scheduleVerifyShot(fast() ? 400 : 1200);
            return;
        }
        if (fallbackYIndex < FALLBACK_Y_PERCENTS.length) {
            int yPct = FALLBACK_Y_PERCENTS[fallbackYIndex++];
            int xPermille = Prefs.effectiveOpenXPermille(this);
            tapOpenPercent(xPermille, yPct * 10);
            diagShot("截图识别", base + " 弹窗仍在补点开 "
                    + coordDetail(xPermille, yPct * 10, "补点Y" + yPct + "%")
                    + " 第" + openTapCount + "点 " + timingDetail(), true);
            // 补点间隔约 300ms 级：350ms 后截图验证红是否消失，消失即停
            scheduleVerifyShot(fast() ? 350 : 900);
            return;
        }
        // 金簇/中心重复/Y 补点都用完：等一轮验证再复位
        diagShot("截图识别", base + " 等待详情页", false);
        scheduleVerifyShot(fast() ? 500 : 1200);
    }

    /**
     * 像素分析：降采样（稳妥宽 360 / 极速宽 270），橙色掩码连通域找卡片簇，
     * 中央区算红色占比，中央区（x25–75%、y35–85%）金色掩码找“开”按钮圆簇。
     * 橙色阈值针对卡片橙（约 #FA9D3B）：红高、绿中、蓝低且红绿差/绿蓝差明显；
     * 已领取浅米色卡片蓝通道高，被 B<140 排除。
     * 金色阈值针对实测浅奶油金按钮 RGB≈(235,205,153)：R>210、G>175、
     * B 在 105–195、R-B 45–105、G-B 25–75、R>G>B；卡片橙绿低、
     * 弹窗红绿更低，均被排除，奶油色文字行靠簇形过滤排除。
     */
    private ShotResult analyzePixels(Bitmap bmp) {
        ShotResult r = new ShotResult();
        int srcW = bmp.getWidth();
        int srcH = bmp.getHeight();
        if (srcW <= 0 || srcH <= 0) return r;
        int w = Math.min(fast() ? FAST_SHOT_DOWN_WIDTH : SHOT_DOWN_WIDTH, srcW);
        int h = Math.max(1, (int) ((long) srcH * w / srcW));
        Bitmap small = Bitmap.createScaledBitmap(bmp, w, h, true);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        if (small != bmp) small.recycle();

        boolean[] orange = new boolean[w * h];
        boolean[] gold = new boolean[w * h];
        long redCount = 0;
        long centerCount = 0;
        int cx0 = w * 15 / 100, cx1 = w * 85 / 100;
        int cy0 = h * 20 / 100, cy1 = h * 80 / 100;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int c = px[row + x];
                int red = (c >> 16) & 0xFF;
                int green = (c >> 8) & 0xFF;
                int blue = c & 0xFF;
                if (red > 180 && green >= 90 && green <= 215 && blue < 140
                        && red - green >= 40 && red - green <= 150
                        && green - blue > 40 && red - blue > 110) {
                    orange[row + x] = true;
                }
                // v2.3 浅奶油金“開”按钮 RGB≈(235,205,153)（用户弹窗图
                // 离线实测；v2.2 饱和金阈值 B<140 把它排除了）。只在中央区找。
                if (x >= w * 25 / 100 && x < w * 75 / 100
                        && y >= h * 35 / 100 && y < h * 85 / 100
                        && red > 210 && green > 175
                        && blue >= 105 && blue <= 195
                        && red - blue >= 45 && red - blue <= 105
                        && green - blue >= 25 && green - blue <= 75
                        && red > green && green > blue) {
                    gold[row + x] = true;
                    r.creamPixelCount++;
                }
                if (x >= cx0 && x < cx1 && y >= cy0 && y < cy1) {
                    centerCount++;
                    if (red > 150 && green < 110 && blue < 110
                            && red - green > 70 && red - blue > 70) {
                        redCount++;
                    }
                }
            }
        }
        px = null;
        r.redCenterPercent = centerCount == 0 ? 0
                : (int) (redCount * 100 / centerCount);

        // 连通域（4 邻域 BFS，迭代防栈溢出）
        boolean[] visited = new boolean[w * h];
        int[] stack = new int[w * h];
        float density = getResources().getDisplayMetrics().density;
        float scale = (float) w / srcW;
        int minCardH = (int) (50 * density * scale);
        int maxCardH = (int) (200 * density * scale);
        int bestBottom = -1;
        for (int i = 0; i < w * h; i++) {
            if (!orange[i] || visited[i]) continue;
            int sp = 0;
            stack[sp++] = i;
            visited[i] = true;
            int count = 0;
            int minX = w, maxX = 0, minY = h, maxY = 0;
            while (sp > 0) {
                int cur = stack[--sp];
                count++;
                int x = cur % w;
                int y = cur / w;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                if (x > 0 && orange[cur - 1] && !visited[cur - 1]) {
                    visited[cur - 1] = true;
                    stack[sp++] = cur - 1;
                }
                if (x < w - 1 && orange[cur + 1] && !visited[cur + 1]) {
                    visited[cur + 1] = true;
                    stack[sp++] = cur + 1;
                }
                if (y > 0 && orange[cur - w] && !visited[cur - w]) {
                    visited[cur - w] = true;
                    stack[sp++] = cur - w;
                }
                if (y < h - 1 && orange[cur + w] && !visited[cur + w]) {
                    visited[cur + w] = true;
                    stack[sp++] = cur + w;
                }
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            if (cw * 100 / w > r.maxClusterWPercent) {
                r.maxClusterWPercent = cw * 100 / w;
                r.maxClusterHPercent = ch * 100 / h;
            }
            // 卡片形状过滤：宽矩形、填充率高、避开标题栏与输入栏
            float aspect = (float) cw / Math.max(1, ch);
            float fill = (float) count / (cw * ch);
            boolean valid = cw >= w * 0.32f
                    && ch >= Math.max(12, minCardH)
                    && ch <= Math.max(minCardH + 1, maxCardH)
                    && ch <= h * 0.24f
                    && aspect >= 2.0f && aspect <= 5.0f
                    && fill >= 0.5f
                    && minY >= h * 0.06f
                    && maxY <= h * 0.92f;
            if (!valid) continue;
            r.validClusters++;
            // 选最靠下的合格簇（最新红包通常在最下面）
            if (maxY > bestBottom) {
                bestBottom = maxY;
                int centerX = (int) ((minX + maxX) / 2f / scale);
                int centerY = (int) ((minY + maxY) / 2f / scale);
                r.cardCenterX = centerX;
                r.cardCenterY = centerY;
                int fullW = (int) (cw / scale);
                int fullH = (int) (ch / scale);
                r.cardKey = (centerX / 40) + ":" + (centerY / 40)
                        + ":" + fullW / 40 + "x" + fullH / 40;
            }
        }

        // v2.3 金簇连通域：按钮宽约 18–32% 屏宽、高约 8–15% 屏高、
        // 近圆形（宽高比 0.7–1.4）、填充率≥0.5（“開”字挖洞实测约 0.70）；
        // 奶油色文字行高太小/宽高比不对被排除。选像素最多的簇。
        boolean[] goldVisited = new boolean[w * h];
        int bestGoldCount = 0;
        for (int i = 0; i < w * h; i++) {
            if (!gold[i] || goldVisited[i]) continue;
            int sp = 0;
            stack[sp++] = i;
            goldVisited[i] = true;
            int count = 0;
            int minX = w, maxX = 0, minY = h, maxY = 0;
            while (sp > 0) {
                int cur = stack[--sp];
                count++;
                int x = cur % w;
                int y = cur / w;
                if (x < minX) minX = x;
                if (x > maxX) maxX = x;
                if (y < minY) minY = y;
                if (y > maxY) maxY = y;
                if (x > 0 && gold[cur - 1] && !goldVisited[cur - 1]) {
                    goldVisited[cur - 1] = true;
                    stack[sp++] = cur - 1;
                }
                if (x < w - 1 && gold[cur + 1] && !goldVisited[cur + 1]) {
                    goldVisited[cur + 1] = true;
                    stack[sp++] = cur + 1;
                }
                if (y > 0 && gold[cur - w] && !goldVisited[cur - w]) {
                    goldVisited[cur - w] = true;
                    stack[sp++] = cur - w;
                }
                if (y < h - 1 && gold[cur + w] && !goldVisited[cur + w]) {
                    goldVisited[cur + w] = true;
                    stack[sp++] = cur + w;
                }
            }
            int cw = maxX - minX + 1;
            int ch = maxY - minY + 1;
            float aspect = (float) cw / Math.max(1, ch);
            float fill = (float) count / (cw * ch);
            boolean valid = cw >= w * 0.18f && cw <= w * 0.32f
                    && ch >= h * 0.08f && ch <= h * 0.15f
                    && aspect >= 0.7f && aspect <= 1.4f
                    && fill >= 0.5f;
            if (!valid || count <= bestGoldCount) continue;
            bestGoldCount = count;
            r.goldCenterX = (int) ((minX + maxX) / 2f / scale);
            r.goldCenterY = (int) ((minY + maxY) / 2f / scale);
            r.goldXPermille = r.goldCenterX * 1000 / srcW;
            r.goldYPermille = r.goldCenterY * 1000 / srcH;
            r.goldWPercent = cw * 100 / w;
        }
        return r;
    }


    private void tap(float x, float y) {
        // 点卡片手势时长压到最短可用：极速 50ms / 稳妥 60ms
        tap(x, y, fast() ? 50 : 60);
    }

    private void tap(float x, float y, long durationMs) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, durationMs))
                .build();
        dispatchGesture(gesture, null, null);
    }
}
