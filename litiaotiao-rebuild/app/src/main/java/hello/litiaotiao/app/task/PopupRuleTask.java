package hello.litiaotiao.app.task;

import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Stack;

import engine.ClickTarget;
import engine.RuleStore;
import hello.litiaotiao.app.NodeMatcher;
import hello.litiaotiao.app.R;

/**
 * 弹窗规则任务：按 popup_rules 里的 id 表达式依次匹配节点，全部命中后点击 action。
 *
 * <p>id 表达式支持文本语法（{@code =} 精确、{@code +} 前缀、{@code -} 后缀、子串、坐标），
 * action 可以是节点文本、{@code GLOBAL_ACTION_BACK} 或 {@code x:..y:..} 坐标点。
 */
public final class PopupRuleTask extends NodeTask {

    private static final String ACTION_BACK = "GLOBAL_ACTION_BACK";
    private static final String COORDINATE_PREFIX = "x:";
    private static final String COORDINATE_SPLIT = "y:";

    /** 本应用配置的全部点击目标 */
    private final List<ClickTarget> clickTargets;

    /** 已完成的点击目标 */
    private final List<ClickTarget> consumedTargets = new ArrayList<>();

    /** 当前目标仍需匹配的 id 表达式 */
    private final List<NodeMatcher<String>> pendingMatchers = new ArrayList<>();

    /** 当前目标的 action 匹配器 */
    private NodeMatcher<String> actionMatcher;

    /** 剩余搜索轮数 */
    private int remainingSearchTimes;

    /** 是否根据命中情况自动追加搜索轮数 */
    private final boolean adjustSearchTimes;

    public PopupRuleTask(hello.litiaotiao.app.LttService service, JSONObject rule) {
        super(service, rule);
        this.clickTargets = RuleStore.getClickTargets(rule, service);
        this.remainingSearchTimes = rule.optInt(service.getString(R.string.search_times_popup), 3);
        this.adjustSearchTimes = rule.optBoolean(service.getString(R.string.adjust_search_times_popup), false);
        this.searchIntervalMillis = Math.max(50,
                rule.optInt(service.getString(R.string.search_interval_popup), 200));
        this.delayMillis = rule.optInt(service.getString(R.string.delay_popup), 0);
        this.clickWay = rule.optInt(service.getString(R.string.click_way_popup), 0);
    }

    @Override
    public AccessibilityNodeInfo postProcess(AccessibilityNodeInfo node) {
        if (node == null || node.isEditable()) {
            return null;
        }
        return node;
    }

    @Override
    public AccessibilityNodeInfo findTargetNode(AccessibilityNodeInfo root) {
        if (root == null || root.getChildCount() == 0 || !isSamePackage(root)) {
            return null;
        }
        List<AccessibilityNodeInfo> matchedNodes = new ArrayList<>();
        Stack<AccessibilityNodeInfo> pending = new Stack<>();
        pending.push(root);
        while (!pending.isEmpty() && !cancelled) {
            AccessibilityNodeInfo node = pending.pop();
            List<NodeMatcher<String>> hit = new ArrayList<>();
            for (NodeMatcher<String> matcher : pendingMatchers) {
                if (matcher.matches(node)) {
                    hit.add(matcher);
                }
            }
            if (!hit.isEmpty()) {
                matchedNodes.add(node);
                pendingMatchers.removeAll(hit);
                if (pendingMatchers.isEmpty()) {
                    for (AccessibilityNodeInfo candidate : matchedNodes) {
                        if (actionMatcher.matches(candidate)) {
                            return candidate;
                        }
                    }
                }
            }
            for (int index = 0; index < node.getChildCount(); index++) {
                AccessibilityNodeInfo child = node.getChild(index);
                if (child != null && child.isVisibleToUser()) {
                    pending.push(child);
                }
            }
        }
        return null;
    }

