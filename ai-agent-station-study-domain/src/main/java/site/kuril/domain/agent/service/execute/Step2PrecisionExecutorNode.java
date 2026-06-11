package site.kuril.domain.agent.service.execute;

import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import io.modelcontextprotocol.client.McpSyncClient;
import reactor.core.publisher.Flux;
import site.kuril.domain.agent.model.entity.AutoAgentExecuteResultEntity;
import org.springframework.stereotype.Service;
import site.kuril.domain.agent.model.entity.ExecuteCommandEntity;
import site.kuril.domain.agent.model.valobj.AiAgentClientFlowConfigVO;
import site.kuril.domain.agent.model.valobj.AiClientVO;
import site.kuril.domain.agent.model.valobj.enums.AiClientTypeEnumVO;
import site.kuril.domain.agent.service.execute.factory.DefaultAutoAgentExecuteStrategyFactory;

import java.util.Arrays;
import java.util.List;

// 移除静态导入，使用字符串常量

/**
 * Step2: 精准执行节点
 * 负责根据分析师的策略，执行具体的任务步骤
 */
@Slf4j
@Service("step2PrecisionExecutorNode")
public class Step2PrecisionExecutorNode extends AbstractExecuteSupport {

    @Override
    protected String doApply(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        log.info("\n⚡ === 执行第 {} 步：精准任务执行 ===", dynamicContext.getStep());
        
        // 从动态上下文中获取分析结果
        String analysisResult = dynamicContext.getValue("analysisResult");
        if (analysisResult == null || analysisResult.trim().isEmpty()) {
            log.warn("⚠️ 分析结果为空，使用默认执行策略");
            analysisResult = "执行当前任务步骤";
        }
        
        // 构建执行提示词
        String executionPrompt = buildExecutionPrompt(analysisResult);

        // 获取精准执行客户端
        AiAgentClientFlowConfigVO executorConfig = dynamicContext.getAiAgentClientFlowConfigVOMap()
                .get(AiClientTypeEnumVO.PRECISION_EXECUTOR_CLIENT.getCode());
        
        if (executorConfig == null) {
            log.error("❌ 未找到精准执行客户端配置");
            throw new RuntimeException("未找到精准执行客户端配置");
        }

        ChatClient chatClient = getChatClientByClientId(executorConfig.getClientId());

        // 获取MCP客户端用于工具调用（动态从 AiClientVO.mcpBeanNameList 获取）
        McpSyncClient[] mcpClients = getMcpClientsForClient(executorConfig.getClientId());
        
        // 执行具体任务
        log.info("🔧 开始精准任务执行（流式输出）...");
        
        // MCP 工具已在 ChatClient 构建阶段集成（通过 defaultOptions 注入）
        // 执行时无需重复配置，ChatClient 会使用构建时注入的默认工具回调
        if (mcpClients.length > 0) {
            log.info("🛠️ ChatClient已集成{}个MCP工具（构建阶段注入）", mcpClients.length);
        } else {
            log.warn("⚠️ 未配置MCP工具，使用纯文本模式执行");
        }
        
        Flux<String> flux = chatClient
                .prompt(executionPrompt)
                .advisors(a -> a
                        .param("chat_memory_conversation_id", requestParameter.getSessionId() + "_executor")
                        .param("chat_memory_response_size", 1024)
                        .param("skip_rag", true))
                .stream().content();

        int step = dynamicContext.getStep();
        String executionResult = streamAndCollect(flux, "execution", dynamicContext, step, requestParameter.getSessionId());

        // 将执行结果保存到动态上下文中
        dynamicContext.setValue("executionResult", executionResult);
        
        // 更新执行历史
        updateExecutionHistory(dynamicContext, analysisResult, executionResult);

        return "EXECUTION_COMPLETED";
    }

    @Override
    public DefaultAutoAgentExecuteStrategyFactory.StrategyHandler<ExecuteCommandEntity, DefaultAutoAgentExecuteStrategyFactory.DynamicContext, String> 
            get(ExecuteCommandEntity requestParameter, DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext) throws Exception {
        // 路由到质量监督节点
        return getExecuteHandler("step3QualitySupervisorNode");
    }

