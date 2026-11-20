package engine;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;

/**
 * 规则合并的纯逻辑测试：{@code mergeJson} 决定「应用级规则 + 用户级规则」叠加后长什么样。
 *
 * <p>约定：数组做并集（用户配置不会把内置项冲掉），标量以后者为准。
 */
public class RuleStoreMergeJsonTest {

    @Test
    public void 标量键以后者为准() throws Exception {
        JSONObject merged = RuleStore.mergeJson(
                "{\"ltt_service\":true,\"delay\":0}",
                "{\"delay\":200}");
        assertTrue(merged.getBoolean("ltt_service"));
        assertEquals(200, merged.getInt("delay"));
    }

    @Test
    public void 数组做并集() throws Exception {
        JSONObject merged = RuleStore.mergeJson(
                "{\"keywords\":[\"跳过\",\"关闭\"]}",
                "{\"keywords\":[\"skip\"]}");
        JSONArray keywords = merged.getJSONArray("keywords");
        assertEquals(3, keywords.length());
        assertEquals("跳过", keywords.getString(0));
        assertEquals("skip", keywords.getString(2));
    }

    @Test
    public void 基准数组为空时直接用补丁数组() throws Exception {
        JSONObject merged = RuleStore.mergeJson(
                "{\"keywords\":[]}",
                "{\"keywords\":[\"skip\"]}");
        JSONArray keywords = merged.getJSONArray("keywords");
        assertEquals(1, keywords.length());
        assertEquals("skip", keywords.getString(0));
    }

    @Test
    public void 补丁里的新键会加进来() throws Exception {
        JSONObject merged = RuleStore.mergeJson(
                "{}",
                "{\"popup_rules\":[{\"id\":\"Battery\",\"action\":\"Battery\"}]}");
        assertEquals(1, merged.getJSONArray("popup_rules").length());
    }

    @Test
    public void 补丁是数组但基准不是数组时直接覆盖() throws Exception {
        JSONObject merged = RuleStore.mergeJson(
                "{\"keywords\":\"跳过\"}",
                "{\"keywords\":[\"skip\"]}");
        assertEquals(1, merged.getJSONArray("keywords").length());
    }

    @Test(expected = JSONException.class)
    public void 非法补丁抛出异常() throws Exception {
        RuleStore.mergeJson("{}", "不是 json");
    }
}
