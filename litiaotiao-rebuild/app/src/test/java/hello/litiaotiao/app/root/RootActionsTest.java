package hello.litiaotiao.app.root;

import static org.junit.Assert.*;

import org.junit.Assume;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

/** 用假的系统命令执行真实脚本，不申请宿主或手机 Root，不修改真实设置。 */
public class RootActionsTest {
    @Rule public TemporaryFolder temporary = new TemporaryFolder();
    private File state;
    private String interpreter;
    private RootActions actions;
    private static final String PACKAGE = "hello.litiaotiao.app.rebuilt";
    private static final String CLASS = "hello.litiaotiao.app.LttService";
    private static final String SELF = PACKAGE + "/" + CLASS;
    private static final String OTHER = "other.app/other.app.Service";

    private static final String SYSTEM =
            "settings() {\n"
            + "  [ \"$1\" = --user ] && [ \"$2\" = 12 ] || return 9\n"
            + "  shift 2\n  action=$1\n  key=$3\n  value=$4\n"
            + "  [ ! -f \"$STATE/fail_read\" ] || return 8\n"
            + "  if [ \"$action\" = get ]; then\n"
            + "    if [ \"$key\" = accessibility_enabled ]; then if [ -f \"$STATE/global\" ]; then cat \"$STATE/global\"; else printf 1; fi; return; fi\n"
            + "    n=0; [ ! -f \"$STATE/reads\" ] || n=$(cat \"$STATE/reads\")\n"
            + "    n=$((n+1)); printf '%s' \"$n\" > \"$STATE/reads\"\n"
            + "    if [ \"$n\" = 2 ] && [ -f \"$STATE/race\" ]; then printf '%s' 'concurrent.app/.Service' > \"$STATE/list\"; fi\n"
            + "    if [ -f \"$STATE/list\" ]; then cat \"$STATE/list\"; else printf null; fi\n"
            + "  elif [ \"$action\" = put ]; then\n"
            + "    if [ -f \"$STATE/fail_once\" ]; then\n"
            + "      case \"$value\" in *LttService*) rm \"$STATE/fail_once\"; echo '模拟写入失败' >&2; return 7 ;; esac\n"
            + "    fi\n"
            + "    printf '%s=%s\\n' \"$key\" \"$value\" >> \"$STATE/writes\"\n"
            + "    if [ \"$key\" = enabled_accessibility_services ]; then printf '%s' \"$value\" > \"$STATE/list\";\n"
            + "    else printf '%s' \"$value\" > \"$STATE/global\"; fi\n"
            + "  else return 6; fi\n}\n"
            + "sleep() {\n"
            + "  if [ -f \"$STATE/append\" ]; then value=$(cat \"$STATE/list\"); printf '%s' \"${value:+$value:}new.app/.Service\" > \"$STATE/list\"; fi\n"
            + "  if [ -f \"$STATE/fail_repair\" ]; then touch \"$STATE/fail_once\"; fi\n"
            + "}\n"
            + "cmd() { printf '%s' \"$*\" > \"$STATE/appops\"; }\n"
            + "dumpsys() { printf '%s' \"$*\" > \"$STATE/battery\"; }\n";

    @Before public void setUp() throws Exception {
        File unix = new File("/bin/sh");
        File git = new File(System.getenv("ProgramFiles") == null ? "C:/Program Files/Git/bin/bash.exe"
                : System.getenv("ProgramFiles") + "/Git/bin/bash.exe");
        interpreter = unix.isFile() ? unix.getPath() : git.getPath();
        Assume.assumeTrue("脚本测试需要 POSIX shell（Windows 可使用 Git Bash）", new File(interpreter).isFile());
        state = temporary.newFolder("system");
        actions = create(PACKAGE, CLASS);
    }

    private RootActions create(String packageName, String serviceClass) {
        return new RootActions(this::execute, packageName, serviceClass, 12);
    }

