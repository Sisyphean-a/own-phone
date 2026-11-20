package hello.litiaotiao.app.task;

import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Stack;

import engine.KeywordSpec;
import engine.RuleStore;
import hello.litiaotiao.app.NodeMatcher;
import hello.litiaotiao.app.R;

/**
 * 关键词任务：按 viewId / 文本 / 描述里的关键词找「跳过」按钮。
 * 这是最常用的一类规则，支持正序/反序遍历与容器节点过滤。
 */
public final class KeywordMatchTask extends NodeTask {

    /** 不参与点击的 viewId 白名单 */
    private final Set<String> nodeWhitelist;

    /** 是否跳过可滚动/列表容器 */
    private final boolean filterCollections;

    /** 是否反向遍历（从后往前，通常用于找最后一个命中的节点） */
    private final boolean reverseTraversal;

    /** 关键词匹配器 */
    private final List<NodeMatcher<KeywordSpec>> keywordMatchers = new ArrayList<>();

    public KeywordMatchTask(hello.litiaotiao.app.LttService service, JSONObject rule) {
        super(service, rule);
        this.nodeWhitelist = RuleStore.getNodeWhitelist(rule, service);
        this.filterCollections = rule.optBoolean(service.getString(R.string.filter_collection_nodes), true);
        this.reverseTraversal = rule.optBoolean(service.getString(R.string.reverse_traversal), false);

        boolean userCheck = readUserCheck(rule);
        Set<String> keywords = collectKeywords(rule);

        NodeMatcher.Matcher<KeywordSpec> matcher = userCheck
                ? NodeMatcher.KEYWORD_OR_BOUNDS_STRATEGY
                : NodeMatcher.KEYWORD_CONTAINS_STRATEGY;
        for (String keyword : keywords) {
            this.keywordMatchers.add(new NodeMatcher<>(
                    new KeywordSpec(this.maxTextLength, this.maxDescriptionLength, keyword), matcher));
        }
        if (this.keywordMatchers.isEmpty()) {
            this.cancelled = true;
        }
    }

    /** is_user_check 决定用严格的坐标匹配还是宽松的关键字匹配 */
    private boolean readUserCheck(JSONObject rule) {
        try {
            return rule.getBoolean(service.getString(R.string.is_user_check));
        } catch (Exception ignored) {
            return rule.has(service.getString(R.string.keywords));
        }
    }

    /** 关键词来源：keywords 优先，缺失时退回 keywords_append 加内置词 */
    private Set<String> collectKeywords(JSONObject rule) {
        Set<String> keywords = new HashSet<>();
        if (rule.optBoolean(service.getString(R.string.big_smart_pg), false)) {
            keywords.add("count_down");
            keywords.add("countdown");
        }
        try {
            JSONArray configured = rule.getJSONArray(service.getString(R.string.keywords));
            for (int index = 0; index < configured.length(); index++) {
                keywords.add(configured.getString(index));
            }
        } catch (Exception noKeywords) {
            try {
                JSONArray appended = rule.getJSONArray(service.getString(R.string.keywords_append));
                for (int index = 0; index < appended.length(); index++) {
                    keywords.add(appended.getString(index));
                }
            } catch (Exception ignored) {
                // 没有追加关键词
            }
            keywords.add("跳过");
            keywords.add("skip");
            if (!RuleStore.isChineseLocale()) {
                keywords.add("跳過");
            }
        }
        return keywords;
    }

    @Override
    public AccessibilityNodeInfo postProcess(AccessibilityNodeInfo node) {
        if (node == null || node.isEditable() || node.isCheckable() || service.isWideNode(node)) {
            return null;
        }
        return node;
    }

    @Override
    public AccessibilityNodeInfo findTargetNode(AccessibilityNodeInfo root) {
        if (root == null || root.getChildCount() == 0 || !isSamePackage(root)) {
            return null;
        }
        Stack<AccessibilityNodeInfo> pending = new Stack<>();
        pending.push(root);
        AccessibilityNodeInfo matched = null;
        while (!pending.isEmpty()) {
            if (cancelled) {
                return null;
            }
            AccessibilityNodeInfo node = pending.pop();
            String viewId = RuleStore.getViewIdName(node);
            boolean whitelisted = viewId != null && nodeWhitelist.contains(viewId);
            if (!whitelisted && matchesAnyKeyword(node)) {
                if (node.getChildCount() == 0) {
                    return node;
                }
                pending.clear();
                matched = node;
            }
            pushChildren(node, pending);
        }
        return matched;
    }

    private boolean matchesAnyKeyword(AccessibilityNodeInfo node) {
        for (NodeMatcher<KeywordSpec> matcher : keywordMatchers) {
            if (matcher.matches(node)) {
                return true;
            }
        }
        return false;
    }

    private void pushChildren(AccessibilityNodeInfo node, Stack<AccessibilityNodeInfo> pending) {
        List<AccessibilityNodeInfo> children = new ArrayList<>();
        for (int index = 0; index < node.getChildCount(); index++) {
            AccessibilityNodeInfo child = node.getChild(index);
            if (child == null) {
                continue;
            }
            if (filterCollections && (child.isScrollable() || child.getCollectionInfo() != null)) {
                continue;
            }
            if (filterInvisibleNodes && !child.isVisibleToUser()) {
                continue;
            }
            if (reverseTraversal) {
                children.add(child);
            } else {
                children.add(0, child);
            }
        }
        pending.addAll(children);
    }

    private boolean isSamePackage(AccessibilityNodeInfo node) {
        CharSequence packageName = node.getPackageName();
        return packageName != null && packageName.toString().equals(this.packageName);
    }

    @Override
    public String toString() {
        return "KeywordMatchTask{nodeWhitelist=" + nodeWhitelist
                + ", filterCollections=" + filterCollections
                + ", reverseTraversal=" + reverseTraversal
                + ", keywords=" + keywordMatchers
                + ", cancelled=" + cancelled
                + ", packageName='" + packageName + '\''
                + ", delay=" + delayMillis
                + ", timeout=" + timeoutMillis
                + ", interval=" + searchIntervalMillis
                + ", clickWay=" + clickWay + '}';
    }
}
