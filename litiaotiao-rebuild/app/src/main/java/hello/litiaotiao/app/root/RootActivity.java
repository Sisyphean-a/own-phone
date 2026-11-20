package hello.litiaotiao.app.root;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.AppOpsManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatCheckBox;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import engine.RuleStore;
import hello.litiaotiao.app.LttService;
import hello.litiaotiao.app.R;

/** 所有 Root 交互单独收口，普通授权流程不调用本页的操作。 */
public class RootActivity extends AppCompatActivity {
    // 配置变化后仍串行执行系统写入，空闲时释放工作线程。
    private static final ExecutorService worker = new ThreadPoolExecutor(0, 1, 1L,
            TimeUnit.SECONDS, new LinkedBlockingQueue<>());
    private final Handler main = new Handler(Looper.getMainLooper());
    private RootShell shell;
    private RootActions actions;
    private boolean busy;
    private boolean authorized;
    private TextView status;
    private TextView result;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_root);
        setTitle("Root 增强");
        status = findViewById(R.id.root_status);
        result = findViewById(R.id.root_result);
        findViewById(R.id.root_initialize).setOnClickListener(view -> confirmInitialize());
        findViewById(R.id.root_repair).setOnClickListener(view -> confirmRepair());
        findViewById(R.id.root_refresh).setOnClickListener(view -> refresh());
        findViewById(R.id.root_battery_remove).setOnClickListener(view ->
                new AlertDialog.Builder(this)
                        .setTitle("撤销电池白名单？")
                        .setMessage("仅移除本应用的系统 Doze 白名单，可能影响后台运行；不修改厂商后台设置。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("撤销", (dialog, which) -> runOperations(false, false, false, false))
                        .show());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!busy) refresh();
    }

    private void refresh() {
        setBusy(true);
        status.setText("正在验证 Root 权限…");
        worker.execute(() -> {
            try {
                shell = RootShell.find();
                if (shell == null || !shell.isAuthorized()) throw new IOException("未获得可用的 Root 权限");
                // Android 的应用 UID 按每用户十万个编号划分，不能使用前台用户代替工作资料用户。
                actions = new RootActions(shell::run, getPackageName(), LttService.class.getName(),
                        android.os.Process.myUid() / 100000);
                showOnMain(() -> {
                    authorized = true;
                    try {
                        status.setText(readState().describe());
                    } catch (RuntimeException e) {
                        showResult("读取系统状态失败：" + e.getMessage());
                    }
                    setBusy(false);
                });
            } catch (IOException e) {
                showOnMain(() -> authorizationLost(e.getMessage()));
            }
        });
    }

    private void confirmInitialize() {
        AppCompatCheckBox usage = new AppCompatCheckBox(this);
        usage.setText("同时授予使用情况访问权限");
        usage.setChecked(RuleStore.getUserMmkv().getBoolean(getString(R.string.skip_wechat_app_ad), true));
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        usage.setPadding(padding, 0, padding, 0);
        new AlertDialog.Builder(this)
                .setTitle("Root 一键初始化")
                .setMessage("将启用本应用的无障碍服务，并加入系统电池优化白名单。\n\n保留其他无障碍服务，不修改总开关与小程序广告开关。使用情况权限仅供小程序广告功能使用。\n\n无障碍与使用情况授权限定当前用户；电池白名单按包生效，可能同时影响其他用户或资料中的同包应用。")
                .setView(usage)
                .setNegativeButton("取消", null)
                .setPositiveButton("开始配置", (dialog, which) -> runOperations(true, usage.isChecked(), false, true))
                .show();
    }

    private void confirmRepair() {
        try {
            State state = readState();
            status.setText(state.describe());
            if (!state.enabled || state.connected) {
                showResult(state.enabled ? "无障碍已连接，无需重新绑定。"
                        : "无障碍尚未启用。修复不会自动开启服务，请使用一键初始化或原有系统设置入口。");
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("重新绑定本应用的无障碍？")
                    .setMessage("会短暂关闭再开启本服务，不影响其他无障碍服务。\n\n若 Root 被撤销、系统拒绝写入或应用中途退出，仍可能需要在系统设置中手动重新开启。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("修复", (dialog, which) -> runOperations(false, false, true, null))
                    .show();
        } catch (RuntimeException e) {
            showResult("读取系统状态失败：" + e.getMessage());
        }
    }

    private void runOperations(boolean initialize, boolean usage, boolean repair, Boolean battery) {
        if (busy || !authorized) return;
        setBusy(true);
        showResult("正在操作，请稍候…");
        worker.execute(() -> {
            try {
                if (!shell.isAuthorized()) throw new IOException("Root 授权已不可用");
            } catch (IOException e) {
                showOnMain(() -> authorizationLost(e.getMessage()));
                return;
            }
            List<String> errors = new ArrayList<>();
            if (initialize) attempt(errors, "启用无障碍", actions::enableAccessibility);
            if (usage) attempt(errors, "使用情况授权", actions::grantUsageAccess);
            if (battery != null) attempt(errors, "电池白名单", () -> actions.setBatteryWhitelist(battery));
            if (repair) attempt(errors, "重新绑定无障碍", actions::repairAccessibility);
            long deadline = SystemClock.uptimeMillis() + 5000L;
            showOnMain(() -> verifyResult(errors, initialize || repair, usage, battery, deadline));
        });
    }

    /** Effect：命令退出不等于生效；读取系统真实状态，给服务绑定留出异步时间。 */
    private void verifyResult(List<String> errors, boolean accessibility, boolean usage, Boolean battery, long deadline) {
        try {
            State state = readState();
            status.setText(state.describe());
            if (accessibility && state.enabled && !state.connected && SystemClock.uptimeMillis() < deadline) {
                main.postDelayed(() -> verifyResult(errors, accessibility, usage, battery, deadline), 200L);
                return;
            }
            StringBuilder text = new StringBuilder("本次结果\n");
            if (accessibility) text.append(state.enabled && state.connected
                    ? "✓ 无障碍已启用并连接\n" : "✗ 无障碍未就绪，请按上方状态检查或到系统设置重新开启\n");
            if (usage) text.append(state.usage ? "✓ 使用情况访问已授权\n" : "✗ 使用情况访问未获授权\n");
            if (battery != null) text.append(state.battery == battery
                    ? "✓ 电池白名单" + (battery ? "已加入\n" : "已撤销\n")
                    : "✗ 电池白名单状态未达到预期，系统可能不支持此操作\n");
            for (String error : errors) text.append("✗ ").append(error).append('\n');
            text.append("\n仅核对本次设置，不代表已适配厂商保活策略。");
            showResult(text.toString());
        } catch (RuntimeException e) {
            showResult("操作后读取系统状态失败：" + e.getMessage()
                    + "\n" + android.text.TextUtils.join("\n", errors) + "\n请到系统设置核对，不能确认本次操作成功。");
        }
        setBusy(false);
    }

    private State readState() {
        State state = new State();
        ComponentName self = new ComponentName(this, LttService.class);
        AccessibilityManager manager = getSystemService(AccessibilityManager.class);
        if (manager == null) throw new IllegalStateException("无障碍管理器不可用");
        for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)) {
            if (self.equals(ComponentName.unflattenFromString(info.getId()))) state.enabled = true;
        }
        LttService service = LttService.instance;
        state.connected = service != null && service.getServiceInfo() != null;
        AppOpsManager appOps = getSystemService(AppOpsManager.class);
        if (appOps == null) throw new IllegalStateException("AppOps 不可用");
        state.usage = appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), getPackageName()) == AppOpsManager.MODE_ALLOWED;
        PowerManager power = getSystemService(PowerManager.class);
        if (power == null) throw new IllegalStateException("电池管理器不可用");
        state.battery = power.isIgnoringBatteryOptimizations(getPackageName());
        return state;
    }

    private void authorizationLost(String message) {
        authorized = false;
        status.setText("Root 不可用");
        setBusy(false);
        new AlertDialog.Builder(this).setTitle("Root 检测失败").setMessage(message)
                .setPositiveButton("返回", (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish()).show();
    }

    private void setBusy(boolean value) {
        busy = value;
        findViewById(R.id.root_progress).setVisibility(value ? View.VISIBLE : View.INVISIBLE);
        for (int id : new int[]{R.id.root_initialize, R.id.root_repair, R.id.root_refresh, R.id.root_battery_remove}) {
            findViewById(id).setEnabled(!value && authorized);
        }
    }

    private void showResult(String text) {
        result.setText(text);
        result.setVisibility(View.VISIBLE);
    }

    private void showOnMain(Runnable action) {
        main.post(() -> {
            if (!isFinishing() && !isDestroyed()) action.run();
        });
    }

    private interface Operation {
        void run() throws IOException;
    }

    private static void attempt(List<String> errors, String name, Operation operation) {
        try {
            operation.run();
        } catch (IOException e) {
            // Failure：保留逐项失败，后续独立授权可继续，不把部分成功冒充整体成功。
            errors.add(name + "：" + e.getMessage());
        }
    }

    private static class State {
        boolean enabled;
        boolean connected;
        boolean usage;
        boolean battery;

        String describe() {
            return "Root：已授权\n无障碍：" + (enabled ? (connected ? "已开启 · 已连接" : "已开启 · 未连接") : "未开启")
                    + "\n使用情况访问：" + (usage ? "已授权" : "未授权")
                    + "\n系统电池优化白名单：" + (battery ? "已加入" : "未加入");
        }
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        // 页面退出不打断已确认的系统写入；共享队列也避免重建页面后并发修改设置。
        super.onDestroy();
    }
}
