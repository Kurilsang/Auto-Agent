package site.kuril.domain.rag.service.analyzer;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;
import site.kuril.domain.rag.model.valobj.DocumentTypeEnum;

import javax.annotation.Resource;
import java.util.Map;

/**
 * 文档类型分析器
 * 使用大模型分析文档内容，识别文档类型
 * 
 * @author Kuril
 */
@Slf4j
@Service
public class DocumentTypeAnalyzer {

    @Resource
    private ApplicationContext applicationContext;

    // 文档预览的最大长度（防止token过长）
    private static final int MAX_PREVIEW_LENGTH = 2000;

    /**
     * 分析文档类型
     * 
     * @param content 文档内容
     * @param fileName 文件名（可选）
     * @return 文档类型枚举
     */
    public DocumentTypeEnum analyzeDocumentType(String content, String fileName) {
        try {
            log.info("开始分析文档类型，文件名: {}, 内容长度: {}", fileName, content.length());

            // 动态获取 ChatModel（避免因多 Bean 导致注入失败）
            ChatModel chatModel = getAvailableChatModel();
            if (chatModel == null) {
                log.warn("未找到可用的 ChatModel，跳过 LLM 文档类型分析，使用默认类型 OTHER");
                return DocumentTypeEnum.OTHER;
            }

            // 截取文档前部分内容进行分析
            String preview = getContentPreview(content);

            // 构建提示词
            String promptText = buildAnalysisPrompt(preview, fileName);

            log.debug("分析提示词: {}", promptText);

            // 调用大模型进行分析
            String response = chatModel.call(new Prompt(
                    promptText,
                    OpenAiChatOptions.builder()
                            .model("gpt-4o-mini")  // 使用成本较低的模型
                            .temperature(0.1)  // 降低随机性，提高准确性
                            .maxTokens(50)  // 只需要返回枚举类型
                            .build()
            )).getResult().getOutput().getText();

            log.info("大模型返回结果: {}", response);

            // 解析返回的枚举类型
            DocumentTypeEnum documentType = parseResponse(response);

            log.info("文档类型识别结果: {} ({})", documentType.getCode(), documentType.getName());

            return documentType;

        } catch (Exception e) {
            log.error("文档类型分析失败，使用默认类型 OTHER: {}", e.getMessage(), e);
            return DocumentTypeEnum.OTHER;
        }
    }

    /**
     * 获取文档内容预览（防止token过长）
     */
    private String getContentPreview(String content) {
        if (content == null || content.isEmpty()) {
            return "";
        }

        if (content.length() <= MAX_PREVIEW_LENGTH) {
            return content;
        }

        // 取前1000字符和后1000字符
        int halfLength = MAX_PREVIEW_LENGTH / 2;
        String start = content.substring(0, Math.min(halfLength, content.length()));
        String end = content.length() > halfLength 
                ? content.substring(Math.max(0, content.length() - halfLength)) 
                : "";

        return start + "\n...(中间内容省略)...\n" + end;
    }

    /**
     * 构建分析提示词
     */
    private String buildAnalysisPrompt(String preview, String fileName) {
        return String.format("""
                # 任务：文档类型识别
                
                ## 指令
                你是一个专业的文档类型分析专家。请根据以下文档内容和文件名，识别文档的类型。
                
                ## 文档类型枚举定义（严格按照以下枚举返回）
                %s
                
                ## 识别规则
                1. 仔细分析文档的内容特征、格式、语言风格
                2. 结合文件名（如果提供）进行辅助判断
                3. **严格只返回一个枚举类型的CODE值**，不要返回任何其他内容
                4. 如果难以判断，返回 OTHER
                
                ## 分析依据
                - 日志类型：包含时间戳、日志级别（INFO/ERROR/WARN等）、堆栈信息
                - 小说类型：有对话、描写、情节发展，语言文学性强
                - 技术文档：包含技术术语、代码示例、配置说明、API文档
                - 代码类型：包含函数定义、类定义、import语句、注释
                - 对话记录：一问一答格式、包含说话人标识
                - 表格数据：结构化数据、分隔符（逗号、制表符）、多列格式
                - 普通文章：新闻、博客、说明文等
                
                ## 待分析文档
                文件名: %s
                
                内容预览:
                ```
                %s
                ```
                
                ## 要求
                **只返回一个枚举CODE值，例如：NOVEL 或 LOG 或 TECHNICAL_DOC**
                不要返回任何解释、标点符号或其他内容。
                """, 
                DocumentTypeEnum.getAllTypeDefinitions(),
                fileName != null ? fileName : "未提供",
                preview
        );
    }

    /**
     * 从 Spring 容器中动态获取一个可用的 ChatModel
     * <p>避免直接通过 @Resource 注入时因存在多个 ChatModel Bean 而导致启动失败</p>
     */
    private ChatModel getAvailableChatModel() {
        try {
            Map<String, ChatModel> beans = applicationContext.getBeansOfType(ChatModel.class);
            if (!beans.isEmpty()) {
                return beans.values().iterator().next();
            }
        } catch (Exception e) {
            log.warn("获取 ChatModel 时出错: {}", e.getMessage());
        }
        return null;
    }

    /**
     * 解析大模型返回的结果
     */
    private DocumentTypeEnum parseResponse(String response) {
        if (response == null || response.isEmpty()) {
            return DocumentTypeEnum.OTHER;
        }

        // 清理返回内容：去除空格、换行、标点符号
        String cleanResponse = response.trim()
                .replaceAll("[\\s\\n\\r.,;:!?\"'`]", "")
                .toUpperCase();

        log.debug("清理后的响应: {}", cleanResponse);

        // 尝试匹配枚举类型
        DocumentTypeEnum result = DocumentTypeEnum.getByCode(cleanResponse);

        // 如果没有精确匹配，尝试模糊匹配
        if (result == DocumentTypeEnum.OTHER && !cleanResponse.equals("OTHER")) {
            for (DocumentTypeEnum type : DocumentTypeEnum.values()) {
                if (cleanResponse.contains(type.getCode())) {
                    log.info("模糊匹配到文档类型: {}", type.getCode());
                    return type;
                }
            }
        }

        return result;
    }
}
