package hello.litiaotiao.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.pm.ApplicationInfo;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import org.json.JSONObject;

import engine.RuleStore;

/**
 * 单应用规则配置页：跳过开关、青少年模式、圆形倒计时、手势点击、自定义规则。
 */
public class AppSettingActivity extends AppCompatActivity {

    /** 未拿到包名时的占位值 */
    private static final String PLACEHOLDER_PACKAGE = "ltt.suibian.pkg";

    private String packageName = PLACEHOLDER_PACKAGE;

    private Bitmap appIconBitmap;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_app_setting);

        this.packageName = getIntent().getStringExtra(AppsActivity.EXTRA_PACKAGE_NAME);
        JSONObject mergedRule = RuleStore.getRule(packageName);

        ImageView iconView = findViewById(R.id.icon_app_setting);
        SwitchMaterial switchSkip = findViewById(R.id.switch_skip_app);
        SwitchMaterial switchTeenMode = findViewById(R.id.switch_teen_popup);
        SwitchMaterial switchRoundCountdown = findViewById(R.id.switch_round_countdown);
        SwitchMaterial switchGesture = findViewById(R.id.switch_gesture_click);

        try {
            bindAppInfo(iconView, switchSkip, mergedRule);
            bindTeenModeSwitch(switchTeenMode, mergedRule);
            bindRoundCountdownSwitch(switchRoundCountdown, mergedRule);
            bindGestureSwitch(switchGesture, mergedRule);
            bindCustomRuleEntry(iconView);
            bindCopyPackageName(iconView);
            bindAddRuleButton();
        } catch (Exception notInstalled) {
            setTitle("未安装此应用");
            RuleStore.showToast(1, this, "你还没安装这个APP");
        }
    }

    /** 图标、标题与「跳过」总开关 */
    private void bindAppInfo(ImageView iconView, SwitchMaterial switchSkip, JSONObject mergedRule) throws Exception {
        int iconSize = getResources().getDimensionPixelSize(R.dimen.icon_size_50);
        ApplicationInfo appInfo = getPackageManager().getApplicationInfo(packageName, 0);
        String label = appInfo.loadLabel(getPackageManager()).toString();
        Bitmap bitmap = RuleStore.drawableToBitmap(
                appInfo.loadIcon(getPackageManager()), iconSize, iconSize);

        iconView.setImageBitmap(bitmap);
        setTitle(label);
        this.appIconBitmap = bitmap;

        switchSkip.setChecked(RuleStore.isSkipEnabled(mergedRule, this));
        switchSkip.setOnCheckedChangeListener((button, isChecked) -> {
            if (button.isPressed()) {
                onSkipToggled(button, isChecked);
            }
        });
    }

    /** 关闭跳过前先劝退一次 */
    private void onSkipToggled(CompoundButton button, boolean isChecked) {
        JSONObject userRule = RuleStore.getUserRule(packageName);
        if (isChecked) {
            writeSkipEnabled(userRule, true);
            return;
        }
        new AlertDialog.Builder(button.getContext())
                .setMessage("确定关闭之后，烦人的广告会在你半夜睡觉的时候回来找你哟~")
                .setNeutralButton("确定", (dialog, which) -> writeSkipEnabled(userRule, false))
                .setPositiveButton("我怕", (dialog, which) -> button.setChecked(true))
                .setCancelable(false)
                .show();
    }

    private void writeSkipEnabled(JSONObject userRule, boolean enabled) {
        try {
            userRule.put(getString(R.string.ltt_service), enabled);
            RuleStore.saveUserRule(packageName, userRule);
        } catch (Exception ignored) {
            // 规则写入失败时保持原状
        }
    }

    /** 青少年模式：开启时写入一条内置弹窗规则 */
    private void bindTeenModeSwitch(SwitchMaterial switchTeenMode, JSONObject mergedRule) {
        switchTeenMode.setChecked(mergedRule.optBoolean(getString(R.string.filter_young_popups), false));
        switchTeenMode.setOnCheckedChangeListener((button, isChecked) -> {
            if (!button.isPressed()) {
                return;
            }
            JSONObject userRule = RuleStore.getUserRule(packageName);
            if (!isChecked) {
                try {
                    userRule.put(getString(R.string.filter_young_popups), false);
                    RuleStore.saveUserRule(packageName, userRule);
                } catch (Exception ignored) {
                    // 忽略写入失败
                }
                return;
            }
            String appLabel = getTitle().toString();
            new AlertDialog.Builder(button.getContext())
                    .setTitle("即将写入规则")
                    .setMessage("规则：{id:青少年模式,action:知道了}\n作用：拦截“" + appLabel + "”青少年模式弹窗\n\n"
                            + "提示：如以上规则不起作用，可复制规则，然后长按本页面图标，通过自定义规则的方式进行拦截。")
                    .setPositiveButton("写入", (dialog, which) -> {
                        try {
                            userRule.put(getString(R.string.filter_young_popups), true);
                            RuleStore.saveUserRule(packageName, userRule);
                            RuleStore.showToast(0, button.getContext(), "好咧");
                        } catch (Exception ignored) {
                            // 忽略写入失败
                        }
                    })
                    .setNegativeButton("复制", (dialog, which) -> copyTeenModeRule(button))
                    .setNeutralButton("算了", (dialog, which) -> button.setChecked(false))
                    .setCancelable(false)
                    .show();
        });
    }

    private void copyTeenModeRule(CompoundButton button) {
        button.setChecked(false);
        ClipboardManager clipboard = (ClipboardManager) button.getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("ltt.rule.copy",
                "{\"popup_rules\":[{\"id\":\"青少年模式\",\"action\":\"知道了\"}]}"));
        RuleStore.showToast(0, button.getContext(), "已复制规则");
    }

    /** 圆形倒计时广告 */
    private void bindRoundCountdownSwitch(SwitchMaterial switchRound, JSONObject mergedRule) {
        switchRound.setChecked(mergedRule.optBoolean(getString(R.string.big_smart_pg), false));
        switchRound.setOnCheckedChangeListener((button, isChecked) -> {
            if (!button.isPressed()) {
                return;
            }
            JSONObject userRule = RuleStore.getUserRule(packageName);
            if (isChecked) {
                new AlertDialog.Builder(button.getContext())
                        .setTitle("跳过圆形倒计时广告")
                        .setMessage("有一种开屏广告，它的跳过按钮是圆形的倒计时🐽️，此时可以开启这个选项。日常建议关闭。")
                        .setPositiveButton("打开", (dialog, which) -> {
                            try {
                                userRule.put(getString(R.string.big_smart_pg), true);
                                RuleStore.saveUserRule(packageName, userRule);
                                RuleStore.showToast(0, button.getContext(), "收到~");
                            } catch (Exception ignored) {
                                // 忽略写入失败
                            }
                        })
                        .setNeutralButton("算了", (dialog, which) -> button.setChecked(false))
                        .setCancelable(false)
                        .show();
            } else {
                try {
                    userRule.put(getString(R.string.big_smart_pg), (Object) null);
                    RuleStore.saveUserRule(packageName, userRule);
                } catch (Exception ignored) {
                    // 忽略写入失败
                }
            }
        });
    }

    /** 手势点击：只有确实点不到时才需要 */
    private void bindGestureSwitch(SwitchMaterial switchGesture, JSONObject mergedRule) {
        switchGesture.setChecked(RuleStore.getClickWay(mergedRule, this) == 1);
        switchGesture.setOnCheckedChangeListener((button, isChecked) -> {
            if (!button.isPressed()) {
                return;
            }
            JSONObject userRule = RuleStore.getUserRule(packageName);
            if (isChecked) {
                new AlertDialog.Builder(button.getContext())
                        .setTitle("启用手势点击")
                        .setMessage("当你发现某个应用有跳过提示，但实际却无法跳过广告时。才需要打开手势点击🥑。日常建议关闭。")
                        .setPositiveButton("打开", (dialog, which) -> {
                            try {
                                userRule.put(getString(R.string.click_way), 1);
                                RuleStore.saveUserRule(packageName, userRule);
                                RuleStore.showToast(0, button.getContext(), "收到~");
                            } catch (Exception ignored) {
                                // 忽略写入失败
                            }
                        })
                        .setNeutralButton("算了", (dialog, which) -> button.setChecked(false))
                        .setCancelable(false)
                        .show();
            } else {
                try {
                    userRule.put(getString(R.string.click_way), Integer.MAX_VALUE);
                    RuleStore.saveUserRule(packageName, userRule);
                } catch (Exception ignored) {
                    // 忽略写入失败
                }
            }
        });
    }

    /** 长按图标：直接编辑该应用的规则 JSON */
    private void bindCustomRuleEntry(ImageView iconView) {
        iconView.setOnLongClickListener(view -> {
            EditText input = new EditText(view.getContext());
            JSONObject userRule = RuleStore.getUserRule(packageName);
            if (userRule.length() > 0) {
                input.setText(userRule.toString());
            }
            AlertDialog dialog = new AlertDialog.Builder(view.getContext())
                    .setTitle("自定义规则")
                    .setView(input)
                    .setPositiveButton("保存", null)
                    .setNeutralButton("算了", null)
                    .setCancelable(false)
                    .show();
            dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                    .setOnClickListener(v -> saveCustomRule(input.getText().toString(), dialog));
            return false;
        });
    }

    private void saveCustomRule(String rawJson, AlertDialog dialog) {
        JSONObject parsed;
        Context context = dialog.getContext();
        try {
            parsed = new JSONObject(rawJson);
        } catch (Exception malformed) {
            parsed = null;
        }
        if (parsed != null && parsed.length() > 0) {
            RuleStore.saveUserRule(packageName, parsed);
            RuleStore.showToast(0, context, "已保存");
        } else if (!rawJson.isEmpty()) {
            RuleStore.showToast(0, context, "格式错误");
        } else {
            RuleStore.saveUserRule(packageName, null);
            RuleStore.showToast(0, context, "规则已置空");
        }
        dialog.dismiss();
    }

    /** 点击图标：复制包名 */
    private void bindCopyPackageName(ImageView iconView) {
        iconView.setOnClickListener(view -> {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("ltt.package.name.copy", packageName));
            RuleStore.showToast(0, view.getContext(), "已复制包名");
        });
    }

    /** 右下角加号：新增一条弹窗规则 */
    private void bindAddRuleButton() {
        FloatingActionButton addButton = findViewById(R.id.button_add_rule);
        addButton.setOnClickListener(this::showNewRuleDialog);
    }

    /** 「举例」按钮可循环填充的示例规则 */
    private static final String[] EXAMPLE_RULES = {
            "发现新版本啦&取消更新",
            "需要访问您的位置&不允许",
            "登录领取新人大礼包&btn_close",
            "alert_title&111,1506,303,1659",
            "分享得无门槛红包&x:900y:828",
    };

    private void showNewRuleDialog(View view) {
        View form = getLayoutInflater().inflate(R.layout.rule_input_dialog, null);
        EditText idInput = form.findViewById(R.id.input_rule_id);
        EditText actionInput = form.findViewById(R.id.input_rule_action);
        android.widget.CheckedTextView backToggle = form.findViewById(R.id.toggle_back_action);

        bindBackActionToggle(backToggle, actionInput);

        AlertDialog dialog = new AlertDialog.Builder(view.getContext())
                .setTitle("新增弹窗规则")
                .setView(form)
                .setNeutralButton("算了", null)
                .setPositiveButton("新增", null)
                .setNegativeButton("举例(5)", null)
                .setCancelable(false)
                .show();

        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v ->
                addPopupRule(idInput.getText().toString(), actionInput.getText().toString(), v.getContext(), dialog));
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v ->
                fillExample(idInput, actionInput, backToggle));
    }

    /** 勾选后 action 固定为返回键 */
    private void bindBackActionToggle(android.widget.CheckedTextView backToggle, EditText actionInput) {
        backToggle.setOnClickListener(v -> {
            backToggle.toggle();
            if (backToggle.isChecked()) {
                actionInput.setText("GLOBAL_ACTION_BACK");
                actionInput.setEnabled(false);
            } else {
                actionInput.setText("");
                actionInput.setEnabled(true);
            }
        });
    }

    private void addPopupRule(String id, String action, Context context, AlertDialog dialog) {
        if (id.isEmpty() || action.isEmpty()) {
            RuleStore.showToast(0, context, "输入框不能为空");
            return;
        }
        RuleStore.applyRulePatch(packageName,
                String.format("{popup_rules:[{id:'%s',action:'%s'}]}", id, action), true);
        dialog.dismiss();
        RuleStore.showToast(0, context, "已新增一条规则");
    }

    private void fillExample(EditText idInput, EditText actionInput, android.widget.CheckedTextView backToggle) {
        String[] parts = EXAMPLE_RULES[nextExampleIndex].split("&");
        nextExampleIndex = (nextExampleIndex + 1) % EXAMPLE_RULES.length;
        idInput.setText(parts[0]);
        actionInput.setText(parts[1]);
        actionInput.setEnabled(true);
        backToggle.setChecked(false);
    }

    /** 循环取示例用 */
    private int nextExampleIndex = 0;

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (appIconBitmap != null) {
            appIconBitmap.recycle();
        }
    }
}
