package engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;

/**
 * {@code popup_rules} 解析测试：{@code &} 分隔多个候选、{@code times} 缺省为 1、
 * 青少年弹窗规则按开关追加。
 */
public class ClickTargetParseTest {

    private static final String POPUP_RULES_KEY = "popup_rules";
    private static final String YOUNG_POPUP_KEY = "filter_young_popups";

    private static ArrayList<ClickTarget> parse(String ruleJson) throws Exception {
        return RuleStore.getClickTargets(new JSONObject(ruleJson), POPUP_RULES_KEY, YOUNG_POPUP_KEY);
    }

    @Test
    public void 解析单条规则且次数缺省为一() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过\",\"action\":\"我知道了\"}]}");
        assertEquals(1, targets.size());
        ClickTarget target = targets.get(0);
        assertEquals(1, target.idList.size());
        assertEquals("跳过", target.idList.get(0));
        assertEquals("我知道了", target.action);
        assertEquals(1, target.actionTimes);
    }

    @Test
    public void and符号分隔多个候选文本() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过&关闭&skip\",\"action\":\"跳过\"}]}");
        assertEquals(3, targets.get(0).idList.size());
        assertEquals("关闭", targets.get(0).idList.get(1));
    }

    @Test
    public void times字段生效() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过\",\"action\":\"跳过\",\"times\":3}]}");
        assertEquals(3, targets.get(0).actionTimes);
    }

    @Test
    public void 缺少action的规则被整条丢弃() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过\"}]}");
        assertTrue(targets.isEmpty());
    }

    @Test
    public void 没有popup_rules时返回空列表() throws Exception {
        assertTrue(parse("{\"ltt_service\":true}").isEmpty());
    }

    @Test
    public void 开启青少年过滤后追加一条内置规则() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过\",\"action\":\"跳过\"}],\"filter_young_popups\":true}");
        assertEquals(2, targets.size());
        ClickTarget young = targets.get(1);
        assertEquals("[青少年, 模式]", young.idList.toString());
        assertEquals("-知道了", young.action);
        assertEquals(2, young.actionTimes);
    }

    @Test
    public void 关闭青少年过滤时只有配置的规则() throws Exception {
        ArrayList<ClickTarget> targets = parse(
                "{\"popup_rules\":[{\"id\":\"跳过\",\"action\":\"跳过\"}],\"filter_young_popups\":false}");
        assertEquals(1, targets.size());
    }
}
