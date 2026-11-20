package runtime;

import android.os.Looper;

/**
 * 主线程消息循环守护：捕获异常后继续 loop，避免一次异常导致进程或无障碍服务退出。
 */
public final class LooperGuard implements Runnable {

    @Override
    public void run() {
        while (true) {
            try {
                Looper.loop();
            } catch (Throwable ignored) {
                // 吞掉主线程异常，保持消息循环存活
            }
        }
    }
}
