package engine;

import java.util.List;

/**
 * 点击目标描述：候选文本列表、动作名与重复次数。
 */
public final class ClickTarget {

    /** 候选节点文本 */
    public final List<String> idList;

    /** 动作名（节点文本或 GLOBAL_ACTION_* ） */
    public final String action;

    /** 触发次数 */
    public final int actionTimes;

    public ClickTarget(List<String> idList, String action, int actionTimes) {
        this.idList = idList;
        this.action = action;
        this.actionTimes = actionTimes;
    }

    @Override
    public String toString() {
        return "ClickTarget{idList=" + this.idList + ", action='" + this.action + "', actionTimes=" + this.actionTimes + '}';
    }
}
