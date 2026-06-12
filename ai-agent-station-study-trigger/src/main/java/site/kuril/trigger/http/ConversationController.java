package site.kuril.trigger.http;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import site.kuril.api.IConversationService;
import site.kuril.api.response.*;
import site.kuril.infrastructure.dao.IAiConversationDao;
import site.kuril.infrastructure.dao.IAiConversationMessageDao;
import site.kuril.infrastructure.dao.po.AiConversation;
import site.kuril.infrastructure.dao.po.AiConversationMessage;
import site.kuril.types.enums.ResponseCode;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 对话记录持久化控制器（支持多用户隔离）
 *
 * @author Kuril
 */
@Slf4j
@RestController
@RequestMapping("/api/v1/conversation")
@CrossOrigin(origins = "*", maxAge = 3600)
public class ConversationController implements IConversationService {

    @Resource
    private IAiConversationDao aiConversationDao;

    @Resource
    private IAiConversationMessageDao aiConversationMessageDao;

    @Resource
    private HttpServletRequest request;

    /**
     * 从请求中获取当前登录用户ID
     */
    private Long getCurrentUserId() {
        return (Long) request.getAttribute("userId");
    }

    @Override
    @PostMapping("/save")
    @Transactional
    public Response<Void> saveConversation(@RequestBody ConversationRequest request) {
        try {
            Long userId = getCurrentUserId();
            log.info("保存对话记录: userId={}, conversationId={}, title={}, messages={}",
                    userId, request.getConversationId(), request.getTitle(),
                    request.getMessages() != null ? request.getMessages().size() : 0);

            String conversationId = request.getConversationId();
            List<ConversationMessageItem> messages = request.getMessages();
            if (messages == null) {
                messages = new ArrayList<>();
            }

            // 删除旧记录（支持重复保存/更新，但仅删除当前用户的）
            aiConversationMessageDao.deleteByConversationId(conversationId);
            aiConversationDao.deleteByConversationId(conversationId);

            // 插入对话元数据
            AiConversation conversation = AiConversation.builder()
                    .userId(userId)
                    .conversationId(conversationId)
                    .title(request.getTitle())
                    .messageCount(messages.size())
                    .createTime(LocalDateTime.now())
                    .updateTime(LocalDateTime.now())
                    .build();
            aiConversationDao.insert(conversation);

            // 插入消息记录
            for (int i = 0; i < messages.size(); i++) {
                ConversationMessageItem item = messages.get(i);
                AiConversationMessage msg = AiConversationMessage.builder()
                        .conversationId(conversationId)
                        .role(item.getRole())
                        .messageType(item.getMessageType())
                        .subType(item.getSubType())
                        .content(item.getContent())
                        .step(item.getStep())
                        .sequence(i)
                        .createTime(LocalDateTime.now())
                        .build();
                aiConversationMessageDao.insert(msg);
            }

            log.info("对话记录保存成功: userId={}, conversationId={}", userId, conversationId);
            return Response.<Void>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("保存对话记录失败: conversationId={}", request.getConversationId(), e);
            return Response.<Void>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("保存失败: " + e.getMessage())
                    .build();
        }
    }

    @Override
    @GetMapping("/list")
    public Response<ConversationListResponse> listConversations() {
        try {
            Long userId = getCurrentUserId();
            List<AiConversation> conversations = aiConversationDao.queryByUserId(userId);
            List<ConversationItem> items = conversations.stream()
                    .map(c -> ConversationItem.builder()
                            .conversationId(c.getConversationId())
                            .title(c.getTitle())
                            .messageCount(c.getMessageCount())
                            .createTime(c.getCreateTime())
                            .updateTime(c.getUpdateTime())
                            .build())
                    .collect(Collectors.toList());

            return Response.<ConversationListResponse>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(ConversationListResponse.builder().conversations(items).build())
                    .build();
        } catch (Exception e) {
            log.error("获取对话列表失败", e);
            return Response.<ConversationListResponse>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("获取列表失败: " + e.getMessage())
                    .build();
        }
    }

