package site.kuril.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 知识库Q&A条目请求DTO
 *
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KnowledgeItemRequest {

    /**
     * 知识条目ID（新增时可不传，自动生成UUID；编辑时必传）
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
     * 标签（逗号分隔）
     */
    private String tags;

    /**
     * 状态(0:禁用,1:启用)
     */
    private Integer status;
}
