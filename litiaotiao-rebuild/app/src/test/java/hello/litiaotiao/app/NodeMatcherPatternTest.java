package hello.litiaotiao.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 文本表达式匹配的纯逻辑测试。
 *
 * <p>覆盖规则 DSL 里的四种写法：{@code =} 精确、{@code +} 前缀、{@code -} 后缀、其余子串，
 * 以及「带前缀但与节点文本不符时会退回子串比较」这一原版行为。
 */
public class NodeMatcherPatternTest {

    @Test
    public void 等号表示精确相等() {
        assertTrue(NodeMatcher.matchesTextPattern("跳过", "=跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("跳过广告", "=跳过"));
    }

    @Test
    public void 加号表示前缀() {
        assertTrue(NodeMatcher.matchesTextPattern("跳过广告 5s", "+跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("立即跳过", "+跳过"));
    }

    @Test
    public void 减号表示后缀() {
        assertTrue(NodeMatcher.matchesTextPattern("点击跳过", "-跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("跳过广告", "-跳过"));
    }

    @Test
    public void 普通文本表示子串() {
        assertTrue(NodeMatcher.matchesTextPattern("5 秒后跳过广告", "跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("关闭广告", "跳过"));
    }

    @Test
    public void 带前缀但未命中时退回子串比较() {
        // 原版对 "=x" / "+x" / "-x" 未命中后仍会走 contains(x)
        assertTrue(NodeMatcher.matchesTextPattern("说明+跳过", "+跳过"));
        assertTrue(NodeMatcher.matchesTextPattern("说明=跳过", "=跳过"));
        assertTrue(NodeMatcher.matchesTextPattern("说明-跳过", "-跳过"));
    }

    @Test
    public void 空文本或空表达式不匹配() {
        assertFalse(NodeMatcher.matchesTextPattern(null, "跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("", "跳过"));
        assertFalse(NodeMatcher.matchesTextPattern("跳过", null));
    }

    @Test
    public void 坐标表达式按边界字符串比较() {
        String bounds = "0,100,1080,300";
        assertTrue(NodeMatcher.matchesBoundsKey(bounds, false, bounds));
        assertTrue(NodeMatcher.matchesBoundsKey(bounds, true, bounds + ",1"));
        assertFalse(NodeMatcher.matchesBoundsKey(bounds, false, bounds + ",1"));
        assertFalse(NodeMatcher.matchesBoundsKey(bounds, true, "0,100,1080,301"));
    }

    @Test
    public void 不含逗号的表达式不当坐标处理() {
        assertFalse(NodeMatcher.matchesBoundsKey("0,100,1080,300", false, "跳过"));
    }
}
