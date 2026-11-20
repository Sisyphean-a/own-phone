package hello.litiaotiao.app.task;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import engine.RuleStore;
import hello.litiaotiao.app.LttService;
import hello.litiaotiao.app.R;

/**
 * 无障碍任务基类：从规则 JSON 解析出全部执行参数，并负责「找节点 → 点击 → 记录」的循环。
 *
 * <p>子类只需实现「从哪里找目标节点」与「找到后怎么过滤」两件事。
 */
public abstract class NodeTask implements Runnable {

    /** 点击方式：直接点击节点 */
    public static final int CLICK_WAY_NODE = 0;
    /** 点击方式：手势点击节点中心 */
    public static final int CLICK_WAY_GESTURE = 1;
    /** 点击方式：全局返回 */
    public static final int CLICK_WAY_BACK = 2;

    /** 单次点击后等待的上限，小于该值不再 sleep */
    private static final int MIN_DELAY_TO_SLEEP = 16;

    /** 默认点击掩码：常规 / 圆形倒计时 */
    private static final int[] DEFAULT_PATTERN = {1, 1, 0, 1, 0, 0};
    private static final int[] FALLBACK_PATTERN = {1, 0, 1, 0, 0};

    protected final LttService service;

    /** 规则所属包名 */
    public final String packageName;

    /** 每次点击前的等待毫秒数 */
    public int delayMillis;

    /** 任务整体超时毫秒数 */
    public int timeoutMillis;

    /** 点击方式，见 CLICK_WAY_* */
    public int clickWay;

    /** 找不到节点时的最大重试次数 */
    public int maxTryCount;

    /** 同一节点最多点击次数 */
    public int maxClickTimes;

    /** 文本参与匹配的最大长度 */
    public int maxTextLength;

    /** 描述参与匹配的最大长度 */
    public int maxDescriptionLength;

    /** 是否过滤掉默认不可见节点 */
    public boolean filterInvisibleNodes;

    /** 是否套用子类的二次过滤 */
    public boolean filterDefault;

    /** 两次扫描之间的间隔毫秒数 */
    public int searchIntervalMillis;

    /** 已点击过的节点 hashCode 与窗口 id */
    public final ArrayList<Integer> handledNodeKeys = new ArrayList<>();

    /** 每个节点已尝试次数 */
    private final HashMap<Integer, int[]> attemptCounters = new HashMap<>();

    /** 点击节流掩码，来自规则的 clicks 配置 */
    private final int[] clickPattern;

    /** 任务是否已被取消 */
    public boolean cancelled;

    /** 触发该任务的事件时间 */
    public long eventTime = 0;

    protected NodeTask(LttService service, JSONObject rule) {
        this.service = service;
        this.packageName = rule != null ? rule.optString("pkg", "whatever.is.ok") : "whatever.is.ok";
        this.delayMillis = rule == null ? 0 : rule.optInt(service.getString(R.string.delay), 0);

        int timeout = 8000;
        if (rule != null) {
            timeout = rule.optInt(service.getString(R.string.timeout), 8000);
            if (timeout < 1000) {
                timeout = 1000;
            }
        }
        this.timeoutMillis = timeout;

        int interval = 199;
        if (rule != null) {
            interval = rule.optInt(service.getString(R.string.search_interval), 199);
            if (interval < 20) {
                interval = 20;
            }
        }
        this.searchIntervalMillis = interval;

        this.clickWay = RuleStore.getClickWay(rule, service);
        this.maxTryCount = rule != null ? rule.optInt(service.getString(R.string.try_times), 2) : 2;
        this.maxClickTimes = rule != null
                ? rule.optInt(service.getString(R.string.click_times), Integer.MAX_VALUE)
                : Integer.MAX_VALUE;
        this.filterDefault = rule == null || rule.optBoolean(service.getString(R.string.filter_default), true);
        this.clickPattern = parseClickPattern(rule);
        this.maxTextLength = rule != null ? rule.optInt(service.getString(R.string.max_text_length), 8) : 8;
        this.maxDescriptionLength = rule != null
                ? rule.optInt(service.getString(R.string.max_desc_length), 32) : 32;
        this.filterInvisibleNodes = rule != null
                && rule.optBoolean(service.getString(R.string.filter_invisible_nodes), false);
    }

    private int[] parseClickPattern(JSONObject rule) {
        if (rule == null) {
            return null;
        }
        try {
            JSONArray clicks = rule.getJSONArray(service.getString(R.string.clicks));
            if (clicks.length() <= 0) {
                return null;
            }
            int[] pattern = new int[clicks.length()];
            for (int index = 0; index < clicks.length(); index++) {
                pattern[index] = clicks.getInt(index);
            }
            return pattern;
        } catch (Exception ignored) {
            return null;
        }
    }

    /** 从根节点里找出目标节点 */
    public abstract AccessibilityNodeInfo findTargetNode(AccessibilityNodeInfo root);

    /** 找到节点后的二次过滤，返回 null 表示放弃 */
    public abstract AccessibilityNodeInfo postProcess(AccessibilityNodeInfo node);

    /** 统计某个节点的第几次尝试，首次返回 1 */
    public int nextAttempt(int key) {
        int[] counter = attemptCounters.get(key);
        if (counter == null) {
            attemptCounters.put(key, new int[]{1});
            counter = attemptCounters.get(key);
        } else {
            counter[0] = counter[0] + 1;
        }
        return counter[0];
    }

