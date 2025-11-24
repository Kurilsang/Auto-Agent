package site.kuril.domain.rag.model.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * RAG上传实体
 * 
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RagUploadEntity {

    /**
     * 知识库ID
     */
    private String ragId;

    /**
     * 知识库名称
     */
    private String ragName;

    /**
     * 知识标签
     */
    private String knowledgeTag;

    /**
     * 切片大小
     */
    private Integer chunkSize;

    /**
     * 切片重叠
     */
    private Integer chunkOverlap;

    /**
     * 状态
     */
    private Integer status;

    /**
     * 描述
     */
    private String description;

    /**
     * 文档数量
     */
    private Integer documentCount;

    /**
     * 切片数量
     */
    private Integer chunkCount;

    /**
     * 处理耗时
     */
    private Long processingTime;

    /**
     * 创建时间
     */
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    private LocalDateTime updateTime;
}
