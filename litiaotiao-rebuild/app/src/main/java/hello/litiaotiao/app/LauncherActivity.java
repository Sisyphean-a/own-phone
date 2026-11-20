package hello.litiaotiao.app;



import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.splashscreen.SplashScreen;

import com.tencent.mmkv.MMKV;

/**
 * 启动页：安装启动图、做一次首启预热，然后跳到 {@link MainActivity} 并结束自身。
 */
public class LauncherActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SplashScreen splashScreen = SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);

        // 首次安装/升级时预热一次已安装应用列表（「应用列表」页会复用该缓存）
        if (MMKV.mmkvWithID("litiaotiao.mmkv.me").getString(getString(R.string.app_version_name), null) == null) {
            getPackageManager().getInstalledApplications(128);
        }

        // 本页立刻 finish，让启动图持续到首个界面完成切换
        splashScreen.setKeepOnScreenCondition(() -> true);

        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
