package site.kuril.domain.rag.service.impl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.tika.TikaDocumentReader;
import site.kuril.domain.rag.model.valobj.DocumentTypeEnum;
import site.kuril.domain.rag.service.analyzer.DocumentTypeAnalyzer;
import site.kuril.domain.rag.service.splitter.IDocumentSplitter;
import site.kuril.domain.rag.service.splitter.SplitterFactory;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import site.kuril.domain.rag.model.entity.RagUploadEntity;
import site.kuril.domain.rag.service.IRagDomainService;
import site.kuril.infrastructure.dao.IAiClientRagOrderDao;
import site.kuril.infrastructure.dao.po.AiClientRagOrder;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * RAG领域服务实现
 * 
 * @author Kuril
 */
@Slf4j
@Service
public class RagDomainServiceImpl implements IRagDomainService {

    @Resource
    private VectorStore vectorStore;

    @Resource
    private IAiClientRagOrderDao aiClientRagOrderDao;

    @Resource
    private DocumentTypeAnalyzer documentTypeAnalyzer;

    @Resource
    private SplitterFactory splitterFactory;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RagUploadEntity processDocumentUpload(MultipartFile file, RagUploadEntity entity) {
        long startTime = System.currentTimeMillis();
        
        try {
            log.info("开始处理RAG文档上传: ragName={}, knowledgeTag={}, fileName={}", 
                    entity.getRagName(), entity.getKnowledgeTag(), file.getOriginalFilename());

            // 1. 生成知识库ID（如果未提供）
            if (entity.getRagId() == null || entity.getRagId().isEmpty()) {
                entity.setRagId(UUID.randomUUID().toString().replace("-", ""));
            }

            // 2. 设置默认值
            if (entity.getChunkSize() == null || entity.getChunkSize() <= 0) {
                entity.setChunkSize(800);
            }
            if (entity.getChunkOverlap() == null || entity.getChunkOverlap() < 0) {
                entity.setChunkOverlap(0);
            }
            if (entity.getStatus() == null) {
                entity.setStatus(1);
            }

            // 3. 读取文档
            log.info("读取文档: {}", file.getOriginalFilename());
            ByteArrayResource resource = new ByteArrayResource(file.getBytes()) {
                @Override
                public String getFilename() {
                    return file.getOriginalFilename();
                }
            };
            TikaDocumentReader reader = new TikaDocumentReader(resource);
            List<Document> documents = reader.get();
            entity.setDocumentCount(documents.size());
            log.info("文档读取完成，共 {} 个文档片段", documents.size());

            // 4. 文档类型识别（调用大模型）
            String documentContent = documents.isEmpty() ? "" : documents.get(0).getText();
            DocumentTypeEnum documentType = documentTypeAnalyzer.analyzeDocumentType(
                    documentContent, 
                    file.getOriginalFilename()
            );
            log.info("文档类型识别完成: {} ({})", documentType.getCode(), documentType.getName());

            // 5. 根据文档类型选择切片策略
            IDocumentSplitter splitter = splitterFactory.getSplitterByDocumentType(documentType);
            log.info("选择切片器: {}", splitter.getType());

            // 6. 文档切片
            log.info("开始文档切片，切片策略: {}", splitter.getType());
            List<Document> chunks = splitter.split(documents);
            entity.setChunkCount(chunks.size());
            log.info("文档切片完成，共 {} 个切片", chunks.size());

            // 7. 添加元数据
            chunks.forEach(chunk -> {
                chunk.getMetadata().put("knowledge", entity.getKnowledgeTag());
                chunk.getMetadata().put("ragId", entity.getRagId());
                chunk.getMetadata().put("ragName", entity.getRagName());
                chunk.getMetadata().put("fileName", file.getOriginalFilename());
                chunk.getMetadata().put("uploadTime", LocalDateTime.now().toString());
                chunk.getMetadata().put("documentType", documentType.getCode());
                chunk.getMetadata().put("splitterType", splitter.getType());
            });

            // 8. 存储到向量数据库
            log.info("开始存储向量到数据库");
            vectorStore.accept(chunks);
            log.info("向量存储完成");

            // 9. 保存知识库配置到MySQL
            AiClientRagOrder ragOrder = AiClientRagOrder.builder()
                    .ragId(entity.getRagId())
                    .ragName(entity.getRagName())
                    .knowledgeTag(entity.getKnowledgeTag())
                    .status(entity.getStatus())
                    .createTime(LocalDateTime.now())
                    .updateTime(LocalDateTime.now())
                    .build();

            // 检查是否已存在，如果存在则更新，否则插入
            AiClientRagOrder existingRag = aiClientRagOrderDao.queryByRagId(entity.getRagId());
            if (existingRag != null) {
                log.info("知识库已存在，执行更新操作: ragId={}", entity.getRagId());
                aiClientRagOrderDao.updateByRagId(ragOrder);
            } else {
                log.info("新知识库，执行插入操作: ragId={}", entity.getRagId());
                aiClientRagOrderDao.insert(ragOrder);
            }

            // 10. 计算处理耗时
            long processingTime = System.currentTimeMillis() - startTime;
            entity.setProcessingTime(processingTime);
            entity.setCreateTime(LocalDateTime.now());
            entity.setUpdateTime(LocalDateTime.now());

            log.info("RAG文档上传处理完成: ragId={}, ragName={}, documentCount={}, chunkCount={}, processingTime={}ms",
                    entity.getRagId(), entity.getRagName(), entity.getDocumentCount(), 
                    entity.getChunkCount(), processingTime);

            return entity;

        } catch (Exception e) {
            log.error("RAG文档上传处理失败: ragName={}, error={}", entity.getRagName(), e.getMessage(), e);
            throw new RuntimeException("文档处理失败: " + e.getMessage(), e);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean deleteRag(String ragId) {
        try {
            log.info("开始删除知识库: ragId={}", ragId);
            
            // 从MySQL删除配置
            int rows = aiClientRagOrderDao.deleteByRagId(ragId);
            
            // 注意：PgVector中的向量数据需要手动清理
            // 可以通过metadata中的ragId进行过滤删除
            log.warn("知识库配置已删除，但向量数据需要手动清理: ragId={}", ragId);
            
            return rows > 0;
            
        } catch (Exception e) {
            log.error("删除知识库失败: ragId={}, error={}", ragId, e.getMessage(), e);
            return false;
        }
    }
}