    /** 准备某一个目标的匹配器并尝试点击；返回本次是否命中 */
    private boolean tryClickTarget(ClickTarget target) {
        boolean backAction = ACTION_BACK.equals(target.action);
        boolean coordinateAction = target.action.startsWith(COORDINATE_PREFIX)
                && target.action.contains(COORDINATE_SPLIT);

        pendingMatchers.clear();
        for (String id : target.idList) {
            pendingMatchers.add(new NodeMatcher<>(id, new NodeMatcher.TextPatternMatcher()));
        }
        if (backAction || coordinateAction) {
            actionMatcher = pendingMatchers.get(0);
        } else {
            actionMatcher = new NodeMatcher<>(target.action, new NodeMatcher.TextPatternMatcher());
            pendingMatchers.add(actionMatcher);
        }

        AccessibilityNodeInfo node = postProcess(findTargetNode(service.getRootInActiveWindow()));
        if (node == null) {
            return false;
        }
        int attempt = nextAttempt(node.hashCode());
        if (attempt == 1 && target.actionTimes > 0) {
            service.showSkipToast();
        }
        if (countHandled(node) < target.actionTimes) {
            Runnable onSuccess = () -> markHandled(node, target);
            if (coordinateAction) {
                clickAtCoordinate(target, node, onSuccess);
            } else {
                clickNode(node, backAction ? CLICK_WAY_BACK : clickWay, delayMillis, new int[]{1}, onSuccess);
            }
        }
        return true;
    }

    /** 直接对坐标做一次手势点击 */
    private void clickAtCoordinate(ClickTarget target, AccessibilityNodeInfo node, Runnable onSuccess) {
        String[] parts = target.action.substring(COORDINATE_PREFIX.length()).split(COORDINATE_SPLIT);
        if (parts.length != 2) {
            return;
        }
        int coordinateX;
        int coordinateY;
        try {
            coordinateX = Integer.parseInt(parts[0]);
            coordinateY = Integer.parseInt(parts[1]);
        } catch (NumberFormatException malformed) {
            return;
        }
        if (coordinateX <= 0 || coordinateY <= 0) {
            return;
        }
        if (delayMillis > 16) {
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        if (service.tapAt(coordinateX, coordinateY)) {
            onSuccess.run();
        }
    }

    @Override
    public void run() {
        while (!cancelled) {
            remainingSearchTimes--;
            boolean anyMatched = false;
            for (ClickTarget target : clickTargets) {
                if (tryClickTarget(target)) {
                    anyMatched = true;
                }
            }
            clickTargets.removeAll(consumedTargets);
            if (clickTargets.isEmpty()) {
                break;
            }
            if (!handledNodeKeys.isEmpty()) {
                int lastKey = handledNodeKeys.get(handledNodeKeys.size() - 1);
                if (!anyMatched && nextAttempt(lastKey + 2000) > 1) {
                    break;
                }
            } else if (remainingSearchTimes <= 0 && (!adjustSearchTimes || !anyMatched)) {
                break;
            }
            if (Thread.currentThread().isInterrupted()) {
                break;
            }
            pause(searchIntervalMillis);
        }
        service.removeTask(this);
    }

    /** 记录一次点击；达到目标次数后把该目标标记为已完成 */
    private void markHandled(AccessibilityNodeInfo node, ClickTarget target) {
        handledNodeKeys.add(node.hashCode());
        if (countHandled(node) == target.actionTimes) {
            consumedTargets.add(target);
        }
    }

    private long countHandled(AccessibilityNodeInfo node) {
        int hash = node.hashCode();
        return handledNodeKeys.stream().filter(key -> key == hash).count();
    }

    private void pause(int millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private boolean isSamePackage(AccessibilityNodeInfo node) {
        CharSequence packageName = node.getPackageName();
        return packageName != null && packageName.toString().equals(this.packageName);
    }

    @Override
    public String toString() {
        return "PopupRuleTask{targets=" + clickTargets + ", packageName='" + packageName + '\'' + '}';
    }
}
