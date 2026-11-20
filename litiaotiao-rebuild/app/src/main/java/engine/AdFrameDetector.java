package engine;

/**
 * 小程序开屏广告帧判定：只看「跳过」区域内的文字像素。
 *
 * <p>Rule:
 * <ul>
 *   <li>先估计区域底色亮度（取四周边缘像素的中位数），再看每个像素与底色的亮度差；</li>
 *   <li>亮度差超过 {@link #CONTRAST_THRESHOLD} 的像素算作文字像素，深浅两种底色都适用；</li>
 *   <li>文字像素数需落在 {@link #MIN_TEXT_PIXELS}~{@link #MAX_TEXT_PIXELS}，外接框符合单行文字形状；</li>
 *   <li>连续两帧的文字位置与数量接近才认定是同一块文字（{@link #isConsistent}），避免照片噪点误判。</li>
 * </ul>
 *
 * <p>用「与底色的对比度」而不是「白/黑」判定，黄字、浅灰字、照片背景上的白字都能覆盖；
 * 纯白加载页、纯色标题栏因为没有对比度像素而自然被排除。
 */
public final class AdFrameDetector {

    /** 文字像素与底色的最小亮度差 */
    private static final int CONTRAST_THRESHOLD = 90;

    /** 文字像素数下限 */
    public static final int MIN_TEXT_PIXELS = 800;

    /** 文字像素数上限 */
    public static final int MAX_TEXT_PIXELS = 6000;

    /** 文字外接框宽度范围（单行文字） */
    private static final int MIN_TEXT_WIDTH = 60;
    private static final int MAX_TEXT_WIDTH = 520;

    /** 文字外接框高度范围 */
    private static final int MIN_TEXT_HEIGHT = 12;
    private static final int MAX_TEXT_HEIGHT = 64;

    /** 相邻两帧允许的位置偏移（像素） */
    private static final int CONSISTENT_SHIFT = 8;

    /** 相邻两帧允许的尺寸差异（像素） */
    private static final int CONSISTENT_SIZE = 16;

    private AdFrameDetector() {
    }

    /** 判定结果：文字像素数、底色亮度与文字外接框 */
    public static final class Result {

        /** 文字像素数 */
        public final int textPixels;

        /** 估计的底色亮度（0~255） */
        public final int backgroundLuma;

        /** 文字外接框（相对区域左上角），无文字时为 -1 */
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        Result(int textPixels, int backgroundLuma, int left, int top, int right, int bottom) {
            this.textPixels = textPixels;
            this.backgroundLuma = backgroundLuma;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        /** 外接框宽度 */
        public int width() {
            return textPixels == 0 ? 0 : right - left + 1;
        }

        /** 外接框高度 */
        public int height() {
            return textPixels == 0 ? 0 : bottom - top + 1;
        }
    }

    /**
     * 分析一块区域。
     *
     * @param pixels 区域像素（ARGB）
     * @param width  区域宽
     * @param height 区域高
     * @return 判定结果
     */
    public static Result analyze(int[] pixels, int width, int height) {
        if (pixels == null || width <= 0 || height <= 0) {
            return new Result(0, 0, -1, -1, -1, -1);
        }
        int backgroundLuma = estimateBackgroundLuma(pixels, width, height);
        int minX = width;
        int minY = height;
        int maxX = -1;
        int maxY = -1;
        int textPixels = 0;
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                int luma = luma(pixels[row * width + column]);
                if (Math.abs(luma - backgroundLuma) < CONTRAST_THRESHOLD) {
                    continue;
                }
                textPixels++;
                minX = Math.min(minX, column);
                maxX = Math.max(maxX, column);
                minY = Math.min(minY, row);
                maxY = Math.max(maxY, row);
            }
        }
        return new Result(textPixels, backgroundLuma, minX, minY, maxX, maxY);
    }

    /**
     * 是否为候选广告帧（数量与外接框都符合单行文字）。
     *
     * @param result {@link #analyze} 的结果
     * @return 符合返回 true
     */
    public static boolean isCandidate(Result result) {
        if (result == null || result.textPixels < MIN_TEXT_PIXELS
                || result.textPixels > MAX_TEXT_PIXELS) {
            return false;
        }
        int boxWidth = result.width();
        int boxHeight = result.height();
        return boxWidth >= MIN_TEXT_WIDTH && boxWidth <= MAX_TEXT_WIDTH
                && boxHeight >= MIN_TEXT_HEIGHT && boxHeight <= MAX_TEXT_HEIGHT;
    }

    /**
     * 两帧是否描述同一块文字（位置、尺寸、像素数都接近）。
     *
     * @param previous 上一帧结果
     * @param current  当前帧结果
     * @return 一致返回 true
     */
    public static boolean isConsistent(Result previous, Result current) {
        if (!isCandidate(previous) || !isCandidate(current)) {
            return false;
        }
        if (Math.abs(previous.left - current.left) > CONSISTENT_SHIFT
                || Math.abs(previous.top - current.top) > CONSISTENT_SHIFT
                || Math.abs(previous.width() - current.width()) > CONSISTENT_SIZE
                || Math.abs(previous.height() - current.height()) > CONSISTENT_SIZE) {
            return false;
        }
        int tolerance = Math.max(200, previous.textPixels / 2);
        return Math.abs(previous.textPixels - current.textPixels) <= tolerance;
    }

    /** 取区域四边像素亮度中位数作为底色估计，避免被中间的文字影响 */
    private static int estimateBackgroundLuma(int[] pixels, int width, int height) {
        int band = Math.max(2, Math.min(width, height) / 24);
        int capacity = 2 * (width + height) * band;
        int[] samples = new int[capacity];
        int count = 0;
        for (int row = 0; row < height; row++) {
            boolean borderRow = row < band || row >= height - band;
            for (int column = 0; column < width; column++) {
                if (!borderRow && column >= band && column < width - band) {
                    continue;
                }
                if (count < capacity) {
                    samples[count++] = luma(pixels[row * width + column]);
                }
            }
        }
        if (count == 0) {
            return 0;
        }
        java.util.Arrays.sort(samples, 0, count);
        return samples[count / 2];
    }

    /** 像素亮度（ITU-R BT.601） */
    private static int luma(int pixel) {
        int red = (pixel >> 16) & 0xFF;
        int green = (pixel >> 8) & 0xFF;
        int blue = pixel & 0xFF;
        return (red * 299 + green * 587 + blue * 114) / 1000;
    }
}
