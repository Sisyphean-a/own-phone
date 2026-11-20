package hello.litiaotiao.app;

import android.app.Application;
import android.os.Handler;
import android.os.Looper;

import com.tencent.mmkv.MMKV;

import runtime.CrashHandler;
import runtime.LooperGuard;

/**
 * 应用入口：初始化 MMKV，接管主线程消息循环与未捕获异常。
 */
public class LttApp extends Application {

    /** 全局单例 */
    public static LttApp instance;

    /** 主线程 Handler，供后台线程回主线程使用 */
    public Handler mainHandler;

    /** 主循环守护是否已安装 */
    private static boolean loopGuardInstalled = false;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        MMKV.initialize(this);
        installLoopGuard();
    }

    /** 主线程消息循环只接管一次，重复进入会导致嵌套 loop */
    private static synchronized void installLoopGuard() {
        if (loopGuardInstalled) {
            return;
        }
        loopGuardInstalled = true;
        new Handler(Looper.getMainLooper()).post(new LooperGuard());
        Thread.setDefaultUncaughtExceptionHandler(new CrashHandler());
    }
}
