package site.kuril.app.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import site.kuril.api.IRagService;
import site.kuril.api.dto.KnowledgeItemRequest;
import site.kuril.api.dto.RagUploadRequest;
import site.kuril.api.response.KnowledgeItemResponse;
import site.kuril.api.response.RagUploadResponse;
import site.kuril.domain.rag.model.entity.RagUploadEntity;
import site.kuril.domain.rag.service.IRagDomainService;
import site.kuril.infrastructure.dao.IAiClientRagOrderDao;
import site.kuril.infrastructure.dao.IAiKnowledgeItemDao;
import site.kuril.infrastructure.dao.po.AiClientRagOrder;
import site.kuril.infrastructure.dao.po.AiKnowledgeItem;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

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

    @Resource
    private IAiKnowledgeItemDao aiKnowledgeItemDao;

    @Resource
    @Qualifier("pgVectorJdbcTemplate")
    private JdbcTemplate pgVectorJdbcTemplate;

    @Resource
    @Qualifier("vectorStore")
    private VectorStore vectorStore;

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

    // ==================== 知识库Q&A管理 ====================

    @Override
    public KnowledgeItemResponse addKnowledgeItem(KnowledgeItemRequest request, Long userId) {
        try {
            if (request.getQuestion() == null || request.getQuestion().isEmpty()) {
                return KnowledgeItemResponse.failure("2001", "问题不能为空");
            }
            if (request.getAnswer() == null || request.getAnswer().isEmpty()) {
                return KnowledgeItemResponse.failure("2002", "答案不能为空");
            }

            String kbId = UUID.randomUUID().toString().replace("-", "");
            AiKnowledgeItem item = AiKnowledgeItem.builder()
                    .kbId(kbId)
                    .ragId(request.getRagId())
                    .userId(userId)
                    .question(request.getQuestion())
                    .answer(request.getAnswer())
                    .tags(request.getTags())
                    .status(request.getStatus() != null ? request.getStatus() : 1)
                    .syncStatus(0) // 未同步
                    .createTime(LocalDateTime.now())
                    .updateTime(LocalDateTime.now())
                    .build();

            aiKnowledgeItemDao.insert(item);
            log.info("新增知识条目成功: userId={}, kbId={}", userId, kbId);

            return KnowledgeItemResponse.success(kbId, "新增成功");

        } catch (Exception e) {
            log.error("新增知识条目失败: {}", e.getMessage(), e);
            return KnowledgeItemResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }

    @Override
    public KnowledgeItemResponse updateKnowledgeItem(KnowledgeItemRequest request, Long userId) {
        try {
            if (request.getKbId() == null || request.getKbId().isEmpty()) {
                return KnowledgeItemResponse.failure("2003", "知识条目ID不能为空");
            }

            AiKnowledgeItem existing = aiKnowledgeItemDao.queryByKbId(request.getKbId(), userId);
            if (existing == null) {
                return KnowledgeItemResponse.failure("2004", "知识条目不存在或无权操作");
            }

            AiKnowledgeItem item = AiKnowledgeItem.builder()
                    .kbId(request.getKbId())
                    .userId(userId)
                    .question(request.getQuestion() != null ? request.getQuestion() : existing.getQuestion())
                    .answer(request.getAnswer() != null ? request.getAnswer() : existing.getAnswer())
                    .tags(request.getTags() != null ? request.getTags() : existing.getTags())
                    .status(request.getStatus() != null ? request.getStatus() : existing.getStatus())
                    .syncStatus(2) // 已修改，待重新同步
                    .updateTime(LocalDateTime.now())
                    .build();

            aiKnowledgeItemDao.updateByKbId(item);
            log.info("编辑知识条目成功: userId={}, kbId={}", userId, request.getKbId());

            return KnowledgeItemResponse.success(request.getKbId(), "编辑成功");

        } catch (Exception e) {
            log.error("编辑知识条目失败: {}", e.getMessage(), e);
            return KnowledgeItemResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }

    @Override
    public KnowledgeItemResponse deleteKnowledgeItem(String kbId, Long userId) {
        try {
            if (kbId == null || kbId.isEmpty()) {
                return KnowledgeItemResponse.failure("2003", "知识条目ID不能为空");
            }

            aiKnowledgeItemDao.deleteByKbId(kbId, userId);
            log.info("删除知识条目成功: userId={}, kbId={}", userId, kbId);

            return KnowledgeItemResponse.success(kbId, "删除成功");

        } catch (Exception e) {
            log.error("删除知识条目失败: {}", e.getMessage(), e);
            return KnowledgeItemResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }

    @Override
    public KnowledgeItemResponse listKnowledgeItems(String ragId, Long userId) {
        try {
            List<AiKnowledgeItem> items;
            if (ragId != null && !ragId.isEmpty()) {
                items = aiKnowledgeItemDao.queryByRagId(ragId, userId);
            } else {
                items = aiKnowledgeItemDao.queryAll(userId);
            }

            List<KnowledgeItemResponse> itemResponses = new ArrayList<>();
            for (AiKnowledgeItem item : items) {
                itemResponses.add(KnowledgeItemResponse.builder()
                        .kbId(item.getKbId())
                        .ragId(item.getRagId())
                        .question(item.getQuestion())
                        .answer(item.getAnswer())
                        .tags(item.getTags())
                        .status(item.getStatus())
                        .syncStatus(item.getSyncStatus())
                        .build());
            }

            return KnowledgeItemResponse.builder()
                    .success(true)
                    .code("0000")
                    .message("查询成功")
                    .items(itemResponses)
                    .total(itemResponses.size())
                    .build();

        } catch (Exception e) {
            log.error("查询知识条目列表失败: {}", e.getMessage(), e);
            return KnowledgeItemResponse.failure("5000", "服务器内部错误: " + e.getMessage());
        }
    }

    @Override
    public KnowledgeItemResponse syncToPgVector(String ragId, Long userId) {
        try {
            List<AiKnowledgeItem> items;
            if (ragId != null && !ragId.isEmpty()) {
                items = aiKnowledgeItemDao.queryByRagId(ragId, userId);
            } else {
                // 同步当前用户所有未同步或已修改的条目
                items = aiKnowledgeItemDao.queryBySyncStatus(0, userId);
                items.addAll(aiKnowledgeItemDao.queryBySyncStatus(2, userId));
            }

            if (items.isEmpty()) {
                return KnowledgeItemResponse.builder()
                        .success(true)
                        .code("0000")
                        .message("没有需要同步的数据")
                        .total(0)
                        .build();
            }

            int syncedCount = 0;
            for (AiKnowledgeItem item : items) {
                if (item.getStatus() != null && item.getStatus() == 0) {
                    // 禁用的条目从pgvector中删除
                    try {
                        pgVectorJdbcTemplate.update(
                                "DELETE FROM public.vector_store_openai WHERE metadata->>'kb_id' = ? AND metadata->>'user_id' = ?",
                                item.getKbId(), String.valueOf(item.getUserId())
                        );
                        aiKnowledgeItemDao.updateSyncStatus(item.getKbId(), 1);
                        syncedCount++;
                    } catch (Exception e) {
                        log.warn("从pgvector删除知识条目失败: kbId={}, error={}", item.getKbId(), e.getMessage());
                    }
                    continue;
                }

                // 先删除旧记录（如果存在）
                try {
                    pgVectorJdbcTemplate.update(
                            "DELETE FROM public.vector_store_openai WHERE metadata->>'kb_id' = ? AND metadata->>'user_id' = ?",
                            item.getKbId(), String.valueOf(item.getUserId())
                    );
                } catch (Exception ignored) {
                    // 不存在则忽略
                }

                // 构造同步内容：Q&A 拼接
                String content = "Q: " + item.getQuestion() + "\nA: " + item.getAnswer();
                Map<String, Object> metadata = new HashMap<>();
                metadata.put("kb_id", item.getKbId());
                metadata.put("rag_id", item.getRagId() != null ? item.getRagId() : "");
                metadata.put("user_id", String.valueOf(item.getUserId()));
                metadata.put("tags", item.getTags() != null ? item.getTags() : "");
                metadata.put("type", "qa");

                try {
                    // 通过 VectorStore API 写入，自动生成 embedding 向量
                    // kbId 是32位hex，不含连字符，PgVectorStore 要求标准 UUID，故用随机 UUID 作为主键
                    Document document = new Document(UUID.randomUUID().toString(), content, metadata);
                    vectorStore.add(List.of(document));
                    aiKnowledgeItemDao.updateSyncStatus(item.getKbId(), 1);
                    syncedCount++;
                } catch (Exception e) {
                    log.warn("同步知识条目到pgvector失败: kbId={}, error={}", item.getKbId(), e.getMessage());
                }
            }

            log.info("同步到pgvector完成: userId={}, 成功={}, 总数={}", userId, syncedCount, items.size());

            return KnowledgeItemResponse.builder()
                    .success(true)
                    .code("0000")
                    .message("同步完成，成功 " + syncedCount + " 条")
                    .total(syncedCount)
                    .build();

        } catch (Exception e) {
            log.error("同步到pgvector失败: {}", e.getMessage(), e);
            return KnowledgeItemResponse.failure("5000", "同步失败: " + e.getMessage());
        }
    }
}
