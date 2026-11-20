package engine;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 广告帧判定：覆盖不同底色与文字颜色的组合，以及两帧一致性。
 */
public class AdFrameDetectorTest {

    /** 区域尺寸：与真机 1080×2400 上的「跳过」区域一致 */
    private static final int WIDTH = 370;
    private static final int HEIGHT = 110;

    /** 生成一块纯色区域 */
    private static int[] fill(int color) {
        int[] pixels = new int[WIDTH * HEIGHT];
        java.util.Arrays.fill(pixels, color);
        return pixels;
    }

    /**
     * 在指定矩形内画竖条纹模拟文字。
     *
     * @param period 笔画周期，覆盖率约为 1/period（真机文字覆盖率约 5%）
     */
    private static void drawText(int[] pixels, int left, int top, int right, int bottom,
                                 int color, int period) {
        for (int row = top; row <= bottom; row++) {
            for (int column = left; column <= right; column++) {
                if ((column - left) % period == 0) {
                    pixels[row * WIDTH + column] = color;
                }
            }
        }
    }

    /** 在深色底上画一块文字并返回判定结果 */
    private static AdFrameDetector.Result textOn(int background, int textColor, int period) {
        int[] pixels = fill(background);
        drawText(pixels, 0, 48, 347, 82, textColor, period);
        return AdFrameDetector.analyze(pixels, WIDTH, HEIGHT);
    }

    @Test
    public void whiteTextOnDarkBackgroundIsCandidate() {
        AdFrameDetector.Result result = textOn(0xFF202020, 0xFFFFFFFF, 6);
        assertTrue(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void darkTextOnLightBackgroundIsCandidate() {
        AdFrameDetector.Result result = textOn(0xFFFFFFFF, 0xFF111111, 6);
        assertTrue(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void yellowTextOnDarkBackgroundIsCandidate() {
        AdFrameDetector.Result result = textOn(0xFF202020, 0xFFFFD640, 6);
        assertTrue(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void grayTextOnDarkBackgroundIsCandidate() {
        AdFrameDetector.Result result = textOn(0xFF202020, 0xFFB4B4B4, 6);
        assertTrue(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void pureWhiteRegionIsNotCandidate() {
        AdFrameDetector.Result result = AdFrameDetector.analyze(fill(0xFFFFFFFF), WIDTH, HEIGHT);
        assertFalse(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void pureDarkRegionIsNotCandidate() {
        AdFrameDetector.Result result = AdFrameDetector.analyze(fill(0xFF101010), WIDTH, HEIGHT);
        assertFalse(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void noisyPhotoBackgroundIsNotCandidate() {
        // 模拟照片底：大面积高对比噪点，外接框铺满整块区域
        int[] pixels = new int[WIDTH * HEIGHT];
        java.util.Random random = new java.util.Random(7);
        for (int index = 0; index < pixels.length; index++) {
            pixels[index] = random.nextBoolean() ? 0xFFF0F0F0 : 0xFF202020;
        }
        AdFrameDetector.Result result = AdFrameDetector.analyze(pixels, WIDTH, HEIGHT);
        assertFalse(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void singleWideLineIsNotCandidate() {
        int[] pixels = fill(0xFF202020);
        drawText(pixels, 20, 50, 340, 54, 0xFFFFFFFF, 6);
        AdFrameDetector.Result result = AdFrameDetector.analyze(pixels, WIDTH, HEIGHT);
        assertFalse(AdFrameDetector.isCandidate(result));
    }

    @Test
    public void sameTextOnTwoFramesIsConsistent() {
        AdFrameDetector.Result first = textOn(0xFF202020, 0xFFFFFFFF, 6);
        AdFrameDetector.Result second = textOn(0xFF1A1A1A, 0xFFFFFFFF, 6);
        assertTrue(AdFrameDetector.isConsistent(first, second));
    }

    @Test
    public void shiftedTextIsNotConsistent() {
        int[] pixels = fill(0xFF202020);
        drawText(pixels, 0, 48, 347, 82, 0xFFFFFFFF, 6);
        AdFrameDetector.Result first = AdFrameDetector.analyze(pixels, WIDTH, HEIGHT);

        int[] shifted = fill(0xFF202020);
        drawText(shifted, 0, 85, 347, 108, 0xFFFFFFFF, 6);
        AdFrameDetector.Result second = AdFrameDetector.analyze(shifted, WIDTH, HEIGHT);

        assertFalse(AdFrameDetector.isConsistent(first, second));
    }

    @Test
    public void differentDensityIsNotConsistent() {
        AdFrameDetector.Result dense = textOn(0xFF202020, 0xFFFFFFFF, 2);
        AdFrameDetector.Result sparse = textOn(0xFF202020, 0xFFFFFFFF, 8);
        assertFalse(AdFrameDetector.isConsistent(dense, sparse));
    }
}
