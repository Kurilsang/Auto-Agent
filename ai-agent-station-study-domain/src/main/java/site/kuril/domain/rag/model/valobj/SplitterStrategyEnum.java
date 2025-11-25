package site.kuril.domain.rag.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 切片策略枚举
 * 
 * @author Kuril
 */
@Getter
@AllArgsConstructor
public enum SplitterStrategyEnum {

    /**
     * 段落切割 - 按段落分割，适用于文章、技术文档
     */
    PARAGRAPH("PARAGRAPH", "段落切割", "按段落边界切割，保持段落完整性"),

    /**
     * 句末切割 - 按句子分割，适用于小说
     */
    SENTENCE("SENTENCE", "句末切割", "按句子边界切割，保持句子完整性"),

    /**
     * 行级切割 - 按行分割，适用于日志、表格
     */
    LINE("LINE", "行级切割", "按行切割，每行作为一个独立片段"),

    /**
     * 智能切片 - 按Token智能分割，适用于代码、其他类型
     */
    TOKEN("TOKEN", "智能切片", "按Token数量智能切割，保持语义完整性");

    private final String code;
    private final String name;
    private final String description;

    /**
     * 根据文档类型获取推荐的切片策略
     */
    public static SplitterStrategyEnum getStrategyByDocumentType(DocumentTypeEnum documentType) {
        return switch (documentType) {
            case NOVEL -> SENTENCE;
            case TECHNICAL_DOC, ARTICLE -> PARAGRAPH;
            case LOG, CONVERSATION, TABLE_DATA -> LINE;
            case CODE, OTHER -> TOKEN;
        };
    }
}
