package hello.litiaotiao.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.text.TextUtils;
import android.util.Size;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.core.app.NotificationManagerCompat;

import com.tencent.mmkv.MMKV;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import engine.RuleStore;
import hello.litiaotiao.app.task.KeywordMatchTask;
import hello.litiaotiao.app.task.NodeTask;
import hello.litiaotiao.app.task.PopupRuleTask;
import hello.litiaotiao.app.task.TextMatchTask;
import hello.litiaotiao.app.task.WeChatAdTask;
import hello.litiaotiao.app.task.WindowLayoutTask;

/**
 * 无障碍服务：接收窗口事件、按应用规则派发任务、执行点击与手势，并维护前台服务通知。
 */
public class LttService extends AccessibilityService {

    /** 应用级配置库 */
    private static final String MMKV_ID_APP_RULES = "litiaotiao.mmkv.me";

    /** 前台服务通知渠道 */
    private static final String CHANNEL_FOREGROUND = "ltt.foreground.channel";

    /** 前台服务通知 id */
    private static final int NOTIFICATION_ID_FOREGROUND = 2022;

    /** 视为「整屏广告」的节点宽高占比 */
    private static final float FULL_SCREEN_RATIO = 0.8f;

    /** 视为「过宽节点」的节点宽度占比 */
    private static final float WIDE_NODE_RATIO = 0.6f;

    /** 单次点击的最小等待，小于该值不 sleep */
    private static final int MIN_DELAY_TO_SLEEP = 16;

    /** 息屏后用来强制下次重新触发的占位包名 */
    private static final String PLACEHOLDER_PACKAGE = "ltt.whatever.pkg";

    /** 当前实例 */
    public static LttService instance;

    /** 任务类型位标记：关键字任务 */
    private static final int TASK_TYPE_KEYWORD = 1;

    /** 任务类型位标记：文本任务 */
    private static final int TASK_TYPE_TEXT = 2;

    /** 无障碍服务开启时注册的息屏广播 */
    private final BroadcastReceiver screenOffReceiver = new ScreenOffReceiver();

    /** 通知权限是否可用 */
    public boolean notificationsEnabled;

    /** 当前正在处理的应用包名 */
    public String currentPackage;

    /** 不参与自动化的包（桌面等） */
    private final Set<String> excludedPackages = new HashSet<>();

    /** 正在运行的任务 */
    private final List<NodeTask> activeTasks = new ArrayList<>();

