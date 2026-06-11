package site.kuril.domain.agent.service.execute;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import site.kuril.domain.agent.model.entity.AutoAgentExecuteResultEntity;
import site.kuril.domain.agent.model.entity.ExecuteCommandEntity;
import site.kuril.domain.agent.model.valobj.AiAgentClientFlowConfigVO;
import site.kuril.domain.agent.model.valobj.enums.AiClientTypeEnumVO;
import site.kuril.domain.agent.service.execute.factory.DefaultAutoAgentExecuteStrategyFactory;

import java.util.List;

// 移除静态导入，使用字符串常量

/**
 * Step1: 任务分析节点
 * 负责分析当前任务状态，评估执行进度，并制定下一步策略
 */
@Slf4j
@Service("step1AnalyzerNode")
public class Step1AnalyzerNode extends AbstractExecuteSupport {

    @Override
    protected String doApply(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        log.info("\n🎯 === 执行第 {} 步：任务分析 ===", dynamicContext.getStep());

        // ===== 前置检测：非任务场景快速通道 =====
        // 如果用户输入是简单问候、闲聊等非任务内容，直接标记完成，跳过 LLM 调用
        if (isNonTaskMessage(requestParameter.getMessage())) {
            log.info("🛑 检测到非任务消息（问候/闲聊），直接标记完成，终止循环");
            String analysisResult = buildNonTaskAnalysisResult(requestParameter.getMessage());
            dynamicContext.setValue("analysisResult", analysisResult);
            dynamicContext.setCompleted(true);
            sendStepStart(dynamicContext, "任务分析和状态判断(快速通道)", requestParameter.getSessionId());
            sendStepComplete(dynamicContext, "任务分析和状态判断(快速通道)", requestParameter.getSessionId());
            return "ANALYSIS_COMPLETED_FAST_PATH";
        }

        // 发送步骤开始通知
        sendStepStart(dynamicContext, "任务分析和状态判断", requestParameter.getSessionId());

        // 构建分析提示词
        String analysisPrompt = buildAnalysisPrompt(requestParameter, dynamicContext);

        // 获取任务分析客户端
        AiAgentClientFlowConfigVO analyzerConfig = dynamicContext.getAiAgentClientFlowConfigVOMap()
                .get(AiClientTypeEnumVO.TASK_ANALYZER_CLIENT.getCode());
        
        if (analyzerConfig == null) {
            log.error("❌ 未找到任务分析客户端配置");
            throw new RuntimeException("未找到任务分析客户端配置");
        }

        ChatClient chatClient = getChatClientByClientId(analyzerConfig.getClientId());

        // 流式执行任务分析——逐token推送到前端
        log.info("🤔 开始任务状态分析（流式输出）...");
        Flux<String> flux = chatClient
                .prompt(analysisPrompt)
                .options(OpenAiChatOptions.builder()
                        .model("gpt-4o")
                        .maxTokens(2000)
                        .temperature(0.3)
                        .build())
                .advisors(a -> a
                        .param("chat_memory_conversation_id", requestParameter.getSessionId() + "_analyzer")
                        .param("chat_memory_response_size", 1024)
                        .param("skip_rag", true))
                .stream().content();

        int step = dynamicContext.getStep();
        String analysisResult = streamAndCollect(flux, "analysis", dynamicContext, step, requestParameter.getSessionId());

        // 将分析结果保存到动态上下文中
        dynamicContext.setValue("analysisResult", analysisResult);

        // 检查任务完成状态
        if (isTaskCompleted(analysisResult)) {
            log.info("✅ 任务分析显示已完成！");
            dynamicContext.setCompleted(true);
        } else {
            log.info("🔄 任务需要继续执行");
        }

        // 发送步骤完成通知
        sendStepComplete(dynamicContext, "任务分析和状态判断", requestParameter.getSessionId());

        return "ANALYSIS_COMPLETED";
    }

    @Override
    public DefaultAutoAgentExecuteStrategyFactory.StrategyHandler<ExecuteCommandEntity, DefaultAutoAgentExecuteStrategyFactory.DynamicContext, String> 
            get(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        
        // 如果任务已完成或达到最大步数，进入总结阶段
        if (dynamicContext.isCompleted() || dynamicContext.getStep() > dynamicContext.getMaxStep()) {
            return getExecuteHandler("step4LogExecutionSummaryNode");
        }
        
        // 否则继续执行下一步：精准执行
        return getExecuteHandler("step2PrecisionExecutorNode");
    }

