package site.kuril.domain.rag.service;

import org.springframework.web.multipart.MultipartFile;
import site.kuril.domain.rag.model.entity.RagUploadEntity;

/**
 * RAG领域服务接口
 * 
 * @author Kuril
 */
public interface IRagDomainService {

    /**
     * 处理文档上传
     * 
     * @param file 上传的文件
     * @param entity 上传实体
     * @return 处理结果
     */
    RagUploadEntity processDocumentUpload(MultipartFile file, RagUploadEntity entity);

    /**
     * 删除知识库
     * 
     * @param ragId 知识库ID
     * @return 是否删除成功
     */
    Boolean deleteRag(String ragId);
}
