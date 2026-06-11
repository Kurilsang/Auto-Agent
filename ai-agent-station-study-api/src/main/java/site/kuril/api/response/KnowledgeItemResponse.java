package site.kuril.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 知识库Q&A条目响应DTO
 *
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KnowledgeItemResponse {

    /**
     * 是否成功
     */
    private Boolean success;

    /**
     * 响应码
     */
    private String code;

    /**
     * 响应消息
     */
    private String message;

    /**
     * 知识条目ID
     */
    private String kbId;

    /**
     * 关联的知识库ID
     */
    private String ragId;

    /**
     * 问题
     */
    private String question;

    /**
     * 答案
     */
    private String answer;

    /**
     * 标签
     */
    private String tags;

    /**
     * 状态
     */
    private Integer status;

    /**
     * 同步状态
     */
    private Integer syncStatus;

    /**
     * 知识条目列表
     */
    private List<KnowledgeItemResponse> items;

    /**
     * 总数
     */
    private Integer total;

    /**
     * 创建成功响应
     */
    public static KnowledgeItemResponse success(String kbId, String message) {
        return KnowledgeItemResponse.builder()
                .success(true)
                .code("0000")
                .message(message)
                .kbId(kbId)
                .build();
    }

    /**
     * 创建失败响应
     */
    public static KnowledgeItemResponse failure(String code, String message) {
        return KnowledgeItemResponse.builder()
                .success(false)
                .code(code)
                .message(message)
                .build();
    }
}
