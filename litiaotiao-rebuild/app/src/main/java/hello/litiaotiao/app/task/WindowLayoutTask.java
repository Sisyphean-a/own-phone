package hello.litiaotiao.app.task;

import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.List;

/**
 * 按「布局指纹」找节点：用一串 (drawingOrder, childCount) 描述从根到目标的路径。
 * 这类规则不依赖文本，适合没有文字的开屏广告。
 */
public final class WindowLayoutTask extends NodeTask {

    /** 从根到目标的层级指纹 */
    private final List<int[]> layoutPath;

    public WindowLayoutTask(hello.litiaotiao.app.LttService service, JSONObject rule, List<int[]> layoutPath) {
        super(service, rule);
        this.layoutPath = layoutPath;
        this.filterDefault = false;
    }

    @Override
    public AccessibilityNodeInfo postProcess(AccessibilityNodeInfo node) {
        return node;
    }

    @Override
    public AccessibilityNodeInfo findTargetNode(AccessibilityNodeInfo root) {
        if (root == null || root.getChildCount() == 0 || !isSamePackage(root)) {
            return null;
        }
        ArrayDeque<Object[]> queue = new ArrayDeque<>();
        queue.add(new Object[]{root, 0});
        while (!queue.isEmpty() && !cancelled) {
            Object[] current = queue.poll();
            AccessibilityNodeInfo node = (AccessibilityNodeInfo) current[0];
            int depth = (Integer) current[1];
            int[] expected = layoutPath.get(depth);
            if (node.getDrawingOrder() != expected[0] || node.getChildCount() != expected[1]) {
                continue;
            }
            if (depth == layoutPath.size() - 1) {
                return node;
            }
            for (int index = 0; index < node.getChildCount(); index++) {
                AccessibilityNodeInfo child = node.getChild(index);
                if (child != null) {
                    queue.add(new Object[]{child, depth + 1});
                }
            }
        }
        return null;
    }

    private boolean isSamePackage(AccessibilityNodeInfo node) {
        CharSequence packageName = node.getPackageName();
        return packageName != null && packageName.toString().equals(this.packageName);
    }
}
