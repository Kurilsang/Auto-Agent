package site.kuril.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import site.kuril.infrastructure.dao.po.AiConversation;

import java.util.List;

@Mapper
public interface IAiConversationDao {

    int insert(AiConversation conversation);

    int updateById(AiConversation conversation);

    int deleteByConversationId(String conversationId);

    int deleteAll();

    AiConversation queryByConversationId(String conversationId);

    List<AiConversation> queryAll();

    List<AiConversation> queryByUserId(@Param("userId") Long userId);

    int deleteByUserId(@Param("userId") Long userId);

    int updateTitle(@Param("conversationId") String conversationId, @Param("title") String title);
}
