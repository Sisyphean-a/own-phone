package hello.litiaotiao.app;

import android.content.Context;
import android.content.Intent;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;

import com.google.android.material.switchmaterial.SwitchMaterial;
import com.tencent.mmkv.MMKV;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import engine.BuiltInRules;
import engine.RuleStore;

/**
 * 主页：总开关、无障碍服务健康检查、公告与提醒弹窗。
 */
public class MainActivity extends AppCompatActivity {

    /** 应用级配置库 */
    private static final String MMKV_ID_APP_RULES = "litiaotiao.mmkv.me";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        MMKV appRules = MMKV.mmkvWithID(MMKV_ID_APP_RULES);
        MMKV userRules = RuleStore.getUserMmkv();
        showStartupDialogs(appRules, userRules);

        SwitchMaterial masterSwitch = findViewById(R.id.switch_main);
        masterSwitch.setOnCheckedChangeListener((button, isChecked) -> onMasterSwitchChanged(button, isChecked, button.isPressed()));

        String versionName = currentVersionName();
        boolean versionChanged = !TextUtils.equals(versionName, appRules.getString(getString(R.string.app_version_name), null));
        if (versionChanged) {
            appRules.clearAll();
            appRules.putString(getString(R.string.app_version_name), versionName);
            ExecutorService migrator = Executors.newSingleThreadExecutor();
            migrator.execute(() -> migrateRulesForNewVersion(appRules));
            migrator.shutdown();
        }
        setTitle(versionName);

        View moreEntry = findViewById(R.id.button_more);
        if (versionChanged) {
            moreEntry.setVisibility(View.INVISIBLE);
        }
        moreEntry.setOnClickListener(view -> startActivity(new Intent(view.getContext(), MoreActivity.class)));
        moreEntry.setOnLongClickListener(this::showGlobalParamsDialog);

        RuleStore.setExcludeFromRecents(this, userRules.getBoolean(getString(R.string.exclude_from_recents), false));
        showLogo();
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean switchOn = RuleStore.getUserMmkv().getBoolean(getString(R.string.is_main_switch_on), true);
        boolean serviceReady = RuleStore.isAccessibilityServiceEnabled(this);

        SwitchMaterial masterSwitch = findViewById(R.id.switch_main);
        masterSwitch.setChecked(switchOn && serviceReady);
        if (masterSwitch.isChecked()) {
            findViewById(R.id.button_more).setVisibility(View.VISIBLE);
        }

