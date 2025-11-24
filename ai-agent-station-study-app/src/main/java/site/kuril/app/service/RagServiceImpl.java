package site.kuril.app.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import site.kuril.api.IRagService;
import site.kuril.api.dto.RagUploadRequest;
import site.kuril.api.response.RagUploadResponse;
import site.kuril.domain.rag.model.entity.RagUploadEntity;
import site.kuril.domain.rag.service.IRagDomainService;
import site.kuril.infrastructure.dao.IAiClientRagOrderDao;
import site.kuril.infrastructure.dao.po.AiClientRagOrder;

import javax.annotation.Resource;

/**
 * RAG服务实现
 * 
 * @author Kuril
 */
@Slf4j
@Service
public class RagServiceImpl implements IRagService {

    @Resource
    private IRagDomainService ragDomainService;

    @Resource
    private IAiClientRagOrderDao aiClientRagOrderDao;

    @Override
    public RagUploadResponse uploadDocument(MultipartFile file, RagUploadRequest request) {
        try {
            // 参数验证
            if (file == null || file.isEmpty()) {
                return RagUploadResponse.failure("1001", "文件不能为空");
            }

            if (request.getRagName() == null || request.getRagName().isEmpty()) {
                return RagUploadResponse.failure("1002", "知识库名称不能为空");
            }

            if (request.getKnowledgeTag() == null || request.getKnowledgeTag().isEmpty()) {
                return RagUploadResponse.failure("1003", "知识标签不能为空");
            }

            // 文件大小限制（50MB）
            if (file.getSize() > 50 * 1024 * 1024) {
                return RagUploadResponse.failure("1004", "文件大小不能超过50MB");
            }

            log.info("接收到RAG文档上传请求: ragName={}, knowledgeTag={}, fileName={}, fileSize={}",
                    request.getRagName(), request.getKnowledgeTag(), 
                    file.getOriginalFilename(), file.getSize());

            // 转换为领域实体
            RagUploadEntity entity = RagUploadEntity.builder()
                    .ragId(request.getRagId())
                    .ragName(request.getRagName())
                    .knowledgeTag(request.getKnowledgeTag())
                    .chunkSize(request.getChunkSize())
                    .chunkOverlap(request.getChunkOverlap())
                    .status(request.getStatus())
                    .description(request.getDescription())
                    .build();

            // 调用领域服务处理
            RagUploadEntity result = ragDomainService.processDocumentUpload(file, entity);

            // 构建响应
            return RagUploadResponse.success(
                    result.getRagId(),
                    result.getRagName(),
                    result.getKnowledgeTag(),
                    result.getDocumentCount(),
                    result.getChunkCount(),
                    result.getProcessingTime()
            );

        } catch (Exception e) {
            log.error("RAG文档上传失败: {}", e.getMessage(), e);
            return RagUploadResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }

    @Override
    public Boolean deleteRag(String ragId) {
        try {
            if (ragId == null || ragId.isEmpty()) {
                log.warn("删除知识库失败：ragId为空");
                return false;
            }

            return ragDomainService.deleteRag(ragId);

        } catch (Exception e) {
            log.error("删除知识库失败: ragId={}, error={}", ragId, e.getMessage(), e);
            return false;
        }
    }

    @Override
    public RagUploadResponse getRagInfo(String ragId) {
        try {
            if (ragId == null || ragId.isEmpty()) {
                return RagUploadResponse.failure("1005", "知识库ID不能为空");
            }

            AiClientRagOrder ragOrder = aiClientRagOrderDao.queryByRagId(ragId);
            if (ragOrder == null) {
                return RagUploadResponse.failure("1006", "知识库不存在");
            }

            return RagUploadResponse.builder()
                    .success(true)
                    .code("0000")
                    .message("查询成功")
                    .ragId(ragOrder.getRagId())
                    .ragName(ragOrder.getRagName())
                    .knowledgeTag(ragOrder.getKnowledgeTag())
                    .build();

        } catch (Exception e) {
            log.error("查询知识库信息失败: ragId={}, error={}", ragId, e.getMessage(), e);
            return RagUploadResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }
}
