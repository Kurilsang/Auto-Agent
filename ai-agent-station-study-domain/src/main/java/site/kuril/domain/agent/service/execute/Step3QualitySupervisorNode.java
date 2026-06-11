package site.kuril.domain.agent.service.execute;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import reactor.core.publisher.Flux;
import site.kuril.domain.agent.model.entity.AutoAgentExecuteResultEntity;
import org.springframework.stereotype.Service;
import site.kuril.domain.agent.model.entity.ExecuteCommandEntity;
import site.kuril.domain.agent.model.valobj.AiAgentClientFlowConfigVO;
import site.kuril.domain.agent.model.valobj.enums.AiClientTypeEnumVO;
import site.kuril.domain.agent.service.execute.factory.DefaultAutoAgentExecuteStrategyFactory;

// 移除静态导入，使用字符串常量

/**
 * Step3: 质量监督节点
 * 负责监督和评估执行质量，识别问题并提供改进建议
 */
@Slf4j
@Service("step3QualitySupervisorNode")
public class Step3QualitySupervisorNode extends AbstractExecuteSupport {

    @Override
    protected String doApply(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        log.info("\n🔍 === 执行第 {} 步：质量监督检查 ===", dynamicContext.getStep());
        
        // 从动态上下文中获取执行结果
        String executionResult = dynamicContext.getValue("executionResult");
        if (executionResult == null || executionResult.trim().isEmpty()) {
            log.warn("⚠️ 执行结果为空，跳过质量监督");
            return "SUPERVISION_SKIPPED";
        }
        
        // 构建监督提示词
        String supervisionPrompt = buildSupervisionPrompt(requestParameter, executionResult);

        // 获取质量监督客户端
        AiAgentClientFlowConfigVO supervisorConfig = dynamicContext.getAiAgentClientFlowConfigVOMap()
                .get(AiClientTypeEnumVO.QUALITY_SUPERVISOR_CLIENT.getCode());
        
        if (supervisorConfig == null) {
            log.error("❌ 未找到质量监督客户端配置");
            throw new RuntimeException("未找到质量监督客户端配置");
        }

        ChatClient chatClient = getChatClientByClientId(supervisorConfig.getClientId());

        // 流式执行质量监督
        log.info("🔍 开始质量监督检查（流式输出）...");
        Flux<String> flux = chatClient
                .prompt(supervisionPrompt)
                .options(OpenAiChatOptions.builder()
                        .model("gpt-4o")
                        .maxTokens(3000)
                        .temperature(0.2)
                        .build())
                .advisors(a -> a
                        .param("chat_memory_conversation_id", requestParameter.getSessionId() + "_supervisor")
                        .param("chat_memory_response_size", 1024)
                        .param("skip_rag", true))
                .stream().content();

        int step = dynamicContext.getStep();
        String supervisionResult = streamAndCollect(flux, "supervision", dynamicContext, step, requestParameter.getSessionId());

        // 将监督结果保存到动态上下文中
        dynamicContext.setValue("supervisionResult", supervisionResult);
        
        // 根据监督结果决定下一步行动
        processSupervisionDecision(dynamicContext, supervisionResult);
        
        // 更新完整的执行历史
        updateCompleteExecutionHistory(dynamicContext);
        
        // 增加步骤计数
        dynamicContext.setStep(dynamicContext.getStep() + 1);

        return "SUPERVISION_COMPLETED";
    }

    @Override
    public DefaultAutoAgentExecuteStrategyFactory.StrategyHandler<ExecuteCommandEntity, DefaultAutoAgentExecuteStrategyFactory.DynamicContext, String> 
            get(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        
        // 如果任务已完成或达到最大步数，进入总结阶段
        if (dynamicContext.isCompleted() || dynamicContext.getStep() > dynamicContext.getMaxStep()) {
            return getExecuteHandler("step4LogExecutionSummaryNode");
        }
        
        // 否则返回到Step1AnalyzerNode进行下一轮分析
        log.info("🔄 准备进入下一轮分析执行循环");
        return getExecuteHandler("step1AnalyzerNode");
    }

