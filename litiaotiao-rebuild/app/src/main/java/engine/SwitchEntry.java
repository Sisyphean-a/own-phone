package engine;

import android.view.View;
import android.widget.CompoundButton;

/**
 * 开关项数据：标题、副标题、开关状态与两个回调。
 */
public final class SwitchEntry {

    /** 主标题 */
    public String title;

    /** 副标题 */
    public String subtitle;

    /** 当前开关状态 */
    public boolean checked;

    /** 是否允许用户操作 */
    public boolean enabled = true;

    /** 开关变更回调 */
    public CompoundButton.OnCheckedChangeListener onCheckedChangeListener;

    /** 长按回调 */
    public View.OnLongClickListener onLongClickListener;
}
