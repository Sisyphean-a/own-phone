package engine;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 厂商保活提示表测试：保证 8 个厂商键都在，且未知厂商走兜底文案。
 */
public class OemHintsTest {

    @Test
    public void 八个厂商键都有文案() {
        String[] manufacturers = {"huawei", "honor", "oneplus", "vivo", "oppo", "realme", "meizu", "unknown"};
        for (String manufacturer : manufacturers) {
            String hint = OemHints.get(manufacturer);
            assertNotNull(manufacturer, hint);
            assertTrue(manufacturer + " 文案不应为空", hint.length() > 20);
        }
    }

    @Test
    public void 未收录的厂商返回空() {
        assertNull(OemHints.get("nokia"));
        assertNull(OemHints.get(null));
    }
}