    /**
     * 构建任务分析提示词
     */
    private String buildAnalysisPrompt(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) {
        // 从共享 ChatMemory 加载对话历史，用于识别对话续接场景
        String conversationContext = loadConversationHistory(requestParameter.getSessionId());
        
        return String.format("""
                **原始用户需求:** %s
                
                **当前执行步骤:** 第 %d 步 (最大 %d 步)
                
                **历史执行记录:** 
                %s
                
                **当前任务:** %s
                
                %s
                
                请分析当前任务状态，评估执行进度，并制定下一步策略。
                
                **重要提示:**
                - 如果用户需求已经得到满足，完成度为100%%，必须输出COMPLETED
                - 如果任务还需要继续处理，输出CONTINUE
                - 简单任务（如1+1）在得到正确答案后应该COMPLETED
                - **非任务场景**: 如果用户输入是问候、闲聊、或没有提出具体任务（如"你好"、"谢谢"），
                  请输出"**完成度评估:** 100%%"和"**任务状态:** COMPLETED"，
                  并在"任务状态分析"中注明这是非任务/对话场景，无需进一步执行
                - **对话续接（CRITICAL）**: 如果用户在延续之前的对话（例如问"我的上一句话是什么"、
                  "你刚才说了什么"、"之前提到的那个呢"），而对话历史中已有相关信息，
                  这属于非任务/对话场景，必须输出"**完成度评估:** 100%%"和"**任务状态:** COMPLETED"，
                  不要将其当作新任务来处理！
                
                **请严格按照以下格式输出:**
                
                **任务状态分析:**
                [当前任务完成情况的详细分析]
                
                **执行历史评估:**
                [对已完成工作的质量和效果评估]
                
                **下一步策略:**
                [具体的下一步执行计划和策略]
                
                **完成度评估:** [0-100]%%
                
                **任务状态:** [CONTINUE/COMPLETED]
                
                **注意:** 如果完成度为100%%，任务状态必须为COMPLETED！
                """,
                requestParameter.getMessage(),
                dynamicContext.getStep(),
                dynamicContext.getMaxStep(),
                !dynamicContext.getExecutionHistory().isEmpty() ? 
                        dynamicContext.getExecutionHistory().toString() : "[首次执行]",
                dynamicContext.getCurrentTask(),
                conversationContext
        );
    }

    /**
     * 检查任务是否已完成
     */
    private boolean isTaskCompleted(String analysisResult) {
        // 检查任务状态为完成
        boolean statusCompleted = analysisResult.contains("任务状态: COMPLETED") ||
                                analysisResult.contains("任务状态: **COMPLETED**") ||
                                analysisResult.contains("状态: COMPLETED") ||
                                analysisResult.contains("STATUS: COMPLETED");
        
        // 检查完成度为100%（允许各种格式）
        boolean progressComplete = analysisResult.contains("完成度评估: 100%") ||
                                 analysisResult.contains("完成度评估: ** 100%") ||
                                 analysisResult.contains("完成度: 100%") ||
                                 analysisResult.contains("进度: 100%") ||
                                 analysisResult.contains("100%");
        
        // 检查明确的完成指示词（更加严格，避免描述性文字误判）
        boolean explicitCompletion = analysisResult.contains("整体任务已完成") ||
                                   analysisResult.contains("用户任务已完成") ||
                                   analysisResult.contains("主要任务完成") ||
                                   analysisResult.contains("所有目标完成") ||
                                   analysisResult.contains("TASK FINISHED") ||
                                   analysisResult.contains("无需进一步操作") ||
                                   analysisResult.contains("任务目标已完全实现") ||
                                   analysisResult.contains("停止后续步骤");
        
        // 检查非任务/对话场景：用户输入是问候、闲聊等，没有具体任务需要执行
        // 如果分析节点识别出这是非任务场景，应该直接终止循环，避免死循环
        boolean nonTaskScenario = analysisResult.contains("等待用户") ||
                                analysisResult.contains("没有具体") ||
                                analysisResult.contains("尚未提出") ||
                                analysisResult.contains("无需执行") ||
                                analysisResult.contains("非任务") ||
                                analysisResult.contains("对话场景") ||
                                analysisResult.contains("闲聊") ||
                                analysisResult.contains("no specific task") ||
                                analysisResult.contains("NO_TASK");
        
        // 如果完成度为100%，强制判定为完成（防止AI逻辑矛盾）
        if (progressComplete) {
            log.info("🎯 检测到完成度100%，强制判定任务完成");
            return true;
        }
        
        // 非任务场景检测：优先级高于 0% 检测
        // 当用户输入为问候/闲聊等非任务内容时，即使完成度为 0% 也应终止循环
        if (nonTaskScenario) {
            log.info("🛑 检测到非任务/对话场景（等待用户输入），标记为完成以终止循环");
            return true;
        }
        
        // 额外检查：如果完成度明确为0%，无论如何都不应该完成
        boolean zeroProgress = analysisResult.contains("完成度评估: ** 0%") ||
                             analysisResult.contains("完成度评估: 0%") ||
                             analysisResult.contains("完成度: 0%") ||
                             analysisResult.contains("进度: 0%");
        
        if (zeroProgress) {
            log.info("🚫 检测到完成度0%，强制判定任务未完成");
            return false;
        }
        
        boolean isCompleted = statusCompleted || explicitCompletion;
        
        if (isCompleted) {
            log.info("✅ 检测到任务完成信号: statusCompleted={}, progressComplete={}, explicitCompletion={}", 
                     statusCompleted, progressComplete, explicitCompletion);
        } else {
            log.info("🔄 任务尚未完成: statusCompleted={}, progressComplete={}, explicitCompletion={}", 
                     statusCompleted, progressComplete, explicitCompletion);
        }
        
        return isCompleted;
    }

