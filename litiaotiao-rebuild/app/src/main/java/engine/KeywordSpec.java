package engine;

/**
 * 关键词匹配参数：原文、小写形式与文本/描述两个长度上限。
 */
public final class KeywordSpec {

    /** 关键词原文 */
    public final String keyword;

    /** 关键词小写形式，用于忽略大小写比较 */
    public final String lowerCaseKeyword;

    /** 文本长度上限 */
    public final int maxTextLength;

    /** 描述长度上限 */
    public final int maxDescriptionLength;

    public KeywordSpec(int maxTextLength, int maxDescriptionLength, String keyword) {
        this.keyword = keyword;
        this.lowerCaseKeyword = keyword.toLowerCase();
        this.maxTextLength = maxTextLength;
        this.maxDescriptionLength = maxDescriptionLength;
    }
}
