package runtime;

/**
 * 未捕获异常处理器占位实现：与原版一致，不接管、不记录，由 {@link LooperGuard} 继续主循环。
 */
public final class CrashHandler implements Thread.UncaughtExceptionHandler {

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {
        // 与原实现一致：不做处理
    }
}