    /**
     * 构建监督提示词
     */
    private String buildSupervisionPrompt(ExecuteCommandEntity requestParameter, String executionResult) {
        return String.format("""
                **用户原始需求:** %s
                
                **执行结果:** %s
                
                **监督要求:** 请评估执行结果的质量，识别问题，并提供改进建议。
                
                **请严格按照以下格式输出:**
                
                **质量评估:**
                [对执行结果的整体质量评估]
                
                **问题识别:**
                [发现的问题和不足之处]
                
                **改进建议:**
                [具体的改进建议和优化方案]
                
                **质量评分:** [0-100]分
                
                **是否通过:** [PASS/FAIL/OPTIMIZE]
                """, requestParameter.getMessage(), executionResult);
    }
    
    /**
     * 处理监督决策
     */
    private void processSupervisionDecision(DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext, 
                                          String supervisionResult) {
        // ===== 循环重复检测：防止死循环 =====
        String currentExecutionResult = dynamicContext.getValue("executionResult");
        if (currentExecutionResult != null && dynamicContext.getPreviousRoundExecutionResult() != null) {
            if (isContentRepeating(dynamicContext.getPreviousRoundExecutionResult(), currentExecutionResult)) {
                int repeatCount = dynamicContext.getConsecutiveRepeatCount() + 1;
                dynamicContext.setConsecutiveRepeatCount(repeatCount);
                log.warn("⚠️ 检测到重复执行内容（第{}次连续重复），疑似死循环", repeatCount);
                if (repeatCount >= 2) {
                    log.warn("🛑 连续重复{}次，强制终止循环以避免死循环", repeatCount);
                    dynamicContext.setCompleted(true);
                    return;
                }
            } else {
                // 内容有变化，重置重复计数
                dynamicContext.setConsecutiveRepeatCount(0);
            }
        }
        // 保存本轮执行结果供下一轮比较
        dynamicContext.setPreviousRoundExecutionResult(currentExecutionResult);
        
        // 使用宽松正则匹配解析监督决策
        String decision = parseSupervisionDecision(supervisionResult);
        switch (decision) {
            case "FAIL":
                log.info("❌ 质量检查未通过，需要重新执行");
                dynamicContext.setCurrentTask("根据质量监督的建议重新执行任务");
                break;
            case "OPTIMIZE":
                log.info("🔧 质量检查建议优化，继续改进");
                dynamicContext.setCurrentTask("根据质量监督的建议优化执行结果");
                break;
            case "PASS":
                log.info("✅ 质量检查通过，任务完成");
                dynamicContext.setCompleted(true);
                break;
            default:
                // 默认情况：监督输出格式不匹配，检查是否为非任务/对话场景
                handleUnrecognizedDecision(dynamicContext, supervisionResult);
                break;
        }
    }

    /**
     * 更新完整的执行历史
     */
    private void updateCompleteExecutionHistory(DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) {
        String stepSummary = String.format("""
                
                === 第 %d 步完整记录 ===
                【分析阶段】%s
                【执行阶段】%s
                【监督阶段】%s
                """, 
                dynamicContext.getStep(), 
                extractSummary(dynamicContext.getValue("analysisResult")), 
                extractSummary(dynamicContext.getValue("executionResult")),
                extractSummary(dynamicContext.getValue("supervisionResult")));
        
        // 更新执行历史（替换当前步骤的记录）
        StringBuilder history = dynamicContext.getExecutionHistory();
        String currentHistory = history.toString();
        
        // 移除当前步骤的不完整记录，添加完整记录
        String incompletePattern = "=== 第 " + dynamicContext.getStep() + " 步执行记录 ===";
        int lastIncompleteIndex = currentHistory.lastIndexOf(incompletePattern);
        if (lastIncompleteIndex >= 0) {
            history.setLength(lastIncompleteIndex);
        }
        
        history.append(stepSummary);
        log.info("📋 完整执行历史已更新");
    }

    /**
     * 提取结果摘要
     */
    /**
     * 使用宽松正则匹配解析监督决策结果
     * 支持多种格式变体：全角/半角冒号、markdown加粗、多余空格等
     * 
     * @param supervisionResult 监督输出文本
     * @return "PASS" / "FAIL" / "OPTIMIZE" / "UNKNOWN"
     */
    private String parseSupervisionDecision(String supervisionResult) {
        if (supervisionResult == null) {
            return "UNKNOWN";
        }
        
        // 提取"是否通过"后面的内容，支持多种格式：
        // 是否通过: PASS | 是否通过：PASS | **是否通过:** PASS | 是否通过: **PASS** 等
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(
            "是否通过[：:\\s*]+(PASS|FAIL|OPTIMIZE)",
            java.util.regex.Pattern.CASE_INSENSITIVE
        );
        java.util.regex.Matcher matcher = pattern.matcher(supervisionResult);
        
        if (matcher.find()) {
            return matcher.group(1).toUpperCase();
        }
        
        // 备选：如果文本中包含明确的质量结论关键词
        String lower = supervisionResult.toLowerCase();
        if (lower.contains("质量通过") || lower.contains("审核通过") || lower.contains("检查通过")) {
            log.info("🔍 通过关键词推断决策为 PASS");
            return "PASS";
        }
        
        return "UNKNOWN";
    }

