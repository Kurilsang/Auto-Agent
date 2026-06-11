package site.kuril.app.rag.advisors;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
            以下是知识库中的补充参考资料（仅在内容与用户问题直接相关时参考）。
            ---------------------
            {context}
            ---------------------
            重要提示：
            - 以上是知识库的参考信息，仅作为补充参考使用。
            - 你必须以用户的实际问题为准进行回答，不要偏离用户的问题。
            - 如果参考资料与用户问题无关，直接忽略它，正常回答用户即可。
            - 不要主动提及、复述或围绕无关的参考资料进行回答。
            - 不要让参考资料的内容转移你回答的焦点。
            """;

    private static final String SKIP_RAG_KEY = "skip_rag";

    private static final int DEFAULT_ORDER = 100;

    /**
     * 默认相似度阈值，低于此分数的文档将被过滤
     * pgvector cosine similarity 范围通常为 0~1
     * 0.4 是一个较宽松的阈值，允许更多候选文档通过，后续由 LLM 相关性检查二次过滤
     */
    private static final double DEFAULT_SIMILARITY_THRESHOLD = 0.4;

    private final VectorStore vectorStore;
    private final SearchRequest searchRequest;
    private final String userTextAdviseTemplate;
    private final boolean protectFromBlocking;
    private final int order;
    private final double similarityThreshold;

    /**
     * 可选的 ChatModel，用于 LLM 二次相关性过滤
     * 如果为 null，则跳过 LLM 过滤，仅使用向量相似度 + 关键词重叠过滤
     */
    private ChatModel relevanceCheckChatModel;

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest) {
        this(vectorStore, searchRequest, DEFAULT_USER_TEXT_ADVISE, true, DEFAULT_ORDER, DEFAULT_SIMILARITY_THRESHOLD);
    }

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest,
                            String userTextAdviseTemplate, boolean protectFromBlocking) {
        this(vectorStore, searchRequest, userTextAdviseTemplate, protectFromBlocking, DEFAULT_ORDER, DEFAULT_SIMILARITY_THRESHOLD);
    }

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest,
                            String userTextAdviseTemplate, boolean protectFromBlocking, int order) {
        this(vectorStore, searchRequest, userTextAdviseTemplate, protectFromBlocking, order, DEFAULT_SIMILARITY_THRESHOLD);
    }

    public RagAnswerAdvisor(VectorStore vectorStore, SearchRequest searchRequest,
                            String userTextAdviseTemplate, boolean protectFromBlocking, int order,
                            double similarityThreshold) {
        this.vectorStore = vectorStore;
        this.searchRequest = searchRequest;
        this.userTextAdviseTemplate = userTextAdviseTemplate;
        this.protectFromBlocking = protectFromBlocking;
        this.order = order;
        this.similarityThreshold = similarityThreshold;
    }

    /**
     * 设置用于 LLM 二次相关性过滤的 ChatModel（可选）
     * 设置后会在向量检索后调用 LLM 判断文档与用户问题的相关性，剔除无关文档
     */
    public void setChatModel(ChatModel chatModel) {
        this.relevanceCheckChatModel = chatModel;
        log.info("RAG Advisor 已启用 LLM 二次相关性过滤");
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
        // 检查是否需要跳过 RAG（分析/监督等非回答步骤应跳过）
        if (shouldSkipRag(request)) {
            log.debug("检测到skip_rag标志，跳过RAG增强");
            return request;
        }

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
            log.info("未检索到相关文档（相似度均低于阈值 {}），跳过RAG增强", similarityThreshold);
            return request;
        }

        log.info("向量检索到 {} 个文档（相似度阈值: {}）", documents.size(), similarityThreshold);

        // ===== 二次过滤：LLM 相关性检查 =====
        if (relevanceCheckChatModel != null && documents.size() > 1) {
            documents = filterByLlmRelevance(userText, documents);
            if (documents.isEmpty()) {
                log.info("LLM 相关性检查后无相关文档，跳过RAG增强");
                return request;
            }
            log.info("LLM 相关性检查后保留 {} 个相关文档", documents.size());
        } else if (relevanceCheckChatModel == null && documents.size() > 0) {
            // 无 ChatModel 时使用关键词重叠过滤作为兜底
            documents = filterByKeywordOverlap(userText, documents);
            if (documents.isEmpty()) {
                log.info("关键词重叠过滤后无相关文档，跳过RAG增强");
                return request;
            }
            log.info("关键词重叠过滤后保留 {} 个相关文档", documents.size());
        }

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
     * 判断是否应跳过 RAG 增强
     * 通过 advisor params 中的 skip_rag 参数控制
     */
    private boolean shouldSkipRag(ChatClientRequest request) {
        try {
            Map<String, Object> context = request.context();
            if (context != null && context.containsKey(SKIP_RAG_KEY)) {
                Object value = context.get(SKIP_RAG_KEY);
                if (value instanceof Boolean) {
                    return (Boolean) value;
                }
                if (value instanceof String) {
                    return Boolean.parseBoolean((String) value);
                }
            }
        } catch (Exception e) {
            log.debug("检查skip_rag参数时出错: {}", e.getMessage());
        }
        return false;
    }

    /**
     * 从向量存储中检索相关文档，并按相似度阈值过滤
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

        log.debug("原始检索结果数量: {}", documents.size());

        // 按相似度阈值过滤
        List<Document> filteredDocuments = documents.stream()
                .filter(doc -> {
                    Double score = doc.getScore();
                    if (score == null) {
                        log.debug("文档缺少相似度分数，保留: {}", doc.getId());
                        return true;
                    }
                    boolean passed = score >= similarityThreshold;
                    if (!passed) {
                        log.debug("过滤低相似度文档 [id={}, score={}, threshold={}]: {}",
                                doc.getId(), String.format("%.4f", score), similarityThreshold,
                                doc.getText().length() > 80 ?
                                        doc.getText().substring(0, 80) + "..." :
                                        doc.getText());
                    }
                    return passed;
                })
                .toList();

        int filteredCount = documents.size() - filteredDocuments.size();
        if (filteredCount > 0) {
            log.info("相似度过滤: 共检索 {} 条，过滤 {} 条（低于阈值 {}），保留 {} 条",
                    documents.size(), filteredCount, similarityThreshold, filteredDocuments.size());
        }

        if (log.isDebugEnabled()) {
            filteredDocuments.forEach(doc ->
                    log.debug("保留文档 [score={}]: {}",
                            doc.getScore() != null ? String.format("%.4f", doc.getScore()) : "N/A",
                            doc.getText().length() > 100 ?
                                    doc.getText().substring(0, 100) + "..." :
                                    doc.getText())
            );
        }

        return filteredDocuments;
    }

    /**
     * 使用 LLM 调用判断每个文档与用户问题的相关性，剔除无关文档
     * 
     * <p>构造批量相关性判断 prompt，让 LLM 一次性评估所有文档，
     * 返回每个文档的 YES/NO 判断</p>
     */
    private List<Document> filterByLlmRelevance(String userQuery, List<Document> documents) {
        if (documents.isEmpty() || relevanceCheckChatModel == null) {
            return documents;
        }

        try {
            // 构建批量相关性检查 prompt
            StringBuilder promptBuilder = new StringBuilder();
            promptBuilder.append("判断以下文档是否与用户问题相关。\n\n");
            promptBuilder.append("用户问题: ").append(userQuery).append("\n\n");
            promptBuilder.append("文档列表:\n");
            
            for (int i = 0; i < documents.size(); i++) {
                String docText = documents.get(i).getText();
                // 截取前 300 字符用于判断
                String truncated = docText.length() > 300 ? docText.substring(0, 300) + "..." : docText;
                promptBuilder.append("[").append(i + 1).append("] ").append(truncated).append("\n\n");
            }
            
            promptBuilder.append("请判断每个文档是否与用户问题相关。输出格式（严格按此格式，每行一个）：\n");
            promptBuilder.append("[1] YES\n");
            promptBuilder.append("[2] NO\n");
            promptBuilder.append("...\n");
            promptBuilder.append("注意：只有文档内容与用户问题直接相关时才输出 YES，否则输出 NO。");
            
            Prompt prompt = new Prompt(promptBuilder.toString());
            var response = relevanceCheckChatModel.call(prompt);
            String llmOutput = response.getResult().getOutput().getText();
            
            log.debug("LLM 相关性判断输出: {}", llmOutput);
            
            // 解析 LLM 输出
            List<Document> relevantDocs = new ArrayList<>();
            for (int i = 0; i < documents.size(); i++) {
                String marker = "[" + (i + 1) + "]";
                boolean isRelevant = false;
                
                // 在输出中查找对应编号的判断
                for (String line : llmOutput.split("\n")) {
                    String trimmed = line.trim();
                    if (trimmed.startsWith(marker)) {
                        isRelevant = trimmed.toUpperCase().contains("YES") 
                                && !trimmed.toUpperCase().contains("NO");
                        break;
                    }
                }
                
                if (isRelevant) {
                    relevantDocs.add(documents.get(i));
                } else {
                    log.info("LLM 判定文档#{} 与用户问题无关，已剔除: {}", i + 1,
                            documents.get(i).getText().length() > 80 ?
                                    documents.get(i).getText().substring(0, 80) + "..." :
                                    documents.get(i).getText());
                }
            }
            
            return relevantDocs;
            
        } catch (Exception e) {
            log.warn("LLM 相关性检查失败，回退使用关键词重叠过滤: {}", e.getMessage());
            return filterByKeywordOverlap(userQuery, documents);
        }
    }

    /**
     * 关键词重叠过滤：检查用户查询和文档之间是否有共同的词汇
     * 
     * <p>作为 LLM 过滤的备用方案或无 ChatModel 时的兜底策略。
     * 如果用户查询和文档之间没有任何共同词（经过去停用词处理），
     * 则认为文档不相关</p>
     */
    private List<Document> filterByKeywordOverlap(String userQuery, List<Document> documents) {
        if (documents.isEmpty()) {
            return documents;
        }

        // 提取用户查询中的关键词（拆分、小写、去重）
        String[] queryWords = userQuery.toLowerCase()
                .replaceAll("[^a-z0-9\\u4e00-\\u9fa5\\s]", " ")
                .split("\\s+");
        
        List<Document> relevantDocs = new ArrayList<>();
        for (Document doc : documents) {
            String docText = doc.getText().toLowerCase();
            boolean hasOverlap = false;
            
            for (String word : queryWords) {
                if (word.length() >= 2 && docText.contains(word)) {
                    hasOverlap = true;
                    break;
                }
            }
            
            if (hasOverlap) {
                relevantDocs.add(doc);
            } else {
                Double score = doc.getScore();
                log.info("关键词重叠过滤: 文档与查询无共同词，已剔除 [score={}]: {}",
                        score != null ? String.format("%.4f", score) : "N/A",
                        docText.length() > 80 ? docText.substring(0, 80) + "..." : docText);
            }
        }
        
        // 如果全部被过滤，保留至少最高分的文档（避免过于激进）
        if (relevantDocs.isEmpty() && !documents.isEmpty()) {
            log.info("关键词过滤过于激进（全部剔除），保留最高分文档作为兜底");
            relevantDocs.add(documents.get(0));
        }
        
        return relevantDocs;
    }

}
