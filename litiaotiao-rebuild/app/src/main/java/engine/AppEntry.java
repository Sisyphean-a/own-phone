package engine;

import android.content.pm.ApplicationInfo;

import java.text.Collator;

/**
 * 应用信息条目：已安装应用的展示数据，按标签排序。
 */
public final class AppEntry implements Comparable<AppEntry> {

    /** 系统应用信息 */
    public ApplicationInfo applicationInfo;

    /** 展示名称 */
    public String label;

    /** 包名 */
    public String packageName;

    /** 是否具备可展示的应用图标 */
    public boolean iconAvailable;

    @Override
    public int compareTo(AppEntry other) {
        return Collator.getInstance().compare(this.label, other.label);
    }
}
