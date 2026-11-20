package hello.litiaotiao.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 开机广播接收器。
 * 原实现拿到开机事件后不做任何处理——它的作用是让进程在开机时被拉起一次，
 * 从而让系统记住本应用并尽快恢复无障碍服务。
 */
public class MyBroadcastReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        // 与原实现一致：仅用于开机自启预热，无需额外逻辑
    }
}
