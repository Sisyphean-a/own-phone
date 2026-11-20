package hello.litiaotiao.app.task;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;

import engine.AdFrameDetector;

/**
 * 微信小程序开屏广告跳过。
 *
 * <p>微信不向无障碍暴露小程序窗口（窗口与节点都拿不到），只能截图识别后再手势点击：
 * 小程序窗口出现后连续截图，统计「跳过」区域内的文字像素，命中即点击。
 *
 * <p>Rule:
 * <ul>
 *   <li>只在微信小程序窗口（AppBrandUI*）触发，单次最多持续约 4 秒；</li>
 *   <li>截图接口有频率限制，两次截图间隔不小于 {@link #CAPTURE_SPACING_MS}；</li>
 *   <li>需连续 {@link #CONFIRM_HITS} 帧命中才点击，避免刚渲染时的误判与空点；</li>
 *   <li>点击后回看一帧，广告仍在就补点，最多 {@link #MAX_TAPS} 次。</li>
 * </ul>
 *
 * <p>坐标与阈值来自 1080×2400 屏幕的实测样本，按屏幕尺寸等比换算。
 */
public final class WeChatAdTask {

    /** 微信小程序页面的 Activity 类名前缀（AppBrandUI00、AppBrandUI02…） */
    private static final String APP_BRAND_ACTIVITY_PREFIX = "com.tencent.mm.plugin.appbrand.ui.AppBrandUI";

    /** 基准屏幕宽度（像素） */
    private static final float BASE_WIDTH = 1080f;

    /** 基准屏幕高度（像素） */
    private static final float BASE_HEIGHT = 2400f;

    /** 「跳过」文字区域（基准坐标）：左 100、上 120、右 470、下 230 */
    private static final float REGION_LEFT = 100f / BASE_WIDTH;
    private static final float REGION_TOP = 120f / BASE_HEIGHT;
    private static final float REGION_RIGHT = 470f / BASE_WIDTH;
    private static final float REGION_BOTTOM = 230f / BASE_HEIGHT;

    /** 点击点（基准坐标）：(290, 185) */
    private static final float TAP_X = 290f / BASE_WIDTH;
    private static final float TAP_Y = 185f / BASE_HEIGHT;

    /** 两次截图的最小间隔：系统截图接口低于约 333ms 会返回错误码 3 */
    private static final long CAPTURE_SPACING_MS = 340L;

    /** 最多分析帧数（约 4 秒，广告倒计时 3~5 秒） */
    private static final int MAX_ATTEMPTS = 12;

    /** 截图连续失败的最大次数 */
    private static final int MAX_FAILURES = 20;

    /** 广告出现后多久才可以点击：微信侧约前 1 秒的点击会被忽略 */
    private static final long CLICK_DELAY_MS = 1100L;

    /** 最后一帧与目标点击时刻允许的偏差：在此范围内就用该帧作依据，按时点击 */
    private static final long TAP_LEAD_MS = 250L;

    /** 点击后回看间隔，留出关闭动画时间 */
    private static final long VERIFY_DELAY_MS = 350L;

    /** 最多点击次数 */
    private static final int MAX_TAPS = 3;

    /** 两帧一致性的最大间隔，超过就重新确认 */
    private static final long CONFIRM_WINDOW_MS = 900L;

    /** 两次触发的最小间隔，避免同一次打开重复执行 */
    private static final long RUN_DEBOUNCE_MS = 1500L;

    /** 日志标签 */
    private static final String TAG = "LTT_WXAD";

    /** 上次触发时间（uptime） */
    private static long lastRunAt;

    /** 是否已有一次识别在进行 */
    private static boolean running;

    /** 无障碍服务实例 */
    private final AccessibilityService service;

    /** 主线程调度器 */
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** 上次截图开始时间，用于控制截图节奏 */
    private long lastCaptureAt;

    /** 首次命中广告帧时的截图时间戳，作为「广告已出现」的起点 */
    private long adSeenAt;

    /** 上一帧的判定结果，用于两帧一致性确认 */
    private AdFrameDetector.Result previousFrame;

    /** 上一帧的判定时刻（uptime） */
    private long previousFrameAt;

    /** 已点击次数 */
    private int tapCount;

    /** 连续失败次数 */
    private int failures;

    private WeChatAdTask(AccessibilityService service) {
        this.service = service;
    }

    /**
     * 判断该窗口是否属于微信小程序。
     *
     * @param className 前台页面类名
     * @return 属于小程序页面时返回 true
     */
    public static boolean matches(CharSequence className) {
        return className != null && className.toString().startsWith(APP_BRAND_ACTIVITY_PREFIX);
    }

