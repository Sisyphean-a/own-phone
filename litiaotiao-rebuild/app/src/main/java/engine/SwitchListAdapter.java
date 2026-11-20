package engine;

import android.graphics.Outline;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.CompoundButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.switchmaterial.SwitchMaterial;

import java.util.List;

import hello.litiaotiao.app.R;

/**
 * 开关列表适配器：锦囊页与单应用配置页共用，渲染「标题 + 副标题 + 开关」行。
 */
public final class SwitchListAdapter extends RecyclerView.Adapter<SwitchListAdapter.SwitchViewHolder> {

    private final List<SwitchEntry> entries;

    public SwitchListAdapter(List<SwitchEntry> entries) {
        this.entries = entries;
    }

    @Override
    public int getItemCount() {
        return entries == null ? 0 : entries.size();
    }

    @NonNull
    @Override
    public SwitchViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View row = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_treasure_bag, parent, false);
        return new SwitchViewHolder(row);
    }

    @Override
    public void onBindViewHolder(@NonNull SwitchViewHolder holder, int position) {
        SwitchEntry entry = entries.get(position);
        holder.titleView.setText(entry.title);
        holder.contentView.setText(entry.subtitle);
        holder.switcher.setChecked(entry.checked);
        holder.switcher.setEnabled(entry.enabled);
    }

    /** 一行开关视图：开关 + 标题 + 副标题 */
    public final class SwitchViewHolder extends RecyclerView.ViewHolder {

        private final SwitchMaterial switcher;
        private final TextView titleView;
        private final TextView contentView;

        SwitchViewHolder(View row) {
            super(row);
            this.switcher = row.findViewById(R.id.switch_treasure_bag_item);
            this.titleView = row.findViewById(R.id.text_treasure_bag_title);
            this.contentView = row.findViewById(R.id.text_treasure_bag_content);

            View card = (View) this.switcher.getParent();
            card.setOutlineProvider(new RoundedOutlineProvider());

            this.switcher.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton button, boolean isChecked) {
                    // 只有用户手动操作才回传，避免绑定数据时误触发
                    if (!button.isPressed()) {
                        return;
                    }
                    CompoundButton.OnCheckedChangeListener listener =
                            entries.get(SwitchViewHolder.this.getAdapterPosition()).onCheckedChangeListener;
                    if (listener != null) {
                        listener.onCheckedChanged(button, isChecked);
                    }
                }
            });
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View view) {
                    View.OnLongClickListener listener =
                            entries.get(SwitchViewHolder.this.getAdapterPosition()).onLongClickListener;
                    return listener != null && listener.onLongClick(view);
                }
            });
        }
    }

    /** 卡片圆角裁剪 */
    private static final class RoundedOutlineProvider extends ViewOutlineProvider {
        @Override
        public void getOutline(View view, Outline outline) {
            view.setClipToOutline(true);
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 16.0f);
        }
    }
}