    /**
     * 处理无法识别的监督决策输出
     * 检查是否为对话/非任务场景，避免陷入死循环
     */
    private void handleUnrecognizedDecision(
            DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext,
            String supervisionResult) {
        
        // 检查监督输出是否为对话式回复（非标准格式）
        boolean isConversationalOutput = supervisionResult.contains("请问") ||
                                        supervisionResult.contains("有什么") ||
                                        supervisionResult.contains("你好") ||
                                        supervisionResult.contains("您好") ||
                                        supervisionResult.contains("感谢") ||
                                        supervisionResult.contains("谢谢");
        
        // 检查当前任务是否为简单问候/非任务输入
        String currentTask = dynamicContext.getCurrentTask();
        boolean isShortGreeting = currentTask != null && 
                                currentTask.length() <= 10 &&
                                (currentTask.contains("你好") ||
                                 currentTask.contains("您好") ||
                                 currentTask.contains("谢谢") ||
                                 currentTask.contains("感谢") ||
                                 currentTask.contains("Hi") ||
                                 currentTask.contains("Hello"));
        
        if (isConversationalOutput || isShortGreeting) {
            log.info("✅ 检测到对话/非任务场景，监督结果非标准格式，自动判定为PASS");
            dynamicContext.setCompleted(true);
        } else {
            log.info("🔄 监督决策无法识别，继续执行下一轮任务");
        }
    }

    private String extractSummary(String content) {
        if (content == null || content.trim().isEmpty()) {
            return "无内容";
        }
        
        // 简化处理：取前150个字符作为摘要
        String summary = content.trim();
        if (summary.length() > 150) {
            summary = summary.substring(0, 150) + "...";
        }
        
        return summary;
    }

    /**
     * 检测两轮执行内容是否高度重复（死循环迹象）
     * 使用简化版 Jaccard 相似度：比较两个文本中共同出现的单词比例
     */
    private boolean isContentRepeating(String previous, String current) {
        if (previous == null || current == null) {
            return false;
        }
        
        // 取前500字符比较，避免超长文本
        String prev = previous.length() > 500 ? previous.substring(0, 500) : previous;
        String curr = current.length() > 500 ? current.substring(0, 500) : current;
        
        // 归一化：去空白、转小写
        String prevNormalized = prev.replaceAll("\\s+", " ").toLowerCase().trim();
        String currNormalized = curr.replaceAll("\\s+", " ").toLowerCase().trim();
        
        // 短文本完全一致检测
        if (prevNormalized.length() < 50 || currNormalized.length() < 50) {
            return prevNormalized.equals(currNormalized);
        }
        
        // 计算简化的包含率：短文本中有多少比例的内容出现在长文本中
        String shorter = prevNormalized.length() <= currNormalized.length() ? prevNormalized : currNormalized;
        String longer = prevNormalized.length() > currNormalized.length() ? prevNormalized : currNormalized;
        
        // 将较短文本拆分为词组（3-gram），检查在长文本中的覆盖比例
        int totalGrams = 0;
        int matchedGrams = 0;
        int gramSize = 3;
        for (int i = 0; i <= shorter.length() - gramSize; i++) {
            String gram = shorter.substring(i, i + gramSize);
            totalGrams++;
            if (longer.contains(gram)) {
                matchedGrams++;
            }
        }
        
        if (totalGrams == 0) {
            return false;
        }
        
        double similarity = (double) matchedGrams / totalGrams;
        boolean isRepeating = similarity > 0.85;
        
        if (isRepeating) {
            log.info("🔁 内容相似度: {:.1f}%%, 判定为重复", similarity * 100);
        }
        
        return isRepeating;
    }

}