    /**
     * 启动一次识别；已有任务在跑或刚跑过时忽略本次触发。
     *
     * @param service 无障碍服务实例
     */
    public static void start(AccessibilityService service) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || service == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (running || now - lastRunAt < RUN_DEBOUNCE_MS) {
            return;
        }
        running = true;
        lastRunAt = now;
        Log.d(TAG, "start");
        new WeChatAdTask(service).capture(0);
    }

    /**
     * 按截图节奏发起一次截图。
     *
     * @param index 已成功分析的帧数
     */
    private void capture(int index) {
        if (index >= MAX_ATTEMPTS || failures > MAX_FAILURES) {
            running = false;
            return;
        }
        long wait = lastCaptureAt + CAPTURE_SPACING_MS - SystemClock.uptimeMillis();
        if (wait > 0) {
            handler.postDelayed(() -> capture(index), wait);
            return;
        }
        lastCaptureAt = SystemClock.uptimeMillis();
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.getMainExecutor(),
                new AccessibilityService.TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(AccessibilityService.ScreenshotResult result) {
                        if (analyze(result)) {
                            running = false;
                            return;
                        }
                        capture(index + 1);
                    }

                    @Override
                    public void onFailure(int errorCode) {
                        failures++;
                        Log.d(TAG, "capture failed code=" + errorCode + " failures=" + failures);
                        capture(index);
                    }
                });
    }

    /**
     * 分析一帧：连续命中阈值后点击；未命中直接返回 false。
     *
     * @return 本帧已触发点击（识别结束）返回 true
     */
    private boolean analyze(AccessibilityService.ScreenshotResult result) {
        Bitmap bitmap = toBitmap(result);
        if (bitmap == null) {
            return false;
        }
        try {
            AdFrameDetector.Result frame = detect(bitmap);
            if (frame == null || !AdFrameDetector.isCandidate(frame)) {
                previousFrame = null;
                return false;
            }
            long confirmNow = SystemClock.uptimeMillis();
            boolean confirmed = AdFrameDetector.isConsistent(previousFrame, frame)
                    && confirmNow - previousFrameAt <= CONFIRM_WINDOW_MS;
            previousFrame = frame;
            previousFrameAt = confirmNow;
            if (adSeenAt == 0L) {
                adSeenAt = lastCaptureAt;
                Log.d(TAG, "ad first seen, wait " + CLICK_DELAY_MS + "ms");
            }
            if (!confirmed) {
                return false;
            }
            long target = adSeenAt + CLICK_DELAY_MS;
            long now = SystemClock.uptimeMillis();
            if (now + TAP_LEAD_MS < target) {
                return false;
            }
            clickAndVerify(bitmap, Math.max(0L, target - now));
            return true;
        } finally {
            bitmap.recycle();
        }
    }

    /** 把截图结果转成可读像素的位图 */
    private Bitmap toBitmap(AccessibilityService.ScreenshotResult result) {
        HardwareBuffer buffer = result.getHardwareBuffer();
        Bitmap hardware = null;
        try {
            hardware = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
            return hardware == null ? null : hardware.copy(Bitmap.Config.ARGB_8888, false);
        } finally {
            if (hardware != null) {
                hardware.recycle();
            }
            buffer.close();
        }
    }

    /**
     * 点击跳过，并在关闭动画后回看一帧。
     *
     * @param delayMs 延迟多久再点击，用于卡在「广告可点击」的第一时间
     */
    private void clickAndVerify(Bitmap bitmap, long delayMs) {
        int x = Math.round(bitmap.getWidth() * TAP_X);
        int y = Math.round(bitmap.getHeight() * TAP_Y);
        tapCount++;
        handler.postDelayed(() -> {
            boolean clicked = tap(x, y);
            Log.d(TAG, "tap(" + x + "," + y + ") at +"
                    + (SystemClock.uptimeMillis() - adSeenAt) + "ms"
                    + " clicked=" + clicked + " count=" + tapCount);
            if (clicked && tapCount < MAX_TAPS) {
                handler.postDelayed(this::verify, VERIFY_DELAY_MS);
            }
        }, delayMs);
    }

    /** 点击后回看：广告已消失就结束，仍在就补点一次 */
    private void verify() {
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.getMainExecutor(),
                new AccessibilityService.TakeScreenshotCallback() {
                    @Override
                    public void onSuccess(AccessibilityService.ScreenshotResult result) {
                        Bitmap bitmap = toBitmap(result);
                        if (bitmap == null) {
                            running = false;
                            return;
                        }
                        try {
                            AdFrameDetector.Result frame = detect(bitmap);
                            boolean stillAd = frame != null && AdFrameDetector.isCandidate(frame);
                            Log.d(TAG, "verify at +" + (SystemClock.uptimeMillis() - adSeenAt)
                                    + "ms stillAd=" + stillAd);
                            if (!stillAd) {
                                running = false;
                                return;
                            }
                            clickAndVerify(bitmap, 0L);
                        } finally {
                            bitmap.recycle();
                        }
                    }

                    @Override
                    public void onFailure(int errorCode) {
                        running = false;
                    }
                });
    }

    /** 截取「跳过」区域并交给判定器分析 */
    private AdFrameDetector.Result detect(Bitmap bitmap) {
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int left = Math.round(width * REGION_LEFT);
        int top = Math.round(height * REGION_TOP);
        int right = Math.min(width, Math.round(width * REGION_RIGHT));
        int bottom = Math.min(height, Math.round(height * REGION_BOTTOM));
        int regionWidth = right - left;
        int regionHeight = bottom - top;
        if (regionWidth <= 0 || regionHeight <= 0) {
            return null;
        }
        int[] pixels = new int[regionWidth * regionHeight];
        bitmap.getPixels(pixels, 0, regionWidth, left, top, regionWidth, regionHeight);
        AdFrameDetector.Result result = AdFrameDetector.analyze(pixels, regionWidth, regionHeight);
        Log.d(TAG, "text=" + result.textPixels + " bgLuma=" + result.backgroundLuma
                + " box=[" + (left + result.left) + "," + (top + result.top)
                + "][" + (left + result.right) + "," + (top + result.bottom) + "]");
        return result;
    }

    /** 在指定坐标点击一次 */
    private boolean tap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0L, 50L))
                .build();
        return service.dispatchGesture(gesture, null, null);
    }
}
