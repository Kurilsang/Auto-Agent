package site.kuril.infrastructure.dao;

import org.apache.ibatis.annotations.Mapper;
import site.kuril.infrastructure.dao.po.AiConversationMessage;

import java.util.List;

@Mapper
public interface IAiConversationMessageDao {

    int insert(AiConversationMessage message);

    int deleteByConversationId(String conversationId);

    int deleteAll();

    List<AiConversationMessage> queryByConversationId(String conversationId);
}