    private String execute(String command) throws IOException {
        File script = File.createTempFile("root-test-", ".sh", state);
        Files.write(script.toPath(), (SYSTEM + command).getBytes(StandardCharsets.UTF_8));
        ProcessBuilder builder = new ProcessBuilder(interpreter, script.getAbsolutePath().replace('\\', '/'))
                .redirectErrorStream(true);
        builder.environment().put("STATE", state.getAbsolutePath().replace('\\', '/'));
        Process process = builder.start();
        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) throw new IOException("脚本测试超时");
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (process.exitValue() != 0) throw new IOException(output);
            return output;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        } finally {
            process.destroyForcibly();
        }
    }

    private void put(String file, String value) throws IOException {
        Files.write(new File(state, file).toPath(), value.getBytes(StandardCharsets.UTF_8));
    }

    private String get(String file) throws IOException {
        return new String(Files.readAllBytes(new File(state, file).toPath()), StandardCharsets.UTF_8);
    }

    @Test public void 空列表初始化且限定工作资料用户() throws Exception {
        actions.enableAccessibility();
        assertEquals(SELF, get("list"));
        assertEquals("1", get("global"));
    }

    @Test public void 保留其他服务并保持幂等() throws Exception {
        put("list", OTHER + ":" + SELF + ":" + SELF);
        actions.enableAccessibility();
        actions.enableAccessibility();
        assertEquals(OTHER + ":" + SELF, get("list"));
    }

    @Test public void 正式包短组件名不会重复注册() throws Exception {
        put("list", OTHER + ":hello.litiaotiao.app/.LttService");
        create("hello.litiaotiao.app", CLASS).enableAccessibility();
        assertEquals(OTHER + ":hello.litiaotiao.app/" + CLASS, get("list"));
    }

    @Test public void 修复保留间隔中新增的其他服务() throws Exception {
        put("list", OTHER + ":" + SELF);
        put("append", "");
        actions.repairAccessibility();
        assertEquals(OTHER + ":new.app/.Service:" + SELF, get("list"));
        assertTrue(get("writes").startsWith("enabled_accessibility_services=" + OTHER + "\n"));
        assertFalse(get("writes").contains("accessibility_enabled=0"));
    }

    @Test public void 未启用时修复不会擅自开启() throws Exception {
        put("list", OTHER);
        assertThrows(IOException.class, actions::repairAccessibility);
        assertEquals(OTHER, get("list"));
        assertFalse(new File(state, "writes").exists());
    }

    @Test public void 修复重新开启失败时退出钩子恢复且仍报告失败() throws Exception {
        put("list", OTHER + ":" + SELF);
        put("fail_repair", "");
        assertThrows(IOException.class, actions::repairAccessibility);
        assertEquals(OTHER + ":" + SELF, get("list"));
    }

    @Test public void 系统读取失败不得覆写列表() throws Exception {
        put("list", OTHER);
        put("fail_read", "");
        assertThrows(IOException.class, actions::enableAccessibility);
        assertEquals(OTHER, get("list"));
        assertFalse(new File(state, "writes").exists());
    }

    @Test public void 并发变化中止写入而非覆盖新列表() throws Exception {
        put("list", OTHER);
        put("race", "");
        assertThrows(IOException.class, actions::enableAccessibility);
        assertEquals("concurrent.app/.Service", get("list"));
        assertFalse(new File(state, "writes").exists());
    }

    @Test public void 其他授权只作用于当前包且电池操作可撤销() throws Exception {
        actions.grantUsageAccess();
        assertEquals("appops set --user 12 " + PACKAGE + " GET_USAGE_STATS allow", get("appops"));
        actions.setBatteryWhitelist(true);
        assertEquals("deviceidle whitelist +" + PACKAGE, get("battery"));
        actions.setBatteryWhitelist(false);
        assertEquals("deviceidle whitelist -" + PACKAGE, get("battery"));
    }

    @Test public void 无障碍总状态关闭时修复不擅自打开() throws Exception {
        put("list", SELF);
        put("global", "0");
        assertThrows(IOException.class, actions::repairAccessibility);
        assertEquals("0", get("global"));
        assertFalse(new File(state, "writes").exists());
    }

    @Test public void 非零身份在执行系统写入前被拦截() throws Exception {
        RootActions denied = new RootActions(command -> execute("id() { printf 2000; }\n"
                + RootShell.REQUIRE_ROOT + command), PACKAGE, CLASS, 12);
        assertThrows(IOException.class, denied::enableAccessibility);
        assertFalse(new File(state, "writes").exists());
    }

    @Test public void 零身份可以通过写入前检查() throws Exception {
        RootActions granted = new RootActions(command -> execute("id() { printf 0; }\n"
                + RootShell.REQUIRE_ROOT + command), PACKAGE, CLASS, 12);
        granted.enableAccessibility();
        assertEquals(SELF, get("list"));
    }

    @Test public void 拒绝把任意脚本作为包名执行() {
        assertThrows(IllegalArgumentException.class, () -> create("app; reboot", CLASS));
        assertThrows(IllegalArgumentException.class, () -> create(PACKAGE, "$(id)"));
    }
}
