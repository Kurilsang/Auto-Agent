package site.kuril.domain.rag.adapter.repository;

/**
 * RAG知识库仓储端口
 */
public interface IRagRepository {

    /**
     * 保存或更新知识库配置
     */
    void saveOrUpdateRagOrder(String ragId, String ragName, String knowledgeTag, Integer status);

    /**
     * 检查知识库是否存在
     */
    boolean existsByRagId(String ragId);

    /**
     * 删除知识库配置
     */
    boolean deleteByRagId(String ragId);
}
