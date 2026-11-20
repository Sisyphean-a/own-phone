package engine;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.ActivityManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Point;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Size;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import com.tencent.mmkv.MMKV;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

import hello.litiaotiao.app.LttApp;
import hello.litiaotiao.app.R;

/**
 * 数据层与设备辅助：
 * 规则 JSON 的读写与合并、MMKV 存取、屏幕尺寸与坐标换算、无障碍服务状态、Toast 封装。
 */
public final class RuleStore {

    /** 按应用保存的规则库 */
    private static final String MMKV_ID_APP_RULES = "litiaotiao.mmkv.me";

    /** 用户级规则库（导入导出 / 自定义规则） */
    private static final String MMKV_ID_USER_RULES = "litiaotiao.mmkv.user";

    /** 规则里没有写 click_way 时的缺省值 */
    private static final int CLICK_WAY_UNSET = Integer.MAX_VALUE;

    private RuleStore() {
    }

    /** 把 Drawable 绘制成指定尺寸的位图 */
    public static Bitmap drawableToBitmap(Drawable drawable, int width, int height) {
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        drawable.draw(canvas);
        canvas.setBitmap(null);
        return bitmap;
    }

    /** 控制当前任务是否出现在最近任务列表 */
    public static void setExcludeFromRecents(Context context, boolean exclude) {
        ActivityManager activityManager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager == null) {
            return;
        }
        List<ActivityManager.AppTask> appTasks = activityManager.getAppTasks();
        if (appTasks == null || appTasks.size() <= 0) {
            return;
        }
        appTasks.get(0).setExcludeFromRecents(exclude);
    }

    /** 取节点在屏幕上的矩形范围 */
    public static Rect getBoundsInScreen(AccessibilityNodeInfo node) {
        Rect bounds = new Rect();
        if (node == null) {
            return bounds;
        }
        node.getBoundsInScreen(bounds);
        return bounds;
    }

    /** 读取规则的点击方式；未配置时返回 {@link #CLICK_WAY_UNSET} */
    public static int getClickWay(JSONObject rule, Context context) {
        if (rule == null) {
            return CLICK_WAY_UNSET;
        }
        return rule.optInt(context.getString(R.string.click_way), CLICK_WAY_UNSET);
    }

    /** 取所有桌面（Launcher）包名，用于避免误点桌面 */
    public static HashSet<String> getLauncherPackages(ContextWrapper context) {
        HashSet<String> packages = new HashSet<>();
        Intent homeIntent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        Iterator<ResolveInfo> iterator =
                context.getPackageManager().queryIntentActivities(homeIntent, 131072).iterator();
        while (iterator.hasNext()) {
            packages.add(iterator.next().activityInfo.packageName);
        }
        packages.add("com.miui.aod");
        return packages;
    }

    /** 该应用是否开启了跳过功能 */
    public static boolean isSkipEnabled(JSONObject rule, Context context) {
        boolean defaultEnabled = !getUserMmkv().getBoolean(context.getString(R.string.whitelist_all_apps), false);
        return rule.optBoolean(context.getString(R.string.ltt_service), defaultEnabled);
    }

    /** 取某个包的规则：先读应用级，再叠加用户级 */
    public static JSONObject getRule(String packageName) {
        JSONObject rule = new JSONObject();
        try {
            String key = String.valueOf(packageName.hashCode());
            String appPart = MMKV.mmkvWithID(MMKV_ID_APP_RULES)
                    .decodeString(key, "{default:json}");
            String userPart = getUserMmkv().decodeString(key, "{default:json}");
            rule = mergeJson(appPart, userPart);
        } catch (Exception ignored) {
            // 存储内容是脏数据时退回空规则
        }
        try {
            rule.put("pkg", packageName);
        } catch (Exception ignored) {
            // JSON 已被污染，忽略
        }
        return rule;
    }

    /** 读取节点白名单（这些 id/文本不参与点击） */
    public static HashSet<String> getNodeWhitelist(JSONObject rule, Context context) {
        HashSet<String> whitelist = new HashSet<>();
        JSONArray array = rule.optJSONArray(context.getString(R.string.node_whitelist));
        if (array == null) {
            return whitelist;
        }
        for (int index = 0; index < array.length(); index++) {
            String item = array.optString(index);
            if (!TextUtils.isEmpty(item)) {
                whitelist.add(item);
            }
        }
        return whitelist;
    }

    /** 取节点的包名，取不到返回 null */
    public static String getPackageNameOf(AccessibilityNodeInfo node) {
        try {
            return node.getPackageName().toString();
        } catch (Exception ignored) {
            return null;
        }
    }

    /** 解析规则里的 popup_rules，并按设置补上「青少年模式」规则 */
    public static ArrayList<ClickTarget> getClickTargets(JSONObject rule, Context context) {
        return getClickTargets(rule,
                context.getString(R.string.popup_rules),
                context.getString(R.string.filter_young_popups));
    }

    /** 纯逻辑版本：规则键名由调用方给出，便于脱离 Android 环境测试 */
    static ArrayList<ClickTarget> getClickTargets(JSONObject rule, String popupRulesKey, String filterYoungPopupsKey) {
        ArrayList<ClickTarget> targets = new ArrayList<>();
        try {
            JSONArray array = rule.getJSONArray(popupRulesKey);
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.getJSONObject(index);
                targets.add(new ClickTarget(
                        Arrays.asList(item.getString("id").split("&")),
                        item.getString("action"),
                        item.optInt("times", 1)));
            }
        } catch (Exception ignored) {
            // 规则格式不合法时只用内置规则
        }
        if (rule.optBoolean(filterYoungPopupsKey, false)) {
            targets.add(new ClickTarget(Arrays.asList("青少年", "模式"), "-知道了", 2));
        }
        return targets;
    }

    /** 只读取用户级规则（导入导出、自定义规则用） */
    public static JSONObject getUserRule(String packageName) {
        try {
            return new JSONObject(getUserMmkv().decodeString(String.valueOf(packageName.hashCode())));
        } catch (Exception ignored) {
            return new JSONObject();
        }
    }

    /** 取节点的 view id 名（去掉 `包名:id/` 前缀） */
    public static String getViewIdName(AccessibilityNodeInfo node) {
        if (node == null || node.getViewIdResourceName() == null) {
            return null;
        }
        String fullId = node.getViewIdResourceName();
        String[] parts = fullId.split("/");
        return parts.length > 1 ? parts[1] : fullId;
    }

    /** 取屏幕真实分辨率 */
    public static Size getScreenSize(Context context) {
        Object windowService = context.getSystemService(Context.WINDOW_SERVICE);
        if (windowService == null) {
            return new Size(1080, 2340);
        }
        Point size = new Point();
        ((WindowManager) windowService).getDefaultDisplay().getRealSize(size);
        return new Size(size.x, size.y);
    }

    /** 本应用的无障碍服务是否已启用 */
    public static boolean isAccessibilityServiceEnabled(Context context) {
        Object accessibilityService = context.getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (accessibilityService == null) {
            return false;
        }
        for (AccessibilityServiceInfo info :
                ((AccessibilityManager) accessibilityService).getEnabledAccessibilityServiceList(-1)) {
            if (info != null && info.getId() != null && info.getId().contains(context.getPackageName())) {
                return true;
            }
        }
        return false;
    }

    /** 当前是否中文环境 */
    public static boolean isChineseLocale() {
        Locale locale = Locale.getDefault();
        return locale.getCountry().equalsIgnoreCase("cn") && locale.getLanguage().equalsIgnoreCase("zh");
    }

    /** 合并两段规则 JSON：数组做并集，其余键以后者为准 */
    public static JSONObject mergeJson(String baseJson, String patchJson) throws JSONException {
        JSONObject base = new JSONObject(baseJson);
        JSONObject patch = new JSONObject(patchJson);
        Iterator<String> keys = patch.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            Object patchValue = patch.opt(key);
            JSONArray baseArray = base.optJSONArray(key);
            boolean mergeable = patchValue instanceof JSONArray && baseArray != null && baseArray.length() != 0;
            if (!mergeable) {
                base.put(key, patchValue);
                continue;
            }
            JSONArray patchArray = patch.getJSONArray(key);
            for (int index = 0; index < patchArray.length(); index++) {
                baseArray.put(patchArray.opt(index));
            }
            base.put(key, baseArray);
        }
        return base;
    }

    /**
     * 把一段规则补丁应用到某个包的规则上。
     *
     * @param append true 追加数组元素；false 从数组中移除补丁里的元素
     */
    public static void applyRulePatch(String packageName, String patchJson, boolean append) {
        JSONObject stored = getUserRule(packageName);
        try {
            JSONObject patch = new JSONObject(patchJson);
            Iterator<String> keys = patch.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (append) {
                    applyAppend(stored, patch, key);
                } else {
                    stored.put(key, removeFromArray(stored.optJSONArray(key), patch.optJSONArray(key)));
                }
            }
            saveUserRule(packageName, stored);
        } catch (Exception ignored) {
            // 补丁不合法时放弃本次写入
        }
    }

    private static void applyAppend(JSONObject stored, JSONObject patch, String key) throws JSONException {
        Object patchValue = patch.opt(key);
        JSONArray storedArray = stored.optJSONArray(key);
        boolean mergeable = patchValue instanceof JSONArray && storedArray != null && storedArray.length() != 0;
        if (!mergeable) {
            stored.put(key, patchValue);
            return;
        }
        JSONArray patchArray = patch.getJSONArray(key);
        for (int index = 0; index < patchArray.length(); index++) {
            storedArray.put(patchArray.opt(index));
        }
        stored.put(key, storedArray);
    }

    /** 从基数组中删除补丁数组里出现的元素 */
    private static JSONArray removeFromArray(JSONArray baseArray, JSONArray patchArray) {
        if (baseArray == null || patchArray == null) {
            return null;
        }
        for (int patchIndex = 0; patchIndex < patchArray.length(); patchIndex++) {
            String patchItem = String.valueOf(patchArray.opt(patchIndex));
            for (int baseIndex = 0; baseIndex < baseArray.length(); baseIndex++) {
                if (String.valueOf(baseArray.opt(baseIndex)).equals(patchItem)) {
                    baseArray.remove(baseIndex);
                    break;
                }
            }
            if (baseArray.length() == 0) {
                break;
            }
        }
        return baseArray.length() == 0 ? null : baseArray;
    }

    /** 打开本应用的通知设置页 */
    public static void openNotificationSettings(Context context) {
        Intent intent = new Intent();
        intent.setAction("android.settings.APP_NOTIFICATION_SETTINGS");
        intent.putExtra("app_package", context.getPackageName());
        intent.putExtra("app_uid", context.getApplicationInfo().uid);
        intent.putExtra("android.provider.extra.APP_PACKAGE", context.getPackageName());
        context.startActivity(intent);
    }

    /** 保存用户级规则 */
    public static void saveUserRule(String packageName, JSONObject rule) {
        if (packageName == null) {
            return;
        }
        String value = (rule == null || rule.length() == 0) ? null : rule.toString();
        getUserMmkv().encode(String.valueOf(packageName.hashCode()), value);
    }

    /** 在合适线程弹出一条 Toast */
    public static void showToast(int duration, Context context, String text) {
        Runnable toastTask = () -> {
            Toast toast = Toast.makeText(context.getApplicationContext(), text, duration);
            toast.setDuration(duration);
            toast.setText(text);
            toast.show();
        };
        if (Looper.getMainLooper() == Looper.myLooper()) {
            toastTask.run();
            return;
        }
        LttApp app = LttApp.instance;
        if (app == null) {
            return;
        }
        if (app.mainHandler == null) {
            app.mainHandler = new Handler(Looper.getMainLooper());
        }
        app.mainHandler.post(toastTask);
    }

    /** 用户级规则库 */
    public static MMKV getUserMmkv() {
        return MMKV.mmkvWithID(MMKV_ID_USER_RULES);
    }
}