    /**
     * 按点击方式执行一次点击。
     *
     * @param node      目标节点
     * @param mode      点击方式
     * @param delay     点击前等待毫秒
     * @param pattern   点击节流掩码
     * @param onSuccess 点击成功后的收尾动作
     */
    public void clickNode(AccessibilityNodeInfo node, int mode, int delay, int[] pattern, Runnable onSuccess) {
        int seedKey = node.hashCode() + 1000;
        ClickPattern throttle = new ClickPattern(pattern, nextAttempt(seedKey));

        if (mode == CLICK_WAY_NODE) {
            if (!throttle.allow(0)) {
                return;
            }
            AccessibilityNodeInfo target = service.findClickableTarget(node);
            if (target == null) {
                return;
            }
            sleepBeforeClick(delay);
            if (!service.performClick(target)) {
                return;
            }
            onSuccess.run();
            return;
        }

        if (mode == CLICK_WAY_GESTURE) {
            if (!throttle.allow(1)) {
                return;
            }
        } else if (mode != CLICK_WAY_BACK) {
            // 坐标手势模式：优先点可点击祖先，失败则按坐标补一次
            AccessibilityNodeInfo target = service.findClickableTarget(node);
            if (target != null) {
                if (!throttle.allow(0)) {
                    return;
                }
                sleepBeforeClick(delay);
                if (!service.performClick(target)) {
                    if (nextAttempt(seedKey + 100) == 1) {
                        return;
                    }
                    Rect bounds = RuleStore.getBoundsInScreen(node);
                    if (!service.tapAt(bounds.centerX(), (bounds.centerY() + bounds.bottom) >> 1)) {
                        return;
                    }
                }
            } else if (!throttle.allow(1)) {
                return;
            }
            clickByGesture(node, delay, throttle, onSuccess);
            return;
        }

        if (mode == CLICK_WAY_BACK) {
            if (nextAttempt(seedKey) % 4 != 1) {
                return;
            }
            sleepBeforeClick(delay);
            if (!service.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)) {
                return;
            }
        }

        if (!node.isVisibleToUser()) {
            return;
        }
        sleepBeforeClick(delay);
        Rect bounds = RuleStore.getBoundsInScreen(node);
        if (service.tapAt(bounds.centerX(), (bounds.centerY() + bounds.bottom) >> 1)) {
            onSuccess.run();
        }
    }

    private void clickByGesture(AccessibilityNodeInfo node, int delay, ClickPattern throttle, Runnable onSuccess) {
        if (!node.isVisibleToUser()) {
            return;
        }
        sleepBeforeClick(delay);
        Rect bounds = RuleStore.getBoundsInScreen(node);
        if (service.tapAt(bounds.centerX(), (bounds.centerY() + bounds.bottom) >> 1)) {
            onSuccess.run();
        }
    }

    private void sleepBeforeClick(int delay) {
        if (delay <= MIN_DELAY_TO_SLEEP) {
            return;
        }
        try {
            Thread.sleep(delay);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        long startTime = SystemClock.uptimeMillis();
        while (!cancelled) {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            AccessibilityNodeInfo target = findTargetNode(root);
            if (filterDefault) {
                target = postProcess(target);
            }
            if (target != null) {
                if (nextAttempt(target.hashCode()) == 1) {
                    service.showSkipToast();
                }
                if (countHandled(target) < maxClickTimes) {
                    AccessibilityNodeInfo node = target;
                    clickNode(node, clickWay, delayMillis, clickPattern, () -> markHandled(node));
                }
            } else if (!handledNodeKeys.isEmpty()) {
                int rootKey = root == null ? 0 : nextAttempt(root.getWindowId());
                if (rootKey > maxTryCount) {
                    cancelled = true;
                }
            }
            if (isTimedOut(startTime)) {
                return;
            }
            if (!cancelled) {
                sleepBeforeClick(searchIntervalMillis);
            }
        }
    }

    private boolean isTimedOut(long startTime) {
        return (timeoutMillis > 0 && SystemClock.uptimeMillis() - startTime > timeoutMillis)
                || Thread.currentThread().isInterrupted();
    }

    /** 记录已处理节点，避免重复点击 */
    private void markHandled(AccessibilityNodeInfo node) {
        handledNodeKeys.add(node.hashCode());
        handledNodeKeys.add(node.getWindowId());
    }

    private long countHandled(AccessibilityNodeInfo node) {
        int hash = node.hashCode();
        List<Integer> keys = handledNodeKeys;
        return keys.stream().filter(key -> key == hash).count();
    }

    /** 按节点 hashCode 派生的种子在掩码里取位，决定本次是否允许点击 */
    private static final class ClickPattern {

        /** 规则里配置的掩码，未配置时为 null */
        private final int[] configured;
        private final int seed;

        ClickPattern(int[] configured, int seed) {
            this.configured = configured;
            this.seed = seed;
        }

        boolean allow(int mode) {
            int[] source = configured != null
                    ? configured
                    : (mode == 0 ? DEFAULT_PATTERN : FALLBACK_PATTERN);
            return source[(seed - 1) % source.length] == 1;
        }
    }
}