    /** 任务线程池：只保留最新任务，避免事件风暴时堆积 */
    private final ThreadPoolExecutor taskExecutor = new ThreadPoolExecutor(
            4, 4, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(8),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    public LttService() {
        instance = this;
    }

    // ------------------------------------------------------------------ 事件入口

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || !isMasterSwitchOn()) {
            return;
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            handleViewClicked(event);
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) {
            return;
        }
        String packageName = root.getPackageName().toString();
        JSONObject rule = RuleStore.getRule(packageName);
        if (!RuleStore.isSkipEnabled(rule, this)) {
            return;
        }
        if (!TextUtils.equals(currentPackage, packageName)) {
            onPackageChanged(packageName, rule, event);
        }
        startPopupTaskIfNeeded(rule);
    }

    /** 点击事件只需清理已经跑完的任务，避免同包重复触发 */
    private void handleViewClicked(AccessibilityEvent event) {
        CharSequence packageName = event.getPackageName();
        if (RuleStore.getRule(String.valueOf(packageName))
                .optBoolean(getString(R.string.ignore_view_clicked), false)) {
            return;
        }
        int windowId = event.getWindowId();
        long eventTime = event.getEventTime();
        for (int index = activeTasks.size() - 1; index >= 0; index--) {
            NodeTask task = activeTasks.get(index);
            if (!TextUtils.equals(task.packageName, packageName)) {
                continue;
            }
            long startedAt = task.eventTime;
            boolean stale = startedAt > 0 && eventTime > 0 && eventTime - startedAt >= 300;
            if (stale && !task.handledNodeKeys.contains(windowId)) {
                task.cancelled = true;
                activeTasks.remove(index);
            }
        }
    }

    /** 切到新应用：取消旧任务，再按 task_type 位标记创建新任务 */
    private void onPackageChanged(String packageName, JSONObject rule, AccessibilityEvent event) {
        currentPackage = packageName;
        for (NodeTask task : new ArrayList<>(activeTasks)) {
            task.cancelled = true;
            activeTasks.remove(task);
        }
        if (excludedPackages.contains(packageName)) {
            return;
        }
        int taskType = rule.optInt(getString(R.string.task_type), TASK_TYPE_KEYWORD);
        if ((taskType & TASK_TYPE_KEYWORD) == TASK_TYPE_KEYWORD) {
            submit(new KeywordMatchTask(this, rule), event);
        }
        if ((taskType & TASK_TYPE_TEXT) == TASK_TYPE_TEXT) {
            submit(new TextMatchTask(this, rule), event);
        }
        for (List<int[]> layoutPath : parseLayoutPaths(rule)) {
            submit(new WindowLayoutTask(this, rule, layoutPath), event);
        }
    }

    /** 解析 DOCC：每条是一个「布局指纹」路径 */
    private List<List<int[]>> parseLayoutPaths(JSONObject rule) {
        List<List<int[]>> paths = new ArrayList<>();
        try {
            JSONArray groups = rule.getJSONArray(getString(R.string.layout_paths));
            for (int groupIndex = 0; groupIndex < groups.length(); groupIndex++) {
                JSONArray steps = groups.getJSONArray(groupIndex);
                List<int[]> path = new ArrayList<>();
                for (int stepIndex = 0; stepIndex < steps.length(); stepIndex++) {
                    String[] pair = steps.getString(stepIndex).split("&");
                    path.add(new int[]{Integer.parseInt(pair[0]), Integer.parseInt(pair[1])});
                }
                paths.add(path);
            }
        } catch (Exception ignored) {
            // 没有配置布局指纹
        }
        return paths;
    }

    /** 弹窗规则任务：同一时间只跑一个 */
    private void startPopupTaskIfNeeded(JSONObject rule) {
        if (hasTaskOfType(PopupRuleTask.class)) {
            return;
        }
        if (RuleStore.getClickTargets(rule, this).isEmpty()) {
            return;
        }
        submit(new PopupRuleTask(this, rule), null);
    }

    private void submit(NodeTask task, AccessibilityEvent event) {
        task.eventTime = event == null ? 0 : event.getEventTime();
        taskExecutor.execute(task);
        activeTasks.add(task);
    }

    private boolean hasTaskOfType(Class<? extends NodeTask> type) {
        for (NodeTask task : activeTasks) {
            if (type.isInstance(task)) {
                return true;
            }
        }
        return false;
    }

    // --------------------------------------------------------------- 生命周期

    @Override
    public void onCreate() {
        super.onCreate();
        registerReceiver(screenOffReceiver, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        this.notificationsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled();
        if (RuleStore.getUserMmkv().getBoolean(getString(R.string.foreground_service), false)) {
            showForegroundNotification();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        unregisterReceiver(screenOffReceiver);
        taskExecutor.shutdownNow();
        stopForeground(true);
        instance = null;
    }

    @Override
    public void onInterrupt() {
        // 服务被系统中断时不做额外处理
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        startUsagePolling();
        AccessibilityServiceInfo serviceInfo = getServiceInfo();
        if (serviceInfo != null) {
            boolean spokenFeedback = RuleStore.getUserMmkv().getBoolean(getString(R.string.volume_mode), false);
            serviceInfo.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
            serviceInfo.feedbackType = spokenFeedback
                    ? AccessibilityServiceInfo.FEEDBACK_GENERIC
                    : AccessibilityServiceInfo.FEEDBACK_SPOKEN;
            serviceInfo.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
                    | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            serviceInfo.notificationTimeout = 1L;
            setServiceInfo(serviceInfo);
        }
        taskExecutor.execute(this::excludeLauncherPackages);
        MMKV.mmkvWithID(MMKV_ID_APP_RULES).encode(getString(R.string.was_on_service_connected), true);
        addKeepAliveWindow();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        return super.onUnbind(intent);
    }

    /** 桌面、广告服务等包不参与自动化 */
    private void excludeLauncherPackages() {
        excludedPackages.addAll(RuleStore.getLauncherPackages(this));
    }

    /** 挂一个 1×1 的透明窗口，降低进程被回收的概率 */
    private void addKeepAliveWindow() {
        WindowManager windowManager = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        WindowManager.LayoutParams params = new WindowManager.LayoutParams();
        params.format = android.graphics.PixelFormat.TRANSLUCENT;
        params.width = 1;
        params.height = 1;
        params.gravity = android.view.Gravity.BOTTOM | android.view.Gravity.START;
        params.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        windowManager.addView(new View(this), params);
    }

    // ------------------------------------------------------------ 对外能力

    /** 供任务类访问当前任务列表 */
    public List<NodeTask> getActiveTasks() {
        return activeTasks;
    }

    /** 任务结束时把自己从列表里摘掉 */
    public void removeTask(NodeTask task) {
        activeTasks.remove(task);
    }

    private boolean isMasterSwitchOn() {
        return RuleStore.getUserMmkv().getBoolean(getString(R.string.is_main_switch_on), true);
    }

    /** 使用情况轮询间隔：微信在前台时加密，其余场景放慢，兼顾响应速度与耗电 */
    private static final long USAGE_POLL_FAST_MS = 400L;

    /** 微信不在前台时的轮询间隔 */
    private static final long USAGE_POLL_SLOW_MS = 1200L;

    /** 命中小程序后短时间内的极速轮询间隔 */
    private static final long USAGE_POLL_BURST_MS = 150L;

    /** 极速轮询持续时间：覆盖小程序启动与广告渲染 */
    private static final long USAGE_POLL_BURST_DURATION_MS = 2500L;

    /** 使用情况轮询调度器 */
    private final android.os.Handler usagePollHandler =
            new android.os.Handler(android.os.Looper.getMainLooper());

    /** 上一次查询到的前台是否微信，用于决定轮询间隔 */
    private boolean wechatForeground;

    /** 极速轮询的截止时间点（uptime） */
    private long burstUntil;

    /** 已处理的小程序前台事件时间戳，避免同一条事件被反复触发 */
    private long lastAppBrandEventTime;

    /** 下一次轮询间隔：极速期内 150ms，微信前台 400ms，其余 1200ms */
    private long nextUsageInterval() {
        if (android.os.SystemClock.uptimeMillis() < burstUntil) {
            return USAGE_POLL_BURST_MS;
        }
        return wechatForeground ? USAGE_POLL_FAST_MS : USAGE_POLL_SLOW_MS;
    }

    /** 启动使用情况轮询：仅在亮屏、总开关与小程序广告开关都开启时才查询 */
    private void startUsagePolling() {
        usagePollHandler.postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    pollAppBrandActivity();
                } catch (Throwable ignored) {
                    // 使用记录不可用时静默跳过，不影响其它功能
                }
                usagePollHandler.postDelayed(this, nextUsageInterval());
            }
        }, USAGE_POLL_SLOW_MS);
    }

    /** 查询最近的前台页面，命中微信小程序则启动截图识别 */
    private void pollAppBrandActivity() {
        if (!isMasterSwitchOn()
                || !RuleStore.getUserMmkv().getBoolean(getString(R.string.skip_wechat_app_ad), true)) {
            return;
        }
        android.os.PowerManager powerManager = getSystemService(android.os.PowerManager.class);
        if (powerManager != null && !powerManager.isInteractive()) {
            return;
        }
        android.app.usage.UsageStatsManager usageStats =
                getSystemService(android.app.usage.UsageStatsManager.class);
        if (usageStats == null) {
            return;
        }
        long now = System.currentTimeMillis();
        android.app.usage.UsageEvents events =
                usageStats.queryEvents(now - USAGE_POLL_SLOW_MS * 2, now);
        if (events == null) {
            return;
        }
        android.app.usage.UsageEvents.Event item = new android.app.usage.UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(item);
            if (item.getEventType() != android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
                continue;
            }
            if (!TextUtils.equals("com.tencent.mm", item.getPackageName())) {
                wechatForeground = false;
                continue;
            }
            wechatForeground = true;
            if (WeChatAdTask.matches(item.getClassName())) {
                if (item.getTimeStamp() <= lastAppBrandEventTime) {
                    continue;
                }
                lastAppBrandEventTime = item.getTimeStamp();
                android.util.Log.d("LTT_USG", "appbrand=" + item.getClassName());
                burstUntil = android.os.SystemClock.uptimeMillis() + USAGE_POLL_BURST_DURATION_MS;
                WeChatAdTask.start(this);
                return;
            }
        }
    }

    /** 点击节点；节点不可点击时点它最近的可用祖先 */
    public boolean performClick(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo clickable = findClickableAncestor(node);
        return clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    /** 按用户配置弹出「已跳过」提示 */
    public void showSkipToast() {
        MMKV userRules = RuleStore.getUserMmkv();
        boolean hideToast = userRules.getBoolean(getString(R.string.hide_toast), !notificationsEnabled);
        if (hideToast) {
            return;
        }
        RuleStore.showToast(0, this, userRules.getString(getString(R.string.toast_text), ".🌱🌱🌱"));
    }

    /** 节点是否宽到足以判定为整屏广告 */
    public boolean isWideNode(AccessibilityNodeInfo node) {
        int screenWidth = RuleStore.getScreenSize(getApplicationContext()).getWidth();
        return RuleStore.getBoundsInScreen(node).width() > screenWidth * WIDE_NODE_RATIO;
    }

    /** 最近的可用点击祖先 */
    public static AccessibilityNodeInfo findClickableAncestor(AccessibilityNodeInfo node) {
        if (node == null) {
            return null;
        }
        return node.isClickable() ? node : findClickableAncestor(node.getParent());
    }

    /** 节点是否可滚动或是列表容器 */
    public static boolean isScrollableOrCollection(AccessibilityNodeInfo node) {
        if (node == null) {
            return false;
        }
        if (node.isScrollable() || node.getCollectionInfo() != null) {
            return true;
        }
        return isScrollableOrCollection(node.getParent());
    }

    /** 在坐标处做一次极短的手势点击 */
    public boolean tapAt(int x, int y) {
        int safeX = Math.max(x, 0);
        int safeY = Math.max(y, 0);
        GestureDescription.Builder builder = new GestureDescription.Builder();
        Path path = new Path();
        path.moveTo(safeX, safeY);
        builder.addStroke(new GestureDescription.StrokeDescription(path, 0L, 1L));
        return dispatchGesture(builder.build(), null, null);
    }

    /** 找可点击且不是整屏容器的节点 */
    public AccessibilityNodeInfo findClickableTarget(AccessibilityNodeInfo node) {
        if (node == null) {
            return null;
        }
        if (!node.isClickable()) {
            return findClickableTarget(node.getParent());
        }
        Size screen = RuleStore.getScreenSize(getApplicationContext());
        Rect bounds = RuleStore.getBoundsInScreen(node);
        boolean fullScreen = bounds.width() > screen.getWidth() * FULL_SCREEN_RATIO
                && bounds.height() > screen.getHeight() * FULL_SCREEN_RATIO;
        return fullScreen ? null : node;
    }

    /** 展示前台服务通知 */
    public void showForegroundNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.NotificationManager manager =
                    (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null && manager.getNotificationChannel(CHANNEL_FOREGROUND) == null) {
                manager.createNotificationChannel(new android.app.NotificationChannel(
                        CHANNEL_FOREGROUND, "前台服务", android.app.NotificationManager.IMPORTANCE_HIGH));
            }
        }

        String raw = RuleStore.getUserMmkv().getString(
                getString(R.string.foreground_service_message), "派大星，我们一起去抓水母吧~:🐠🐡🦀");
        String title = null;
        String body = null;
        if (raw.contains(":")) {
            String[] parts = raw.split(":");
            if (parts.length >= 2) {
                title = parts[0];
                body = parts[parts.length - 1];
            }
            if (parts.length > 0 && raw.startsWith(":")) {
                body = parts[parts.length - 1];
            }
            if (parts.length > 0 && raw.endsWith(":")) {
                title = parts[parts.length - 1];
            }
        }
        String contentTitle = title != null ? title : raw;
        if (contentTitle != null && contentTitle.length() > 5120) {
            contentTitle = contentTitle.substring(0, 5120);
        }
        String contentText = (body == null || body.isEmpty()) ? null : body;

        android.app.PendingIntent contentIntent = android.app.PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), android.app.PendingIntent.FLAG_IMMUTABLE);
        android.app.Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new android.app.Notification.Builder(this, CHANNEL_FOREGROUND)
                : new android.app.Notification.Builder(this);
        builder.setWhen(System.currentTimeMillis())
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(contentTitle)
                .setContentText(contentText)
                .setContentIntent(contentIntent)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setPriority(android.app.Notification.PRIORITY_LOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setSound(null).setDefaults(0).setLights(0, 0, 0).setVibrate(null);
        }
        startForeground(NOTIFICATION_ID_FOREGROUND, builder.build());
    }

    /** 息屏时把当前包名置成占位值，让下次亮屏重新触发规则 */
    private final class ScreenOffReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) && currentPackage != null) {
                currentPackage = PLACEHOLDER_PACKAGE;
            }
        }
    }
}