    /**
     * 构建执行提示词
     */
    private String buildExecutionPrompt(String analysisResult) {
        return String.format("""
                **分析师策略:** %s
                
                **执行指令:** 根据上述分析师的策略，执行具体的任务步骤。
                
                **🔧 可用工具说明:**
                - **FileSystem工具**: 用于创建、读取、写入文件（如创建.txt、.md、.java等文件）
                - **CSDN文章发布工具**: 用于将文章发布到CSDN平台并返回真实的文章URL
                - **其他工具**: 根据任务需要调用相应的工具
                
                **⚠️ 重要执行要求:**
                1. **必须实际使用工具**: 不能只描述过程，必须真正调用相应的工具
                2. **必须返回真实结果**: 如果涉及文件创建或文章发布，必须返回实际的文件路径或URL
                3. **工具调用优先**: 如果任务涉及文件操作或发布操作，优先使用相应的MCP工具
                4. **严格按照策略执行**: 完全按照分析师的策略执行，不要跳过任何步骤
                
                **📋 特别注意:**
                - 如果任务是"写文章并发布到CSDN"，必须：
                  1. 使用FileSystem工具创建实际的文章文件（.md或.txt格式）
                  2. 使用CSDN发布工具将文章发布并获取真实的URL
                  3. 在执行结果中提供真实的文件路径和CSDN文章链接
                - 禁止使用占位符如"[待填写链接]"或"[链接示例]"
                - 必须提供可验证的实际结果
                
                **请严格按照以下格式输出:**
                
                **执行目标:**
                [明确的执行目标]
                
                **执行过程:**
                [详细的执行步骤，包括实际调用的工具和参数]
                
                **执行结果:**
                [具体的执行成果，包括真实的文件路径、URL等]
                
                **质量检查:**
                [对执行结果的自我质量评估，确认工具调用成功]
                """, analysisResult);
    }
    
    /**
     * 提取结果摘要
     */
    private String extractSummary(String content) {
        if (content == null || content.trim().isEmpty()) {
            return "无内容";
        }
        
        // 简化处理：取前200个字符作为摘要
        String summary = content.trim();
        if (summary.length() > 200) {
            summary = summary.substring(0, 200) + "...";
        }
        
        return summary;
    }

    /**
     * 更新执行历史
     */
    private void updateExecutionHistory(DefaultAutoAgentExecuteStrategyFactory.DynamicContext dynamicContext, 
                                      String analysisResult, String executionResult) {
        String stepSummary = String.format("""
                
                === 第 %d 步执行记录 ===
                【分析阶段】%s
                【执行阶段】%s
                """, dynamicContext.getStep(), 
                extractSummary(analysisResult), 
                extractSummary(executionResult));
        
        dynamicContext.getExecutionHistory().append(stepSummary);
        log.info("📋 执行历史已更新");
    }
    
    /**
     * 获取指定客户端的MCP客户端（动态从 AiClientVO.mcpBeanNameList 获取）
     * 不再硬编码 MCP ID，而是从数据库配置中动态读取
     */
    private McpSyncClient[] getMcpClientsForClient(String clientId) {
        try {
            java.util.List<McpSyncClient> mcpClientList = new java.util.ArrayList<>();
            
            // 从数据库动态获取 client 配置
            List<AiClientVO> clientVOList = repository.AiClientVOByClientIds(Arrays.asList(clientId));
            if (clientVOList == null || clientVOList.isEmpty()) {
                log.warn("⚠️ 未找到客户端配置: clientId={}", clientId);
                return new McpSyncClient[0];
            }
            
            AiClientVO clientVO = clientVOList.get(0);
            List<String> mcpBeanNameList = clientVO.getMcpBeanNameList();
            
            if (mcpBeanNameList == null || mcpBeanNameList.isEmpty()) {
                log.info("客户端 {} 未配置MCP工具", clientId);
                return new McpSyncClient[0];
            }
            
            log.info("动态获取MCP工具列表: clientId={}, mcpBeanNames={}", clientId, mcpBeanNameList);
            
            for (String mcpBeanName : mcpBeanNameList) {
                try {
                    Object mcpBean = getBean(mcpBeanName);
                    if (mcpBean instanceof McpSyncClient) {
                        McpSyncClient mcpClient = (McpSyncClient) mcpBean;
                        mcpClientList.add(mcpClient);
                        log.info("✅ 成功获取MCP客户端: beanName={}", mcpBeanName);
                    } else {
                        log.warn("⚠️ MCP Bean类型不正确: beanName={}, actualType={}", 
                                mcpBeanName, mcpBean != null ? mcpBean.getClass().getName() : "null");
                    }
                } catch (Exception e) {
                    log.warn("⚠️ 无法获取MCP Bean: beanName={}, 错误: {}", mcpBeanName, e.getMessage());
                }
            }
            
            log.info("MCP客户端获取完成: clientId={}, 成功获取 {} 个", clientId, mcpClientList.size());
            return mcpClientList.toArray(new McpSyncClient[0]);
            
        } catch (Exception e) {
            log.error("❌ 获取MCP客户端时出错: clientId={}, 错误: {}", clientId, e.getMessage(), e);
            return new McpSyncClient[0];
        }
    }

}