    @Override
    @GetMapping("/{conversationId}")
    public Response<ConversationDetailResponse> getConversation(@PathVariable("conversationId") String conversationId) {
        try {
            Long userId = getCurrentUserId();
            AiConversation conversation = aiConversationDao.queryByConversationId(conversationId);
            if (conversation == null) {
                return Response.<ConversationDetailResponse>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("对话不存在")
                        .build();
            }
            // 验证归属
            if (!userId.equals(conversation.getUserId())) {
                return Response.<ConversationDetailResponse>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("无权访问该对话")
                        .build();
            }

            List<AiConversationMessage> messages = aiConversationMessageDao.queryByConversationId(conversationId);
            List<ConversationMessageItem> messageItems = messages.stream()
                    .map(m -> ConversationMessageItem.builder()
                            .role(m.getRole())
                            .messageType(m.getMessageType())
                            .subType(m.getSubType())
                            .content(m.getContent())
                            .step(m.getStep())
                            .sequence(m.getSequence())
                            .build())
                    .collect(Collectors.toList());

            ConversationDetailResponse detail = ConversationDetailResponse.builder()
                    .conversationId(conversation.getConversationId())
                    .title(conversation.getTitle())
                    .messageCount(conversation.getMessageCount())
                    .createTime(conversation.getCreateTime())
                    .updateTime(conversation.getUpdateTime())
                    .messages(messageItems)
                    .build();

            return Response.<ConversationDetailResponse>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .data(detail)
                    .build();
        } catch (Exception e) {
            log.error("获取对话详情失败: conversationId={}", conversationId, e);
            return Response.<ConversationDetailResponse>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("获取详情失败: " + e.getMessage())
                    .build();
        }
    }

    @Override
    @DeleteMapping("/{conversationId}")
    @Transactional
    public Response<Void> deleteConversation(@PathVariable("conversationId") String conversationId) {
        try {
            Long userId = getCurrentUserId();
            // 验证归属
            AiConversation conversation = aiConversationDao.queryByConversationId(conversationId);
            if (conversation != null && !userId.equals(conversation.getUserId())) {
                return Response.<Void>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("无权删除该对话")
                        .build();
            }

            aiConversationMessageDao.deleteByConversationId(conversationId);
            aiConversationDao.deleteByConversationId(conversationId);
            log.info("删除对话记录: userId={}, conversationId={}", userId, conversationId);
            return Response.<Void>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("删除对话失败: conversationId={}", conversationId, e);
            return Response.<Void>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("删除失败: " + e.getMessage())
                    .build();
        }
    }

    @Override
    @DeleteMapping("/clear")
    @Transactional
    public Response<Void> clearAllConversations() {
        try {
            Long userId = getCurrentUserId();
            // 先删除该用户的所有消息，再删除对话记录
            List<AiConversation> userConversations = aiConversationDao.queryByUserId(userId);
            for (AiConversation conv : userConversations) {
                aiConversationMessageDao.deleteByConversationId(conv.getConversationId());
            }
            aiConversationDao.deleteByUserId(userId);
            log.info("清空对话记录: userId={}", userId);
            return Response.<Void>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("清空对话失败", e);
            return Response.<Void>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("清空失败: " + e.getMessage())
                    .build();
        }
    }

    @Override
    @PutMapping("/rename")
    public Response<Void> renameConversation(@RequestParam("conversationId") String conversationId,
                                             @RequestParam("title") String title) {
        try {
            Long userId = getCurrentUserId();
            // 验证归属
            AiConversation conversation = aiConversationDao.queryByConversationId(conversationId);
            if (conversation == null) {
                return Response.<Void>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("对话不存在")
                        .build();
            }
            if (!userId.equals(conversation.getUserId())) {
                return Response.<Void>builder()
                        .code(ResponseCode.UN_ERROR.getCode())
                        .info("无权修改该对话")
                        .build();
            }

            aiConversationDao.updateTitle(conversationId, title);
            log.info("重命名对话: userId={}, conversationId={}, title={}", userId, conversationId, title);
            return Response.<Void>builder()
                    .code(ResponseCode.SUCCESS.getCode())
                    .info(ResponseCode.SUCCESS.getInfo())
                    .build();
        } catch (Exception e) {
            log.error("重命名对话失败: conversationId={}", conversationId, e);
            return Response.<Void>builder()
                    .code(ResponseCode.UN_ERROR.getCode())
                    .info("重命名失败: " + e.getMessage())
                    .build();
        }
    }
}
