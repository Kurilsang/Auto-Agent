package site.kuril.infrastructure.dao.adapter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Repository;
import site.kuril.domain.rag.adapter.repository.IRagRepository;
import site.kuril.infrastructure.dao.IAiClientRagOrderDao;
import site.kuril.infrastructure.dao.po.AiClientRagOrder;

import javax.annotation.Resource;
import java.time.LocalDateTime;

/**
 * RAG知识库仓储实现
 */
@Slf4j
@Repository
public class RagRepository implements IRagRepository {

    @Resource
    private IAiClientRagOrderDao aiClientRagOrderDao;

    @Override
    public void saveOrUpdateRagOrder(String ragId, String ragName, String knowledgeTag, Integer status) {
        AiClientRagOrder ragOrder = AiClientRagOrder.builder()
                .ragId(ragId)
                .ragName(ragName)
                .knowledgeTag(knowledgeTag)
                .status(status)
                .createTime(LocalDateTime.now())
                .updateTime(LocalDateTime.now())
                .build();

        AiClientRagOrder existingRag = aiClientRagOrderDao.queryByRagId(ragId);
        if (existingRag != null) {
            log.info("知识库已存在，执行更新操作: ragId={}", ragId);
            aiClientRagOrderDao.updateByRagId(ragOrder);
        } else {
            log.info("新知识库，执行插入操作: ragId={}", ragId);
            aiClientRagOrderDao.insert(ragOrder);
        }
    }

    @Override
    public boolean existsByRagId(String ragId) {
        return aiClientRagOrderDao.queryByRagId(ragId) != null;
    }

    @Override
    public boolean deleteByRagId(String ragId) {
        int rows = aiClientRagOrderDao.deleteByRagId(ragId);
        return rows > 0;
    }
}
