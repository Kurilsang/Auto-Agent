package site.kuril.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * RAG文档上传请求DTO
 * 
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RagUploadRequest {

    /**
     * 知识库ID（可选，不传则自动生成）
     */
    private String ragId;

    /**
     * 知识库名称
     */
    private String ragName;

    /**
     * 知识标签（用于检索时过滤）
     */
    private String knowledgeTag;

    /**
     * 切片大小（token数量，默认800）
     */
    private Integer chunkSize;

    /**
     * 切片重叠大小（token数量，默认0）
     */
    private Integer chunkOverlap;

    /**
     * 是否启用（0:禁用, 1:启用，默认1）
     */
    private Integer status;

    /**
     * 描述信息
     */
    private String description;
}
