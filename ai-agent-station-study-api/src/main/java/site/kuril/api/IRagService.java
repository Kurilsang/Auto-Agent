package site.kuril.api;

import org.springframework.web.multipart.MultipartFile;
import site.kuril.api.dto.RagUploadRequest;
import site.kuril.api.response.RagUploadResponse;

/**
 * RAG服务接口
 * 提供RAG文档上传、管理等功能
 * 
 * @author Kuril
 */
public interface IRagService {

    /**
     * 上传RAG文档
     * 
     * @param file 文档文件（支持PDF、Word、TXT等格式）
     * @param request 上传请求参数
     * @return 上传响应结果
     */
    RagUploadResponse uploadDocument(MultipartFile file, RagUploadRequest request);

    /**
     * 删除RAG知识库
     * 
     * @param ragId 知识库ID
     * @return 是否删除成功
     */
    Boolean deleteRag(String ragId);

    /**
     * 查询RAG知识库信息
     * 
     * @param ragId 知识库ID
     * @return 知识库信息
     */
    RagUploadResponse getRagInfo(String ragId);
}
