package hello.litiaotiao.app.root;

import java.io.IOException;

/** Root 专属系统设置边界，不读写规则库，也不参与广告任务派发。 */
public final class RootActions {
    public interface Shell {
        String run(String command) throws IOException;
    }

    private final Shell shell;
    private final String packageName;
    private final String serviceName;
    private final String shortServiceName;
    private final int userId;

    public RootActions(Shell shell, String packageName, String serviceClass, int userId) {
        if (!packageName.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")
                || !serviceClass.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+")
                || userId < 0) {
            throw new IllegalArgumentException("无效的应用、服务或用户标识");
        }
        this.shell = shell;
        this.packageName = packageName;
        this.serviceName = packageName + "/" + serviceClass;
        this.shortServiceName = packageName + "/" + (serviceClass.startsWith(packageName + ".")
                ? serviceClass.substring(packageName.length()) : serviceClass);
        this.userId = userId;
    }

    public void enableAccessibility() throws IOException {
        shell.run(accessibilityFunctions() + "rewrite_services add\n");
    }

    /** 只重绑已经启用的本服务；退出时尝试恢复，失败仍作为错误返回。 */
    public void repairAccessibility() throws IOException {
        shell.run(accessibilityFunctions()
                + "[ \"$(settings --user " + userId + " get secure accessibility_enabled)\" = 1 ] || { echo '无障碍总状态未开启，请使用一键初始化' >&2; exit 1; }\n"
                + "read_services || exit 1\n"
                + "case \":$services:\" in *\":$self:\"*|*\":$short_self:\"*) ;;\n"
                + "*) echo '无障碍尚未启用，请使用一键初始化' >&2; exit 1 ;; esac\n"
                + "trap 'status=$?; trap - EXIT; rewrite_services add || exit 1; exit \"$status\"' EXIT\n"
                + "trap 'exit 1' HUP INT TERM\n"
                + "rewrite_services remove || exit 1\n"
                + "sleep 1 || exit 1\n"
                + "rewrite_services add || exit 1\n"
                + "trap - EXIT HUP INT TERM\n");
    }

    public void grantUsageAccess() throws IOException {
        shell.run("cmd appops set --user " + userId + " " + quote(packageName) + " GET_USAGE_STATS allow");
    }

    public void setBatteryWhitelist(boolean enabled) throws IOException {
        shell.run("dumpsys deviceidle whitelist " + quote((enabled ? "+" : "-") + packageName));
    }

    private String accessibilityFunctions() {
        String settings = "settings --user " + userId;
        return "self=" + quote(serviceName) + "\nshort_self=" + quote(shortServiceName) + "\n"
                + "read_services() {\n"
                + "  services=$(" + settings + " get secure enabled_accessibility_services) || return 1\n"
                + "  [ \"$services\" != null ] || services=\n"
                + "}\n"
                + "rewrite_services() {\n"
                + "  read_services || return 1\n"
                + "  updated=\n  old_ifs=$IFS\n  IFS=:\n  set -f\n"
                + "  for service in $services; do\n"
                + "    [ -n \"$service\" ] || continue\n"
                + "    [ \"$service\" != \"$self\" ] && [ \"$service\" != \"$short_self\" ] || continue\n"
                + "    updated=${updated:+$updated:}$service\n"
                + "  done\n  IFS=$old_ifs\n"
                + "  if [ \"$1\" = add ]; then updated=${updated:+$updated:}$self; fi\n"
                // Rule：写入前检测并发修改，不拿旧快照覆盖用户刚刚调整的列表。
                + "  previous=$services\n  read_services || return 1\n"
                + "  [ \"$services\" = \"$previous\" ] || { echo '无障碍列表已变化，请重试' >&2; return 1; }\n"
                + "  " + settings + " put secure enabled_accessibility_services \"$updated\" || return 1\n"
                + "  if [ \"$1\" = add ]; then " + settings + " put secure accessibility_enabled 1 || return 1; fi\n"
                + "}\n";
    }

    private static String quote(String value) {
        return "'" + value.replace("'", "'\"'\"'") + "'";
    }
}