    /**
     * 前置检测：判断用户消息是否为非任务场景（问候、闲聊等）
     * 在调用 LLM 之前进行快速判定，避免不必要的循环
     */
    private boolean isNonTaskMessage(String userMessage) {
        if (userMessage == null || userMessage.trim().isEmpty()) {
            return true;
        }
        
        String msg = userMessage.trim();
        
        // 极短消息（<=4字符）大概率是问候或单字输入
        if (msg.length() <= 4) {
            log.info("🔍 消息长度<=4，判定为非任务场景: {}", msg);
            return true;
        }
        
        // 纯问候/感谢词检测
        String lower = msg.toLowerCase();
        String[] greetingPatterns = {
            "你好", "您好", "嗨", "哈喽", "哈啰", "hello", "hi", "hey",
            "谢谢", "感谢", "thanks", "thank you",
            "早上好", "下午好", "晚上好", "早安", "晚安",
            "good morning", "good afternoon", "good evening",
            "在吗", "在不在", "有人吗",
        };
        
        for (String pattern : greetingPatterns) {
            if (lower.equals(pattern)) {
                log.info("🔍 消息完全匹配问候模式，判定为非任务场景: {}", msg);
                return true;
            }
        }
        
        // 纯标点或纯表情检测
        if (msg.matches("^[\\p{Punct}\\p{Space}]+$")) {
            log.info("🔍 消息仅包含标点/空格，判定为非任务场景");
            return true;
        }
        
        return false;
    }

    /**
     * 为非任务场景构建分析结果文本
     * 模拟 LLM 的标准输出格式，让下游节点正确识别 COMPLETED 状态
     */
    private String buildNonTaskAnalysisResult(String userMessage) {
        return String.format("""
                **任务状态分析:**
                检测到用户输入为问候/闲聊类消息（"%s"），属于非任务/对话场景，无需执行任何具体任务。
                
                **执行历史评估:**
                此为首轮对话，无执行历史需要评估。
                
                **下一步策略:**
                直接回应用户问候，无需进入多轮执行循环。
                
                **完成度评估:** 100%%
                
                **任务状态:** COMPLETED
                
                **注意:** 这是非任务场景，已完成处理。
                """, userMessage);
    }

    /**
     * 从共享 ChatMemory 加载会话对话历史
     * 
     * <p>用于在分析 prompt 中注入对话上下文，帮助 LLM 识别对话续接场景
     * （如用户问"我的上一句话是什么"），避免将其误判为新任务。</p>
     * 
     * @return 格式化的对话历史提示文本；若无历史则返回空提示
     */
    private String loadConversationHistory(String sessionId) {
        try {
            ChatMemory sharedMemory = applicationContext.getBean("sharedChatMemory", ChatMemory.class);
            List<Message> messages = sharedMemory.get(sessionId);
            
            if (messages == null || messages.isEmpty()) {
                return "";
            }
            
            StringBuilder sb = new StringBuilder();
            sb.append("**对话上下文（之前的交流记录）:**\n");
            for (Message msg : messages) {
                if (msg instanceof UserMessage userMsg) {
                    sb.append("用户: ").append(userMsg.getText()).append("\n");
                } else if (msg instanceof AssistantMessage assistantMsg) {
                    sb.append("AI: ").append(assistantMsg.getText()).append("\n");
                }
            }
            
            log.debug("Step1 加载对话上下文 [session={}, messages={}]", sessionId, messages.size());
            return sb.toString();
            
        } catch (Exception e) {
            log.debug("无法加载共享 ChatMemory: {}", e.getMessage());
            return "";
        }
    }

}
