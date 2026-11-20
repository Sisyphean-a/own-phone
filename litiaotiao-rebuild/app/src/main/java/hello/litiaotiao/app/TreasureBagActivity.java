package hello.litiaotiao.app;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.tencent.mmkv.MMKV;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import engine.RuleStore;
import engine.SwitchEntry;
import engine.SwitchListAdapter;

/**
 * 锦囊页：批量开关、通知权限引导、后台保活与隐藏等运营功能。
 */
public class TreasureBagActivity extends AppCompatActivity {

    private MMKV userRules;

    private final List<SwitchEntry> entries = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_treasure_bag);
        setTitle("哆啦百宝袋");

        this.userRules = RuleStore.getUserMmkv();

        addSkipToastEntry();
        addForegroundServiceEntry();
        addHideFromRecentsEntry();
        addWeChatAndQqRuleEntries();
        addDisplayEntries();
        addRuleToggle("网易云更新弹窗", "自动跳过网易云的更新弹窗。", "com.netease.cloudmusic",
                format("{popup_rules:[{\"id\":\"是否升级到\",\"action\":\"GLOBAL_ACTION_BACK\"}],rid:[%s]}", "w0y1y"),
                "w0y1y",
                "规则：{id:+是否升级到,action:GLOBAL_ACTION_BACK}\n作用：检测到网易云音乐的更新弹窗时，自动点击“返回”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的网易云图标，通过自定义规则的方式实现相关功能。");
        addRuleToggle("抖音更新弹窗", "自动跳过抖音的更新弹窗。", "com.ss.android.ugc.aweme",
                format("{popup_rules:[{\"id\":\"检测到更新\",\"action\":\"以后再说\"}],rid:[%s]}", "d0y1"),
                "d0y1",
                "规则：{id:检测到更新,action:以后再说}\n作用：检测到抖音的更新弹窗时，自动点击“以后再说”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的抖音图标，通过自定义规则的方式实现相关功能。");
        addInfoEntry("任意弹窗", "李跳跳支持自定义规则跳过任意弹窗。");

        RecyclerView listView = findViewById(R.id.list_treasure_bag);
        listView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(new SwitchListAdapter(entries));
    }

    /** 跳过提示：控制跳过时是否弹 Toast */
    private void addSkipToastEntry() {
        String key = getString(R.string.hide_toast);
        boolean notificationsEnabled = NotificationManagerCompat.from(this).areNotificationsEnabled();
        boolean hideToast = userRules.getBoolean(key, !notificationsEnabled);

        SwitchEntry entry = new SwitchEntry();
        entry.title = "跳过提示";
        entry.subtitle = "跳过广告时，显示提示语。🌱长按可修改提示语🌱";
        entry.checked = !hideToast;
        entry.onCheckedChangeListener = (button, isChecked) -> {
            entry.checked = isChecked;
            userRules.putBoolean(key, !isChecked);
            if (!isChecked && !NotificationManagerCompat.from(button.getContext()).areNotificationsEnabled()) {
                return;
            }
            if (isChecked && !NotificationManagerCompat.from(button.getContext()).areNotificationsEnabled()) {
                new AlertDialog.Builder(button.getContext())
                        .setTitle("需要开启通知权限（非必要）")
                        .setMessage("🐻：如不开启，有些系统可能会无法显示跳过提示。")
                        .setNeutralButton("离开", null)
                        .setPositiveButton("开启", (dialog, which) -> RuleStore.openNotificationSettings(button.getContext()))
                        .show();
            }
        };
        entry.onLongClickListener = view -> {
            editTextSetting(R.string.toast_text, "修改跳过提示", "{\"%s\":\"%s\"}", ".🌱🌱🌱", view);
            return false;
        };
        entries.add(entry);
    }

    /** 前台服务：常驻通知，降低被系统回收概率 */
    private void addForegroundServiceEntry() {
        String key = getString(R.string.foreground_service);
        SwitchEntry entry = new SwitchEntry();
        entry.title = "前台服务";
        entry.subtitle = "提升进程优先级，降低被系统杀后台的概率。🌱长按可修改文案🌱";
        entry.checked = userRules.getBoolean(key, false);
        entry.onCheckedChangeListener = (button, isChecked) -> {
            if (isChecked && !NotificationManagerCompat.from(button.getContext()).areNotificationsEnabled()) {
                new AlertDialog.Builder(button.getContext())
                        .setTitle("需要开启通知权限（必要）")
                        .setMessage("🐻：如不开启，则无法在通知栏显示相关文案。")
                        .setNeutralButton("离开", (dialog, which) -> button.setChecked(false))
                        .setPositiveButton("开启", (dialog, which) -> button.setChecked(false))
                        .setCancelable(false)
                        .show();
                return;
            }
            entry.checked = isChecked;
            userRules.putBoolean(key, isChecked);
            LttService service = LttService.instance;
            if (service == null) {
                return;
            }
            if (isChecked) {
                service.showForegroundNotification();
            } else {
                service.stopForeground(true);
            }
        };
        entry.onLongClickListener = view -> {
            editTextSetting(R.string.foreground_service_message, "修改前台服务文案",
                    "{\"%s\":\"%s\"}", "派大星，我们一起去抓水母吧~:🐠🐡🦀", view);
            return false;
        };
        entries.add(entry);
    }

    /** 隐藏后台：在最近任务里隐藏自己 */
    private void addHideFromRecentsEntry() {
        String key = getString(R.string.exclude_from_recents);
        SwitchEntry entry = new SwitchEntry();
        entry.title = "隐藏后台";
        entry.subtitle = "在最近任务列表中隐藏。";
        entry.checked = userRules.getBoolean(key, false);
        entry.onCheckedChangeListener = (button, isChecked) -> {
            if (!isChecked) {
                entry.checked = false;
                userRules.putBoolean(key, false);
                RuleStore.setExcludeFromRecents(button.getContext(), false);
                return;
            }
            new AlertDialog.Builder(button.getContext())
                    .setTitle("一定要隐藏吗 😢")
                    .setMessage("如果你一定要隐藏后台，强烈建议你先锁定应用然后再隐藏。\n"
                            + "其实我个人更建议你，按照更多页面的🌱重要提示🌱进行设置，然后直接把李跳跳从后台划掉。")
                    .setPositiveButton("隐藏", (dialog, which) -> {
                        entry.checked = true;
                        userRules.putBoolean(key, true);
                        RuleStore.setExcludeFromRecents(button.getContext(), true);
                        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
                        startActivity(home);
                    })
                    .setNeutralButton("算了", (dialog, which) -> button.setChecked(false))
                    .setCancelable(false)
                    .show();
        };
        entries.add(entry);
    }

    /** 微信 / QQ 的自动操作开关 */
    private void addWeChatAndQqRuleEntries() {
        String weChat = "com.tencent.mm";
        addRuleToggle("微信自动登录", "在电脑端登录微信时，会在手机端自动确认。🌱目前微信自带此功能，建议使用自带功能。🌱",
                weChat,
                format("{popup_rules:[{\"id\":\"+登录&-微信\",\"action\":\"=登录\"}],rid:[%s]}", "w0x1"), "w0x1",
                "规则：{id:登录&微信,action:登录}\n作用：自动点击微信登录页面的“登录”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的微信图标，通过自定义规则的方式实现相关功能。");
        addRuleToggle("微信自动查看原图", "在微信聊天窗口查看图片时，自动查看原图。", weChat,
                format("{popup_rules:[{\"id\":\"+查看原图 (\",\"action\":\"+查看原图 (\"}],rid:[%s]}", "w0x2"), "w0x2",
                "规则：{id:+查看原图,action:+查看原图}\n作用：在微信聊天窗口查看图片时，自动点击“查看原图”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的微信图标，通过自定义规则的方式实现相关功能。");
        addRuleToggle("微信自动勾选原图", "在微信聊天窗口发送图片时，自动勾选原图。", weChat,
                format("{popup_rules:[{\"id\":\"=发送&+未选中,原图\",\"action\":\"=原图\"}],rid:[%s]}", "w0x3"), "w0x3",
                "规则：{id:=发送&+未选中,action:=原图}\n作用：在微信聊天窗口发送图片时，自动点击“原图”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的微信图标，通过自定义规则的方式实现相关功能。");

        String qq = "com.tencent.mobileqq";
        addRuleToggle("QQ自动登录", "在电脑端扫码登录QQ时，会在手机端自动确认。", qq,
                format("{popup_rules:[{\"id\":\"+登录&-QQ\",\"action\":\"=登录\"}],rid:[%s]}", "q0q1"), "q0q1",
                "规则：{id:登录&QQ,action:登录}\n作用：在电脑端扫码登录QQ时，自动点击“登录”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的QQ图标，通过自定义规则的方式实现相关功能。");
        addRuleToggle("QQ自动查看原图", "在QQ聊天窗口查看图片时，自动查看原图。", qq,
                format("{popup_rules:[{\"id\":\"+查看原图(\",\"action\":\"+查看原图(\"}],rid:[%s]}", "q0q2"), "q0q2",
                "规则：{id:+查看原图,action:+查看原图}\n作用：在QQ聊天窗口查看图片时，自动点击“查看原图”按钮\n\n"
                        + "提示：如以上规则不起作用，可点击自定义按钮，然后长按目标页面的QQ图标，通过自定义规则的方式实现相关功能。");
    }

    /** 展示与兼容性开关 */
    private void addDisplayEntries() {
        SwitchEntry showAll = new SwitchEntry();
        showAll.title = "显示所有应用";
        showAll.subtitle = "在李跳跳应用列表显示所有应用。";
        String showAllKey = getString(R.string.show_all_apps);
        showAll.checked = userRules.getBoolean(showAllKey, true);
        showAll.onCheckedChangeListener = (button, isChecked) -> {
            showAll.checked = isChecked;
            userRules.putBoolean(showAllKey, isChecked);
        };
        entries.add(showAll);

        SwitchEntry volumeBar = new SwitchEntry();
        volumeBar.title = "音量条版本";
        volumeBar.subtitle = "少数系统音量条不自动消失，可开启此选项。🌱其它系统保持关闭🌱";
        String volumeKey = getString(R.string.volume_mode);
        volumeBar.checked = userRules.getBoolean(volumeKey, false);
        volumeBar.onCheckedChangeListener = (button, isChecked) -> {
            if (!isChecked) {
                volumeBar.checked = false;
                userRules.putBoolean(volumeKey, false);
                return;
            }
            new AlertDialog.Builder(button.getContext())
                    .setTitle("需重启无障碍权限🐻")
                    .setMessage("依次点击：无障碍 > 已下载的应用 > ♥️️️李跳跳")
                    .setNeutralButton("离开", (dialog, which) -> button.setChecked(false))
                    .setPositiveButton("去重启", (dialog, which) -> {
                        volumeBar.checked = true;
                        userRules.putBoolean(volumeKey, true);
                        openAccessibilitySettings(button.getContext());
                    })
                    .setCancelable(false)
                    .show();
        };
        entries.add(volumeBar);
    }

    /** 通用「规则类」开关：开启时弹提示并写入规则，关闭时移除 */
    private void addRuleToggle(String title, String subtitle, String packageName,
                               String ruleJson, String ridTag, String successMessage) {
        SwitchEntry entry = new SwitchEntry();
        entry.title = title;
        entry.subtitle = subtitle;
        entry.checked = RuleStore.getUserRule(packageName).toString().contains(ridTag);
        entry.onCheckedChangeListener = (button, isChecked) -> {
            if (isChecked) {
                new AlertDialog.Builder(button.getContext())
                        .setTitle("已成功写入规则 ✅")
                        .setMessage(successMessage)
                        .setPositiveButton("知道了", null)
                        .setNeutralButton("自定义", (dialog, which) -> openAppSetting(packageName))
                        .show();
            }
            entry.checked = isChecked;
            RuleStore.applyRulePatch(packageName, ruleJson, isChecked);
        };
        entries.add(entry);
    }

    /** 只做说明、不可操作的条目 */
    private void addInfoEntry(String title, String subtitle) {
        SwitchEntry entry = new SwitchEntry();
        entry.title = title;
        entry.subtitle = subtitle;
        entry.checked = true;
        entry.enabled = false;
        entries.add(entry);
    }

    /** 长按编辑一个字符串配置项，内容以 JSON 形式展示 */
    private void editTextSetting(int titleRes, String dialogTitle, String template,
                                 String defaultValue, View anchor) {
        Context context = anchor.getContext();
        String key = getString(titleRes);
        EditText input = new EditText(context);
        input.setText(format(template, key, userRules.getString(key, defaultValue)));

        new AlertDialog.Builder(context)
                .setTitle(dialogTitle)
                .setView(input)
                .setPositiveButton("保存", (dialog, which) -> {
                    try {
                        new org.json.JSONObject(input.getText().toString());
                        userRules.putString(key, extractValue(input.getText().toString(), key, defaultValue));
                        RuleStore.showToast(0, context, "已保存");
                    } catch (Exception malformed) {
                        RuleStore.showToast(0, context, "格式错误");
                    }
                })
                .setNeutralButton("算了", null)
                .setCancelable(false)
                .show();
    }

    /** 从 `{"key":"value"}` 里取出 value；取不到就用默认值 */
    private static String extractValue(String rawJson, String key, String defaultValue) {
        try {
            return new org.json.JSONObject(rawJson).optString(key, defaultValue);
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private void openAppSetting(String packageName) {
        Intent intent = new Intent(this, AppSettingActivity.class);
        intent.putExtra(AppsActivity.EXTRA_PACKAGE_NAME, packageName);
        startActivity(intent);
    }

    private void openAccessibilitySettings(Context context) {
        context.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    /** 按 {@link String#format} 拼装文案 */
    public String format(String template, Object... args) {
        return String.format(Locale.getDefault(), template, args);
    }
}
