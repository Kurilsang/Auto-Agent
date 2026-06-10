package site.kuril.infrastructure.dao.po;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AiConversationMessage {

    /**
     * 主键ID
     */
    private Long id;

    /**
     * 对话ID
     */
    private String conversationId;

    /**
     * 角色：user / ai
     */
    private String role;

    /**
     * 消息类型（analysis/execution/supervision/summary/error/complete 等）
     */
    private String messageType;

    /**
     * 子类型
     */
    private String subType;

    /**
     * 消息内容
     */
    private String content;

    /**
     * 步骤序号
     */
    private Integer step;

    /**
     * 消息顺序号
     */
    private Integer sequence;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;
}
