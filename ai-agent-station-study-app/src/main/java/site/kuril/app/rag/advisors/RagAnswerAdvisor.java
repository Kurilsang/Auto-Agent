package site.kuril.app.rag.advisors;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.stream.Collectors;

/**
 * RAG回答顾问 - 检索增强生成
 * 
 * <p>
 * 实现 Spring AI CallAdvisor/StreamAdvisor 接口，在 ChatClient 调用链中拦截用户请求，
 * 从向量存储中检索相关文档，并增强用户消息的上下文。
 * </p>
 * 
 * @author AI Agent Station
 * @version 2.0
 */
@Slf4j
public class RagAnswerAdvisor implements CallAdvisor, StreamAdvisor {

    private static final String DEFAULT_USER_TEXT_ADVISE = """
            Context information is below.
            ---------------------
            {context}
            ---------------------
            Given the context and provided history information and not prior knowledge,
            reply to the user comment. If the answer is not in the context, inform
            the user that you can't answer the question.
            """;

    private static final int DEFAULT_ORDER = 100;

    private final VectorStore vectorStore;
    private final SearchRequest searchRequest;
    private final String userTextAdviseTemplate;
    private final boolean protectFromBlocking;
    private final int order;

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest) {
        this(vectorStore, searchRequest, DEFAULT_USER_TEXT_ADVISE, true, DEFAULT_ORDER);
    }

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest,
                            String userTextAdviseTemplate, boolean protectFromBlocking) {
        this(vectorStore, searchRequest, userTextAdviseTemplate, protectFromBlocking, DEFAULT_ORDER);
    }

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest,
                            String userTextAdviseTemplate, boolean protectFromBlocking, int order) {
        this.vectorStore = vectorStore;
        this.searchRequest = searchRequest;
        this.userTextAdviseTemplate = userTextAdviseTemplate;
        this.protectFromBlocking = protectFromBlocking;
        this.order = order;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        try {
            ChatClientRequest enhancedRequest = enhanceRequest(request);
            return chain.nextCall(enhancedRequest);
        } catch (Exception e) {
            log.warn("RAG检索过程中发生错误: {}", e.getMessage());
            if (protectFromBlocking) {
                log.info("RAG错误保护已启用，使用原始请求继续");
                return chain.nextCall(request);
            } else {
                throw new RuntimeException("RAG检索失败", e);
            }
        }
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request, StreamAdvisorChain chain) {
        try {
            ChatClientRequest enhancedRequest = enhanceRequest(request);
            return chain.nextStream(enhancedRequest);
        } catch (Exception e) {
            log.warn("RAG流式检索过程中发生错误: {}", e.getMessage());
            if (protectFromBlocking) {
                log.info("RAG错误保护已启用，使用原始请求继续");
                return chain.nextStream(request);
            } else {
                throw new RuntimeException("RAG流式检索失败", e);
            }
        }
    }

    @Override
    public String getName() {
        return this.getClass().getSimpleName();
    }

    @Override
    public int getOrder() {
        return this.order;
    }

    /**
     * 增强请求，为最后一个用户消息添加 RAG 检索上下文
     */
    private ChatClientRequest enhanceRequest(ChatClientRequest request) {
        UserMessage userMsg = request.prompt().getUserMessage();
        if (userMsg == null) {
            log.debug("消息列表为空，跳过RAG处理");
            return request;
        }

        String userText = userMsg.getText();
        if (!StringUtils.hasText(userText)) {
            log.debug("用户文本为空，跳过RAG处理");
            return request;
        }

        log.debug("RAG顾问开始处理用户消息: {}", userText.length() > 200 ? userText.substring(0, 200) + "..." : userText);

        // 从向量存储中检索相关文档
        List<Document> documents = retrieveDocuments(userText);
        if (documents.isEmpty()) {
            log.info("未检索到相关文档，返回原始消息");
            return request;
        }

        log.info("检索到 {} 个相关文档", documents.size());

        // 构建增强上下文并追加到用户消息前
        String context = documents.stream()
                .map(Document::getText)
                .collect(Collectors.joining("\n"));

        String augmentedContext = userTextAdviseTemplate.replace("{context}", context);

        // 使用 Prompt.augmentUserMessage 在用户消息前添加上下文
        return request.mutate()
                .prompt(request.prompt().augmentUserMessage(augmentedContext))
                .build();
    }

    /**
     * 从向量存储中检索相关文档
     */
    private List<Document> retrieveDocuments(String userText) {
        log.debug("开始向量检索，查询文本: {}", userText.length() > 100 ? userText.substring(0, 100) + "..." : userText);

        SearchRequest finalSearchRequest = SearchRequest.from(searchRequest)
                .query(userText)
                .build();

        log.debug("搜索参数 - TopK: {}, 过滤表达式: {}",
                finalSearchRequest.getTopK(),
                finalSearchRequest.getFilterExpression());

        List<Document> documents = vectorStore.similaritySearch(finalSearchRequest);

        log.debug("检索结果数量: {}", documents.size());

        if (log.isDebugEnabled()) {
            documents.forEach(doc ->
                    log.debug("文档内容片段: {}",
                            doc.getText().length() > 100 ?
                                    doc.getText().substring(0, 100) + "..." :
                                    doc.getText())
            );
        }

        return documents;
    }

}
