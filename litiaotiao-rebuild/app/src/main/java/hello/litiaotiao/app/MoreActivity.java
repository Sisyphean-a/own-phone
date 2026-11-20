package hello.litiaotiao.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.tencent.mmkv.MMKV;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import hello.litiaotiao.app.root.RootActivity;
import hello.litiaotiao.app.root.RootShell;

import engine.OemAutoStartPages;
import engine.OemHints;
import engine.RuleStore;

/**
 * 更多页：应用列表、锦囊、后台保活提示与规则导入导出的入口。
 */
public class MoreActivity extends AppCompatActivity {
    private final ExecutorService rootProbe = Executors.newSingleThreadExecutor();
    private boolean rootProbing;
    private boolean rootRejected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_more);
        setTitle("更多");

        ((TextView) findViewById(R.id.item_settings)).setOnClickListener(view ->
                startActivity(new Intent(view.getContext(), AppsActivity.class)));
        ((TextView) findViewById(R.id.item_tools)).setOnClickListener(view ->
                startActivity(new Intent(view.getContext(), TreasureBagActivity.class)));
        TextView wechatAdItem = findViewById(R.id.item_wechat_ad);
        refreshWechatAdItem(wechatAdItem);
        wechatAdItem.setOnClickListener(this::toggleWechatAdSkip);

        findViewById(R.id.item_root).setOnClickListener(view ->
                startActivity(new Intent(this, RootActivity.class)));

        TextView tips = findViewById(R.id.item_tips);
        tips.getPaint().setFlags(8);
        tips.getPaint().setAntiAlias(true);
        tips.setOnClickListener(this::showKeepAliveDialog);
    }

    @Override
    protected void onResume() {
        super.onResume();
        View entry = findViewById(R.id.item_root);
        entry.setVisibility(View.GONE);
        if (rootProbing || rootRejected) return;
        rootProbing = true;
        rootProbe.execute(() -> {
            boolean available = false;
            RootShell shell = RootShell.find();
            if (shell != null) {
                try {
                    available = shell.isAuthorized();
                } catch (IOException e) {
                    Log.i("LttRoot", "Root 入口保持隐藏：" + e.getMessage());
                }
            }
            boolean show = available;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                rootProbing = false;
                // 拒绝后不在本页反复索权；重新进入更多页才重新检测。
                rootRejected = !show;
                entry.setVisibility(show ? View.VISIBLE : View.GONE);
            });
        });
    }

    @Override
    protected void onDestroy() {
        rootProbe.shutdown();
        super.onDestroy();
    }

    /** 小程序广告开关当前状态，默认开启 */
    private boolean isWechatAdSkipOn(Context context) {
        return RuleStore.getUserMmkv()
                .getBoolean(context.getString(R.string.skip_wechat_app_ad), true);
    }

    /** 刷新小程序广告条目的文案 */
    private void refreshWechatAdItem(TextView view) {
        view.setText("🐧 小程序广告：" + (isWechatAdSkipOn(view.getContext()) ? "开" : "关"));
    }

    /** 切换小程序广告开关 */
    private void toggleWechatAdSkip(View view) {
        Context context = view.getContext();
        boolean turnOn = !isWechatAdSkipOn(context);
        if (turnOn && !hasUsageAccess(context)) {
            android.widget.Toast.makeText(context, "请授予「使用情况访问权限」", android.widget.Toast.LENGTH_LONG).show();
            try {
                context.startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS));
            } catch (Exception ignored) {
                // 系统没有该页面时保持开关不变
            }
            return;
        }
        RuleStore.getUserMmkv().putBoolean(
                context.getString(R.string.skip_wechat_app_ad), turnOn);
        refreshWechatAdItem((TextView) view);
    }

    /** 是否已获得「使用情况访问权限」 */
    private boolean hasUsageAccess(Context context) {
        android.app.AppOpsManager appOps = context.getSystemService(android.app.AppOpsManager.class);
        if (appOps == null) {
            return false;
        }
        int mode = appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), context.getPackageName());
        return mode == android.app.AppOpsManager.MODE_ALLOWED;
    }

    /** 后台保活：按厂商给出对应设置提示 */
    private void showKeepAliveDialog(View view) {
        String hint = OemHints.get(Build.MANUFACTURER.toLowerCase());
        if (hint == null || hint.isEmpty()) {
            hint = OemHints.get("unknown");
        }
        Context context = view.getContext();
        new AlertDialog.Builder(context)
                .setTitle("很重要‼️️")
                .setMessage(hint)
                .setNeutralButton("离开", null)
                .setPositiveButton("去设置", (dialog, which) -> OemAutoStartPages.open(context))
                .setCancelable(false)
                .show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.more_options_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        MMKV userRules = RuleStore.getUserMmkv();
        if (item.getItemId() == R.id.item_rule_import) {
            showImportDialog(userRules);
        } else if (item.getItemId() == R.id.item_rule_export) {
            exportRules(userRules);
        }
        return super.onOptionsItemSelected(item);
    }

    /** 导入：粘贴 JSON 数组，逐条写入用户规则库 */
    private void showImportDialog(MMKV userRules) {
        EditText input = new EditText(this);
        new AlertDialog.Builder(this)
                .setTitle("导入规则")
                .setView(input)
                .setPositiveButton("保存", (dialog, which) -> importRules(input.getText().toString(), userRules))
                .setNeutralButton("算了", null)
                .setCancelable(false)
                .show();
    }

    private void importRules(String rawJson, MMKV userRules) {
        JSONArray rules;
        try {
            rules = new JSONArray(rawJson);
        } catch (Exception malformed) {
            RuleStore.showToast(0, this, "格式错误");
            return;
        }
        for (int index = 0; index < rules.length(); index++) {
            try {
                JSONObject rule = rules.getJSONObject(index);
                String key = rule.keys().next();
                Object value = rule.get(key);
                if (value instanceof String) {
                    userRules.encode(key, rule.getString(key));
                } else {
                    userRules.encode(key, rule.getBoolean(key));
                }
            } catch (Exception ignored) {
                // 跳过这条非法规则，继续导入其余
            }
        }
        RuleStore.showToast(0, this, "成功导入" + rules.length() + "条规则");
    }

    /** 导出：把用户规则库序列化成 JSON 放进剪贴板 */
    private void exportRules(MMKV userRules) {
        String[] keys = userRules.allKeys();
        if (keys == null) {
            keys = new String[0];
        }
        JSONArray exported = new JSONArray();
        for (String key : keys) {
            try {
                JSONObject item = new JSONObject();
                String value = userRules.decodeString(key, "");
                if (value.isEmpty()) {
                    item.put(key, userRules.decodeString(key));
                } else {
                    item.put(key, value);
                }
                exported.put(item);
            } catch (Exception ignored) {
                // 单条导出失败不影响其它规则
            }
        }
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("ltt.rule.export", exported.toString()));
        RuleStore.showToast(0, this,
                exported.length() > 0 ? "已导出到剪贴板" : "导出失败，自定义规则数为零");
    }
}
