package hello.litiaotiao.app;

import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.Menu;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import engine.AppEntry;
import engine.RuleStore;

/**
 * 应用列表页：展示已安装应用，支持搜索，点击进入单应用规则配置。
 */
public class AppsActivity extends AppCompatActivity implements AppListAdapter.OnAppClickListener {

    /** 跳转到单应用配置时携带的包名 */
    public static final String EXTRA_PACKAGE_NAME = "app.setting.activity.package";

    private SearchView searchView;

    private AppListAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_apps);
        setTitle("应用列表");

        RecyclerView listView = findViewById(R.id.list_apps);
        listView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));

        ProgressDialog loading = new ProgressDialog(this);
        loading.setTitle("很快啦。。。");
        loading.setCancelable(false);
        loading.show();

        ExecutorService loader = Executors.newSingleThreadExecutor();
        loader.execute(() -> loadAppsInBackground(loading, listView));
        loader.shutdown();
    }

    /** 后台读取已安装应用，完成后再切回主线程填充列表 */
    private void loadAppsInBackground(ProgressDialog loading, RecyclerView listView) {
        boolean showAllApps = RuleStore.getUserMmkv().getBoolean(getString(R.string.show_all_apps), true);
        PackageManager packageManager = getPackageManager();
        List<ApplicationInfo> installed = packageManager.getInstalledApplications(128);
        if (!showAllApps) {
            installed = installed.parallelStream()
                    .filter(info -> packageManager.getLaunchIntentForPackage(info.packageName) != null)
                    .collect(java.util.stream.Collectors.toList());
        }
        boolean finalShowAllApps = showAllApps;
        List<AppEntry> entries = installed.parallelStream()
                .map(info -> toEntry(info, finalShowAllApps, packageManager))
                .sorted()
                .collect(java.util.stream.Collectors.toList());

        runOnUiThread(() -> {
            loading.dismiss();
            adapter = new AppListAdapter(this, entries);
            listView.setAdapter(adapter);
        });
    }

    private static AppEntry toEntry(ApplicationInfo info, boolean showAllApps, PackageManager packageManager) {
        AppEntry entry = new AppEntry();
        // 只展示有桌面入口的应用时，无入口的应用不进列表
        entry.iconAvailable = !(showAllApps && packageManager.getLaunchIntentForPackage(info.packageName) == null);
        entry.applicationInfo = info;
        entry.packageName = info.packageName;
        entry.label = info.loadLabel(packageManager).toString();
        return entry;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.options_menu, menu);
        searchView = (SearchView) menu.findItem(R.id.button_search).getActionView();
        return true;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (adapter != null) {
            adapter.releaseIcons();
        }
        System.gc();
    }

    @Override
    public void onAppClick(AppEntry entry) {
        Intent intent = new Intent(this, AppSettingActivity.class);
        intent.putExtra(EXTRA_PACKAGE_NAME, entry.packageName);
        startActivity(intent);
        if (searchView != null) {
            searchView.clearFocus();
        }
    }
}
