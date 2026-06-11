package site.kuril.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import site.kuril.infrastructure.dao.po.AiKnowledgeItem;

import java.util.List;

/**
 * 知识库Q&A条目DAO接口（支持用户隔离）
 *
 * @author Kuril
 */
@Mapper
public interface IAiKnowledgeItemDao {

    /**
     * 插入知识条目
     */
    int insert(AiKnowledgeItem item);

    /**
     * 根据kbId和userId更新知识条目
     */
    int updateByKbId(AiKnowledgeItem item);

    /**
     * 根据kbId和userId删除知识条目
     */
    int deleteByKbId(@Param("kbId") String kbId, @Param("userId") Long userId);

    /**
     * 根据ragId和userId删除所有关联知识条目
     */
    int deleteByRagId(@Param("ragId") String ragId, @Param("userId") Long userId);

    /**
     * 根据kbId和userId查询知识条目
     */
    AiKnowledgeItem queryByKbId(@Param("kbId") String kbId, @Param("userId") Long userId);

    /**
     * 根据ragId和userId查询知识条目
     */
    List<AiKnowledgeItem> queryByRagId(@Param("ragId") String ragId, @Param("userId") Long userId);

    /**
     * 根据userId查询所有知识条目
     */
    List<AiKnowledgeItem> queryAll(@Param("userId") Long userId);

    /**
     * 根据同步状态和userId查询知识条目
     */
    List<AiKnowledgeItem> queryBySyncStatus(@Param("syncStatus") Integer syncStatus, @Param("userId") Long userId);

    /**
     * 更新同步状态
     */
    int updateSyncStatus(@Param("kbId") String kbId, @Param("syncStatus") Integer syncStatus);

    /**
     * 批量更新同步状态
     */
    int batchUpdateSyncStatusByRagId(@Param("ragId") String ragId, @Param("syncStatus") Integer syncStatus, @Param("userId") Long userId);
}