        // 延迟一点再检查，避免无障碍服务刚绑定就被判故障
        masterSwitch.postDelayed(() -> warnIfServiceBroken(masterSwitch), 200L);
    }

    /** 启动时按「上次是否被系统杀掉」与「是否首次进入」决定弹哪个提示 */
    private void showStartupDialogs(MMKV appRules, MMKV userRules) {
        boolean showSuggestions = userRules.getBoolean(getString(R.string.ltt_suggestions_a), true);
        boolean serviceReady = RuleStore.isAccessibilityServiceEnabled(this);
        boolean wasServiceConnected = appRules.decodeBool(getString(R.string.was_on_service_connected), false);

        if (appRules.decodeBool(getString(R.string.ltt_tips_a), true) && wasServiceConnected && !serviceReady) {
            new AlertDialog.Builder(this)
                    .setTitle("被系统杀后台了‼️")
                    .setMessage("检测到李跳跳被系统关闭了😓。为保障李跳跳稳定运行(几个月)，请务必按照更多页面的🌱重要提示🌱进行设置。")
                    .setNeutralButton("不再提醒", (dialog, which) ->
                            appRules.encode(getString(R.string.ltt_tips_a), false))
                    .setPositiveButton("知道了", null)
                    .setCancelable(false)
                    .show();
        } else if (showSuggestions) {
            new AlertDialog.Builder(this)
                    .setTitle("♥重要公告")
                    .setMessage("🌈🌈🌈️\n--------------\n用户须知：本次更新改了包名，可使用规则导入导出功能进行迁移。\n"
                            + "--------------\n隐私政策：李跳跳是一个不联网的单机应用，不会也无法收集你的任何信息。\n"
                            + "--------------\n\n🐟🐠🐟")
                    .setCancelable(false)
                    .setPositiveButton("知道了", (dialog, which) ->
                            userRules.putBoolean(getString(R.string.ltt_suggestions_a), false))
                    .show();
        }
    }

    /** 无障碍服务已绑定但拿不到服务信息时，说明系统侧状态异常 */
    private void warnIfServiceBroken(View anchor) {
        LttService service = LttService.instance;
        if (service == null || service.getServiceInfo() != null) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("无障碍服务故障(严重)‼️")
                .setMessage("检测到无障碍服务发生故障‼️，且不可修复😢。必须强制关闭李跳跳，然后重新打开服务。\n"
                        + "如果故障依旧😭，可尝试删除李跳跳重装或重启手机。实在不行可以给我留言反馈。")
                .setPositiveButton("强制关闭", (dialog, which) -> android.os.Process.killProcess(android.os.Process.myPid()))
                .setNegativeButton("知道了", null)
                .setCancelable(false)
                .show();
    }

    /** 总开关变化：未授权时引导去开无障碍，已授权时落库并更新文案 */
    private void onMasterSwitchChanged(android.widget.CompoundButton button, boolean isChecked, boolean userPressed) {
        if (!userPressed) {
            return;
        }
        if (!RuleStore.isAccessibilityServiceEnabled(button.getContext())) {
            new AlertDialog.Builder(button.getContext())
                    .setIcon(R.mipmap.ic_launcher_round)
                    .setTitle("无障碍服务")
                    .setMessage("依次点击: 无障碍 > 已下载的应用 > ♥️️李跳跳")
                    .setNegativeButton("Cancel", (dialog, which) -> button.setChecked(false))
                    .setPositiveButton("Ok", (dialog, which) -> {
                        Intent settings = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
                        settings.addFlags(335544320);
                        button.getContext().startActivity(settings);
                    })
                    .setCancelable(false)
                    .show();
            return;
        }
        RuleStore.getUserMmkv().putBoolean(getString(R.string.is_main_switch_on), isChecked);
    }

    /** 版本变化时重建默认规则：桌面类应用默认不跳过，内置规则批量写入 */
    private void migrateRulesForNewVersion(MMKV appRules) {
        Set<String> whitelist = new HashSet<>(Arrays.asList(getResources().getStringArray(R.array.whitelist)));
        whitelist.addAll(getPackageManager().getInstalledApplications(128).parallelStream()
                .filter(info -> getPackageManager().getLaunchIntentForPackage(info.packageName) == null)
                .map(info -> info.packageName)
                .collect(java.util.stream.Collectors.toSet()));

        Set<String> launcherPackages = new HashSet<>(RuleStore.getLauncherPackages(this));
        launcherPackages.add("com.miui.systemAdSolution");
        launcherPackages.add("com.opos.ads");
        launcherPackages.add("com.huawei.hwid");

        String skipOff = format("{%s:%b}", getString(R.string.ltt_service), Boolean.FALSE);
        String skipOn = format("{%s:%b}", getString(R.string.ltt_service), Boolean.TRUE);
        for (String packageName : whitelist) {
            appRules.encode(String.valueOf(packageName.hashCode()), skipOff);
        }
        for (String packageName : launcherPackages) {
            appRules.encode(String.valueOf(packageName.hashCode()), skipOn);
        }
        BuiltInRules.create(this).forEach((packageName, rule) ->
                appRules.encode(String.valueOf(packageName.hashCode()), rule));
    }

    /** 长按「更多」：编辑全局参数 JSON */
    private boolean showGlobalParamsDialog(View view) {
        Context context = view.getContext();
        MMKV userRules = RuleStore.getUserMmkv();
        EditText input = new EditText(context);

        new AlertDialog.Builder(context)
                .setTitle("全局参数设置")
                .setView(input)
                .setPositiveButton("保存", (dialog, which) -> saveGlobalParams(input, userRules, context))
                .setNeutralButton("算了", null)
                .setCancelable(false)
                .show();
        return false;
    }

    /** 全局参数只接受 whitelist_all_apps 一个布尔键 */
    private void saveGlobalParams(EditText input, MMKV userRules, Context context) {
        JSONObject params;
        try {
            params = new JSONObject(input.getText().toString());
        } catch (Exception malformed) {
            RuleStore.showToast(0, context, "格式错误");
            return;
        }
        try {
            String key = getString(R.string.whitelist_all_apps);
            userRules.putBoolean(key, params.getBoolean(key));
            RuleStore.showToast(0, context, "OK~");
        } catch (Exception missingKey) {
            // 没有该键时不做任何修改
        }
    }

    /** 底部头像 */
    private void showLogo() {
        int size = getResources().getDimensionPixelSize(R.dimen.logo_size);
        Resources resources = getResources();
        Drawable logo = ResourcesCompat.getDrawable(resources, R.drawable.splash_logo, null);
        if (logo == null) {
            return;
        }
        Bitmap bitmap = RuleStore.drawableToBitmap(logo, size, size);
        ImageView logoView = findViewById(R.id.logo_main);
        logoView.setImageBitmap(bitmap);
    }

    private String currentVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            return "litiaotiao.suibian.string";
        }
    }

    /** 按 {@link String#format} 拼装文案 */
    public String format(String template, Object... args) {
        return String.format(Locale.getDefault(), template, args);
    }

    /** 胶囊形裁剪（底部下划线/标签背景用） */
}
