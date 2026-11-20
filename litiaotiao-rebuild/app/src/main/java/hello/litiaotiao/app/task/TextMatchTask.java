package hello.litiaotiao.app.task;

import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import engine.RuleStore;
import hello.litiaotiao.app.NodeMatcher;
import hello.litiaotiao.app.R;

/**
 * 文本任务：按固定文本列表找可点击节点（规则里的 texts_task2）。
 * 以 {@code id:} 开头时按 viewId 查找，否则按文本查找。
 */
public final class TextMatchTask extends NodeTask {

    /** viewId 前缀标记 */
    private static final String VIEW_ID_PREFIX = "id:";

    /** 要查找的文本 / viewId 列表 */
    private final Set<String> targetTexts;

    /** 排除条件：命中即不点击 */
    private final List<NodeMatcher<String>> exclusionMatchers = new ArrayList<>();

    public TextMatchTask(hello.litiaotiao.app.LttService service, JSONObject rule) {
        super(service, rule);
        this.targetTexts = readTargetTexts(rule);
        for (String excluded : RuleStore.getNodeWhitelist(rule, service)) {
            this.exclusionMatchers.add(new NodeMatcher<>(excluded, new NodeMatcher.TextPatternMatcher()));
        }
    }

    private Set<String> readTargetTexts(JSONObject rule) {
        Set<String> texts = new HashSet<>();
        JSONArray configured = rule.optJSONArray(service.getString(R.string.texts_task2));
        if (configured == null) {
            texts.add("跳过");
            texts.add("id:skip");
            return texts;
        }
        for (int index = 0; index < configured.length(); index++) {
            String text = configured.optString(index);
            if (text != null && !text.isEmpty()) {
                texts.add(text);
            }
        }
        return texts;
    }

    @Override
    public AccessibilityNodeInfo postProcess(AccessibilityNodeInfo node) {
        if (node == null || node.isEditable() || node.isCheckable()) {
            return null;
        }
        if (service.isScrollableOrCollection(node)) {
            return null;
        }
        CharSequence text = node.getText();
        boolean textTooLong = text != null && text.length() > maxTextLength;
        if (textTooLong || service.isWideNode(node)) {
            return null;
        }
        return node;
    }

    @Override
    public AccessibilityNodeInfo findTargetNode(AccessibilityNodeInfo root) {
        if (root == null || root.getChildCount() == 0 || !isSamePackage(root)) {
            return null;
        }
        for (String target : targetTexts) {
            AccessibilityNodeInfo found = target.startsWith(VIEW_ID_PREFIX)
                    ? findByViewId(root, target.substring(VIEW_ID_PREFIX.length()))
                    : findByText(root, target);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private AccessibilityNodeInfo findByViewId(AccessibilityNodeInfo root, String viewId) {
        List<AccessibilityNodeInfo> candidates = root.findAccessibilityNodeInfosByViewId(viewId);
        return pickSmallestNotExcluded(candidates);
    }

    private AccessibilityNodeInfo findByText(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> candidates = root.findAccessibilityNodeInfosByText(text);
        return pickSmallestNotExcluded(candidates);
    }

    /**
     * 候选节点可能很多，取面积最小的一个——通常是真正的跳过按钮而不是外层容器。
     * 命中排除条件的节点直接丢弃。
     */
    private AccessibilityNodeInfo pickSmallestNotExcluded(List<AccessibilityNodeInfo> candidates) {
        AccessibilityNodeInfo best = null;
        long bestArea = Long.MAX_VALUE;
        for (AccessibilityNodeInfo candidate : candidates) {
            if (candidate == null || isExcluded(candidate)) {
                continue;
            }
            android.graphics.Rect bounds = RuleStore.getBoundsInScreen(candidate);
            long area = (long) bounds.width() * bounds.height();
            if (area < bestArea) {
                bestArea = area;
                best = candidate;
            }
        }
        return best;
    }

    private boolean isExcluded(AccessibilityNodeInfo node) {
        for (NodeMatcher<String> matcher : exclusionMatchers) {
            if (matcher.matches(node)) {
                return true;
            }
        }
        return false;
    }

    private boolean isSamePackage(AccessibilityNodeInfo node) {
        CharSequence packageName = node.getPackageName();
        return packageName != null && packageName.toString().equals(this.packageName);
    }

    @Override
    public String toString() {
        return "TextMatchTask{texts=" + targetTexts + ", exclusions=" + exclusionMatchers + '}';
    }
}
