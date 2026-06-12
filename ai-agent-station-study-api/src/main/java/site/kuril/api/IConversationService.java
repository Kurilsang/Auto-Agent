package site.kuril.api;

import site.kuril.api.response.ConversationRequest;
import site.kuril.api.response.ConversationListResponse;
import site.kuril.api.response.ConversationDetailResponse;
import site.kuril.api.response.Response;

/**
 * 对话记录持久化服务接口
 * 
 * @author Kuril
 */
public interface IConversationService {

    /**
     * 保存对话记录（含消息列表）
     */
    Response<Void> saveConversation(ConversationRequest request);

    /**
     * 获取对话列表（仅元数据，不含消息）
     */
    Response<ConversationListResponse> listConversations();

    /**
     * 获取单个对话详情（含消息列表）
     */
    Response<ConversationDetailResponse> getConversation(String conversationId);

    /**
     * 删除对话
     */
    Response<Void> deleteConversation(String conversationId);

    /**
     * 清空所有对话
     */
    Response<Void> clearAllConversations();

    /**
     * 重命名对话标题
     */
    Response<Void> renameConversation(String conversationId, String title);
}
