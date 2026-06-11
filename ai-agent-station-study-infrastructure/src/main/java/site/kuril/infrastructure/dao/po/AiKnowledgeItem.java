package site.kuril.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 知识库Q&A条目PO
 *
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AiKnowledgeItem {

    /**
     * 主键ID
     */
    private Long id;

    /**
     * 知识条目ID（UUID）
     */
    private String kbId;

    /**
     * 关联的知识库ID
     */
    private String ragId;

    /**
     * 用户ID（实现用户隔离）
     */
    private Long userId;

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

    /**
     * 同步到pgvector状态(0:未同步,1:已同步,2:已修改)
     */
    private Integer syncStatus;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
