package runtime;

/**
 * 运行时全局状态：主循环守护对象的持有者与初始化标记。
 */
public final class RuntimeState {

    /** 当前持有的事件回调（可为空） */
    public static Listener listener = null;

    /** 主循环守护是否已启动 */
    public static boolean initialized = false;

    /** 事件回调标记接口 */
    public interface Listener {
    }
}
