package hello.litiaotiao.app;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.Filter;
import android.widget.Filterable;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.res.ResourcesCompat;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import engine.AppEntry;
import engine.RuleStore;

/**
 * 应用列表适配器：异步加载应用图标（带内存缓存）、支持按名称/包名过滤、点击回传给宿主页面。
 */
public final class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.AppItemViewHolder>
        implements Filterable {

    /** 图标加载线程池：只保留最新任务，避免滑动时堆积 */
    private final ThreadPoolExecutor iconLoader = new ThreadPoolExecutor(
            2, 2, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(4),
            Executors.defaultThreadFactory(),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    /** 包名 → 图标位图 的缓存 */
    private final HashMap<String, Bitmap> iconCache = new HashMap<>();

    /** 宿主页面（用于回传点击） */
    private final WeakReference<OnAppClickListener> hostRef;

    /** 全量数据 */
    private final List<AppEntry> allApps;

    /** 过滤后的数据 */
    private List<AppEntry> visibleApps;

    /** 图标边长（像素） */
    private int iconSize;

    /** 默认图标位图 */
    private Bitmap defaultIcon;

    public AppListAdapter(OnAppClickListener host, List<AppEntry> allApps) {
        this.hostRef = new WeakReference<>(host);
        this.allApps = allApps;
        this.visibleApps = allApps;
    }

    /** 列表点击回调 */
    public interface OnAppClickListener {
        void onAppClick(AppEntry entry);
    }

    @Override
    public int getItemCount() {
        return visibleApps == null ? 0 : visibleApps.size();
    }

    @Override
    public void onAttachedToRecyclerView(@NonNull RecyclerView recyclerView) {
        Context context = recyclerView.getContext();
        Resources resources = context.getResources();
        this.iconSize = resources.getDimensionPixelSize(R.dimen.icon_size);
        Drawable placeholder = ResourcesCompat.getDrawable(resources, R.drawable.default_icon, null);
        this.defaultIcon = RuleStore.drawableToBitmap(placeholder, iconSize, iconSize);
    }

    @NonNull
    @Override
    public AppItemViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_app_info, parent, false);
        return new AppItemViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull AppItemViewHolder holder, int position) {
        AppEntry entry = visibleApps.get(position);
        holder.nameView.setText(entry.label);

        Context context = holder.iconView.getContext();
        Bitmap cached = iconCache.get(entry.packageName);
        if (cached != null) {
            holder.iconView.setImageBitmap(cached);
        } else {
            loadIconAsync(holder, entry, context);
        }

        JSONObject rule = RuleStore.getRule(entry.packageName);
        boolean skipEnabled = RuleStore.isSkipEnabled(rule, context);
        String badge = skipEnabled ? "😶" : "🤢";

        // 已开启：正常字重；未开启：灰色划线
        int paintFlags = skipEnabled ? 1 : 16;
        holder.subtitleView.getPaint().setFlags(paintFlags);
        holder.nameView.getPaint().setFlags(paintFlags);
        holder.itemView.setAlpha(skipEnabled ? 1.0f : 0.5f);

        if (RuleStore.getClickWay(rule, context) == 1) {
            badge = badge.concat("🥑");
        }
        if (rule.optBoolean(context.getString(R.string.big_smart_pg), false)) {
            badge = badge + "🐽";
        }
        if (rule.optBoolean(context.getString(R.string.filter_young_popups), false)) {
            badge = badge + "☘️";
        }
        if (rule.has(context.getString(R.string.popup_rules))) {
            badge = badge + "🦀";
        }
        holder.subtitleView.setText(badge);
    }

    /** 后台解码应用图标，解完切回主线程贴图 */
    private void loadIconAsync(AppItemViewHolder holder, AppEntry entry, Context context) {
        iconLoader.execute(() -> {
            Bitmap bitmap;
            int iconRes = entry.applicationInfo.icon;
            if (iconRes == 0 || !entry.iconAvailable) {
                bitmap = defaultIcon;
            } else {
                Drawable drawable;
                try {
                    drawable = context.getPackageManager()
                            .getDrawable(entry.packageName, iconRes, entry.applicationInfo);
                } catch (Exception ignored) {
                    drawable = null;
                }
                if (drawable == null) {
                    iconCache.put(entry.packageName, defaultIcon);
                    return;
                }
                bitmap = RuleStore.drawableToBitmap(drawable, iconSize, iconSize);
            }
            iconCache.put(entry.packageName, bitmap);
            Bitmap result = bitmap;
            mainHandler.post(() -> holder.iconView.setImageBitmap(result));
        });
    }

    @Override
    public Filter getFilter() {
        return new AppNameFilter();
    }

    /** 页面销毁时释放线程池与图标缓存 */
    public void releaseIcons() {
        iconLoader.shutdownNow();
        for (Bitmap bitmap : iconCache.values()) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
        iconCache.clear();
    }

    /** 按标题或包名过滤 */
    private final class AppNameFilter extends Filter {

        @Override
        protected FilterResults performFiltering(CharSequence constraint) {
            String keyword = constraint == null ? "" : constraint.toString().toLowerCase();
            if (keyword.isEmpty()) {
                visibleApps = allApps;
            } else {
                List<AppEntry> matched = new ArrayList<>();
                for (AppEntry entry : allApps) {
                    if (entry.label.toLowerCase().contains(keyword)
                            || entry.packageName.toLowerCase().contains(keyword)) {
                        matched.add(entry);
                    }
                }
                visibleApps = matched;
            }
            FilterResults results = new FilterResults();
            results.values = visibleApps;
            return results;
        }

        @Override
        @SuppressWarnings("unchecked")
        protected void publishResults(CharSequence constraint, FilterResults results) {
            visibleApps = (List<AppEntry>) results.values;
            notifyDataSetChanged();
        }
    }

    /** 单行视图：图标 + 名称 + 状态角标 */
    public final class AppItemViewHolder extends RecyclerView.ViewHolder {

        private final ImageView iconView;
        private final TextView nameView;
        private final TextView subtitleView;

        AppItemViewHolder(View row) {
            super(row);
            this.iconView = row.findViewById(R.id.icon_app_item);
            this.nameView = row.findViewById(R.id.name_app_item);
            this.subtitleView = row.findViewById(R.id.detail_app_item);

            row.setOnClickListener(v -> {
                OnAppClickListener host = hostRef.get();
                if (host == null) {
                    return;
                }
                int position = getAdapterPosition();
                if (position < 0 || position >= visibleApps.size()) {
                    return;
                }
                host.onAppClick(visibleApps.get(position));
            });
            this.iconView.setOutlineProvider(new RoundIconOutlineProvider());
        }
    }

    /** 图标圆角裁剪 */
    private static final class RoundIconOutlineProvider extends ViewOutlineProvider {
        @Override
        public void getOutline(View view, Outline outline) {
            view.setClipToOutline(true);
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 24.0f);
        }
    }
}
