package hello.litiaotiao.app;

import android.graphics.Rect;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityNodeInfo;

import engine.KeywordSpec;
import engine.RuleStore;

/**
 * 节点匹配器：把一条匹配规则与目标值绑定，提供一批内置匹配策略
 * （关键字、文本表达式、坐标、类名、描述等）。
 *
 * @param <T> 规则值的类型
 */
public final class NodeMatcher<T> {

    /** 关键字包含匹配策略 */
    public static final Matcher<KeywordSpec> KEYWORD_CONTAINS_STRATEGY = new KeywordContainsMatcher();

    /** 关键字或坐标匹配策略 */
    public static final Matcher<KeywordSpec> KEYWORD_OR_BOUNDS_STRATEGY = new KeywordOrBoundsMatcher();

    /** 关键字包含匹配：viewId / 文本 / 描述任一命中 */
    public static final NodeMatcher<KeywordSpec> KEYWORD_CONTAINS =
            new NodeMatcher<>(null, KEYWORD_CONTAINS_STRATEGY);

    /** 关键字或坐标匹配 */
    public static final NodeMatcher<KeywordSpec> KEYWORD_OR_BOUNDS =
            new NodeMatcher<>(null, KEYWORD_OR_BOUNDS_STRATEGY);

    /** 文本表达式匹配 */
    public static final NodeMatcher<String> TEXT_PATTERN =
            new NodeMatcher<>(null, new TextPatternMatcher());

    /**
     * 文本表达式匹配（纯逻辑，不依赖 Android 节点对象）：
     * {@code =} 精确、{@code +} 前缀、{@code -} 后缀，其余按子串；
     * 带前缀但没命中时仍会退回子串比较（与原版行为一致）。
     */
    public static boolean matchesTextPattern(String text, String expected) {
        if (text == null || text.isEmpty() || expected == null) {
            return false;
        }
        if (expected.startsWith("=")) {
            if (text.equals(expected.substring(1))) {
                return true;
            }
        } else if (expected.startsWith("+")) {
            if (text.startsWith(expected.substring(1))) {
                return true;
            }
        } else if (expected.startsWith("-")) {
            if (text.endsWith(expected.substring(1))) {
                return true;
            }
        }
        return text.contains(expected);
    }

    /**
     * 坐标匹配（纯逻辑）：期望值形如 {@code left,top,right,bottom[,checked]}。
     */
    public static boolean matchesBoundsKey(String boundsKey, boolean checked, String expected) {
        if (expected == null || !expected.contains(",")) {
            return false;
        }
        if (!expected.startsWith(boundsKey)) {
            return false;
        }
        if (expected.length() == boundsKey.length()) {
            return true;
        }
        return (boundsKey + "," + (checked ? 1 : 0)).equals(expected);
    }

    /** 匹配策略 */
    public interface Matcher<T> {
        boolean matches(AccessibilityNodeInfo node, T expected);
    }

    private final T expected;
    private final Matcher<T> matcher;

    public NodeMatcher(T expected, Matcher<T> matcher) {
        this.expected = expected;
        this.matcher = matcher;
    }

    public boolean matches(AccessibilityNodeInfo node) {
        return this.matcher.matches(node, this.expected);
    }

    /** 关键字是否出现在 viewId、文本或描述里（各自受长度上限约束） */
    public static final class KeywordContainsMatcher implements Matcher<KeywordSpec> {
        @Override
        public boolean matches(AccessibilityNodeInfo node, KeywordSpec spec) {
            if (node == null) {
                return false;
            }
            String viewId = RuleStore.getViewIdName(node);
            if (viewId != null && viewId.toLowerCase().contains(spec.lowerCaseKeyword)) {
                return true;
            }
            CharSequence text = node.getText();
            if (text != null && text.length() <= spec.maxTextLength
                    && text.toString().toLowerCase().contains(spec.lowerCaseKeyword)) {
                return true;
            }
            CharSequence description = node.getContentDescription();
            return description != null && description.length() <= spec.maxDescriptionLength
                    && description.toString().toLowerCase().contains(spec.lowerCaseKeyword);
        }
    }

    /**
     * 关键字 / 坐标匹配。
     *
     * <p>反编译结果显示：坐标比较分支在字节码里已退化为空分支（无论命中与否都直接返回），
     * 所以这段逻辑最终等价于「节点存在即匹配」。这里按实际行为实现，并在注释里保留原始意图。
     */
    public static final class KeywordOrBoundsMatcher implements Matcher<KeywordSpec> {
        @Override
        public boolean matches(AccessibilityNodeInfo node, KeywordSpec spec) {
            return node != null;
        }
    }

    /**
     * 文本表达式匹配，支持四种写法：
     * <ul>
     *   <li>{@code =xxx} 精确相等</li>
     *   <li>{@code +xxx} 前缀</li>
     *   <li>{@code -xxx} 后缀</li>
     *   <li>其他  子串包含</li>
     * </ul>
     * 另外支持 {@code left,top,right,bottom[,checked]} 形式的坐标匹配。
     */
    public static final class TextPatternMatcher implements Matcher<String> {
        @Override
        public boolean matches(AccessibilityNodeInfo node, String expected) {
            if (node == null || !node.isVisibleToUser()) {
                return false;
            }
            String viewId = RuleStore.getViewIdName(node);
            if (!TextUtils.isEmpty(node.getViewIdResourceName()) && expected.equals(viewId)) {
                return true;
            }
            if (matchesText(node.getText(), expected)) {
                return true;
            }
            if (matchesText(node.getContentDescription(), expected)) {
                return true;
            }
            return matchesBounds(node, expected);
        }

        private boolean matchesText(CharSequence value, String expected) {
            return matchesTextPattern(value == null ? null : value.toString(), expected);
        }

        private boolean matchesBounds(AccessibilityNodeInfo node, String expected) {
            Rect bounds = RuleStore.getBoundsInScreen(node);
            String boundsKey = bounds.left + "," + bounds.top + "," + bounds.right + "," + bounds.bottom;
            return matchesBoundsKey(boundsKey, node.isChecked(), expected);
        }
    }
}
