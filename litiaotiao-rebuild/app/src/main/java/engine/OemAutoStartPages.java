package engine;

import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * 各大厂商「自启动 / 后台管理」系统页面的入口表。
 * 依次尝试，第一个能打开的就用它；全部失败则退回到应用详情页。
 */
public final class OemAutoStartPages {

    private static final String[] CANDIDATES = {
            "com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.mainscreen.MainScreenActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.appcontrol.activity.StartupAppControlActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.huawei.systemmanager/com.huawei.systemmanager.optimize.bootstart.BootStartActivity",
            "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
            "com.iqoo.secure/com.iqoo.secure.safeguard.PurviewTabActivity",
            "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.vivo.permissionmanager/com.vivo.permissionmanager.activity.SoftPermissionDetailActivity",
            "com.meizu.safe/com.meizu.safe.permission.SmartBGActivity",
            "com.meizu.safe/com.meizu.safe.permission.PermissionMainActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startup.FakeActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startupapp.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startupmanager.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startsettings",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startupapp.startupmanager",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startupmanager.startupActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startup.startupapp.startupmanager",
            "com.coloros.safecenter/com.coloros.privacypermissionsentry.PermissionTopActivity.Startupmanager",
            "com.coloros.safecenter/com.coloros.privacypermissionsentry.PermissionTopActivity",
            "com.coloros.safecenter/com.coloros.safecenter.FakeActivity",
            "com.coloros.safe/com.coloros.safe.permission.startup.StartupAppListActivity",
            "com.coloros.safe/com.coloros.safe.permission.startupapp.StartupAppListActivity",
            "com.coloros.safe/com.coloros.safe.permission.startupmanager.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.coloros.safecenter/com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.oppo.safe/com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.coloros.oppoguardelf/com.coloros.powermanager.fuelgaue.PowerUsageModelActivity",
            "com.oneplus.security/com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
            "com.zte.heartyservice/com.zte.heartyservice.autorun.AppAutoRunManager",
            "com.smartisanos.security/com.smartisanos.security.invokeHistory.InvokeHistoryActivity",
            "com.lenovo.security/com.lenovo.security.purebackground.PureBackgroundActivity",
            "com.htc.pitroad/com.htc.pitroad.landingpage.activity.LandingPageActivity",
            "com.asus.mobilemanager/com.asus.mobilemanager.MainActivity",
            "com.iqoo.secure/com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm.ui.ram.AutoRunActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm.ui.appmanagement.AppManagementActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm.ui.cstyleboard.SmartManagerDashBoardActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm_cn.ui.ram.RamActivity",
            "com.samsung.android.sm_cn/com.samsung.android.sm_cn.app.dashboard.SmartManagerDashBoardActivity",
            "com.samsung.android.sm/com.samsung.android.sm.ui.ram.AutoRunActivity",
            "com.samsung.android.sm/com.samsung.android.sm.ui.appmanagement.AppManagementActivity",
            "com.samsung.android.sm/com.samsung.android.sm.ui.cstyleboard.SmartManagerDashBoardActivity",
            "com.samsung.android.sm/com.samsung.android.sm.ui.ram.RamActivity",
            "com.samsung.android.sm/com.samsung.android.sm.app.dashboard.SmartManagerDashBoardActivity",
            "com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity",
            "com.samsung.android.lool/com.samsung.android.sm.battery.ui.BatteryActivity",
            "com.huawei.systemmanager",
            "com.hihonor.systemmanager",
    };

    private OemAutoStartPages() {
    }

    /** 逐个尝试打开厂商自启动页面 */
    public static void open(Context context) {
        for (String candidate : CANDIDATES) {
            Intent intent;
            if (candidate.contains("/")) {
                intent = new Intent();
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                intent.setComponent(ComponentName.unflattenFromString(candidate));
            } else {
                intent = context.getPackageManager().getLaunchIntentForPackage(candidate);
            }
            if (intent == null) {
                continue;
            }
            try {
                context.startActivity(intent);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // 该机型没有这个页面，继续试下一个
            }
        }
    }
}
