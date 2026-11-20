package hello.litiaotiao.app.root;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** 仅执行本应用生成的固定命令；不接受界面、Intent 或规则里的脚本。 */
public final class RootShell {
    // Root 管理器可能等待用户确认；超过此时间不再阻塞页面。
    private static final long AUTH_TIMEOUT_SECONDS = 30;
    static final String REQUIRE_ROOT = "[ \"$(id -u)\" = 0 ] || { echo '未获得 Root 权限' >&2; exit 1; }\n";
    private final String executable;

    private RootShell(String executable) {
        this.executable = executable;
    }

    /** 这里只筛选 su 候选，入口是否可见还必须检查真实 UID。 */
    public static RootShell find() {
        String path = System.getenv("PATH");
        if (path != null) {
            for (String directory : path.split(File.pathSeparator)) {
                if (directory.isEmpty()) continue;
                File candidate = new File(directory, "su");
                if (candidate.isFile() && candidate.canExecute()) {
                    return new RootShell(candidate.getAbsolutePath());
                }
            }
        }
        for (String candidate : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su"}) {
            File file = new File(candidate);
            if (file.isFile() && file.canExecute()) return new RootShell(candidate);
        }
        return null;
    }

    public boolean isAuthorized() throws IOException {
        return "0".equals(run("id -u").trim());
    }

    public String run(String command) throws IOException {
        // 每次操作重新校验，不能把已撤销授权或伪装的 su 当成 Root。
        String script = REQUIRE_ROOT + command;
        Process process = new ProcessBuilder(executable, "-c", script).redirectErrorStream(true).start();
        FutureTask<String> output = new FutureTask<>(() -> {
            try (InputStream input = process.getInputStream();
                 ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[1024];
                int count;
                while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
                int exit = process.waitFor();
                String value = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
                if (exit != 0) throw new IOException("Root 命令失败（" + exit + "）" + (value.isEmpty() ? "" : "：" + value));
                return value;
            }
        });
        Thread reader = new Thread(output, "root-command-output");
        reader.setDaemon(true);
        reader.start();
        try {
            return output.get(AUTH_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            throw new IOException("Root 授权或操作超时，请检查 Root 管理器；系统设置可能已部分修改，请刷新状态", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Root 操作被中断，请刷新状态确认结果", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException) throw (IOException) e.getCause();
            throw new IOException("读取 Root 执行结果失败", e.getCause());
        } finally {
            process.destroy();
            output.cancel(true);
        }
    }
}
