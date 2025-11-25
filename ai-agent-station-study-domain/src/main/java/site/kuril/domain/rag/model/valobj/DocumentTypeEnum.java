package site.kuril.domain.rag.model.valobj;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 文档类型枚举
 * 由大模型分析文档内容后返回
 * 
 * @author Kuril
 */
@Getter
@AllArgsConstructor
public enum DocumentTypeEnum {

    /**
     * 小说类型 - 使用句末切割或段落切割
     */
    NOVEL("NOVEL", "小说", "适用于小说、故事等叙事性文本，按句末或段落切割"),

    /**
     * 技术文档类型 - 使用段落切割
     */
    TECHNICAL_DOC("TECHNICAL_DOC", "技术文档", "适用于技术文档、教程等，按段落切割保持逻辑完整性"),

    /**
     * 日志类型 - 使用行级切割
     */
    LOG("LOG", "日志", "适用于应用日志、系统日志等，按行切割每条日志独立"),

    /**
     * 代码类型 - 使用智能切片
     */
    CODE("CODE", "代码", "适用于源代码文件，按语义块智能切割"),

    /**
     * 对话记录类型 - 使用行级切割
     */
    CONVERSATION("CONVERSATION", "对话记录", "适用于聊天记录、问答记录等，按对话单元切割"),

    /**
     * 表格数据类型 - 使用行级切割
     */
    TABLE_DATA("TABLE_DATA", "表格数据", "适用于CSV、Excel等表格数据，按行切割"),

    /**
     * 普通文章类型 - 使用段落切割
     */
    ARTICLE("ARTICLE", "普通文章", "适用于新闻、博客等普通文章，按段落切割"),

    /**
     * 其他未知类型 - 使用智能切片
     */
    OTHER("OTHER", "其他", "未能识别的类型，使用默认智能切片策略");

    /**
     * 枚举编码
     */
    private final String code;

    /**
     * 枚举名称
     */
    private final String name;

    /**
     * 描述
     */
    private final String description;

    /**
     * 根据编码获取枚举
     */
    public static DocumentTypeEnum getByCode(String code) {
        if (code == null || code.isEmpty()) {
            return OTHER;
        }
        for (DocumentTypeEnum type : values()) {
            if (type.getCode().equalsIgnoreCase(code.trim())) {
                return type;
            }
        }
        return OTHER;
    }

    /**
     * 获取所有枚举的定义描述（用于提示词）
     */
    public static String getAllTypeDefinitions() {
        StringBuilder sb = new StringBuilder();
        sb.append("文档类型枚举定义（严格按照以下枚举返回）：\n");
        for (DocumentTypeEnum type : values()) {
            sb.append(String.format("- %s: %s (%s)\n", type.getCode(), type.getName(), type.getDescription()));
        }
        return sb.toString();
    }
}
