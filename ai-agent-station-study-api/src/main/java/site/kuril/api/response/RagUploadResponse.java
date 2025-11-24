package site.kuril.api.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * RAG文档上传响应DTO
 * 
 * @author Kuril
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RagUploadResponse {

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
     * 文档数量
     */
    private Integer documentCount;

    /**
     * 切片数量
     */
    private Integer chunkCount;

    /**
     * 处理耗时（毫秒）
     */
    private Long processingTime;

    /**
     * 创建成功响应
     */
    public static RagUploadResponse success(String ragId, String ragName, String knowledgeTag, 
                                           int documentCount, int chunkCount, long processingTime) {
        return RagUploadResponse.builder()
                .success(true)
                .code("0000")
                .message("文档上传成功")
                .ragId(ragId)
                .ragName(ragName)
                .knowledgeTag(knowledgeTag)
                .documentCount(documentCount)
                .chunkCount(chunkCount)
                .processingTime(processingTime)
                .build();
    }

    /**
     * 创建失败响应
     */
    public static RagUploadResponse failure(String code, String message) {
        return RagUploadResponse.builder()
                .success(false)
                .code(code)
                .message(message)
                .build();
    }
}
