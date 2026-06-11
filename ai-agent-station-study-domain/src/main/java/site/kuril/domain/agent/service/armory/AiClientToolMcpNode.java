package site.kuril.domain.agent.service.armory;

import com.alibaba.fastjson.JSON;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientSseClientTransport;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import site.kuril.domain.agent.model.entity.ArmoryCommandEntity;
import site.kuril.domain.agent.model.valobj.AiAgentEnumVO;
import site.kuril.domain.agent.model.valobj.AiClientToolMcpVO;
import site.kuril.domain.agent.service.armory.factory.DefaultArmoryStrategyFactory;

import java.net.HttpURLConnection;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * AI客户端MCP工具节点
 * 用于构建和注册McpSyncClient对象到Spring容器
 */
@Slf4j
@Service
public class AiClientToolMcpNode extends AbstractArmorySupport {

    /** 最大重试次数 */
    private static final int MAX_RETRIES = 3;
    /** 重试间隔基数（毫秒） */
    private static final long RETRY_BASE_DELAY_MS = 2000;
    /** 服务器健康检查连接超时（毫秒） */
    private static final int HEALTH_CHECK_TIMEOUT_MS = 5000;

    @Override
    protected String doApply(ArmoryCommandEntity requestParameter, Object dynamicContext) throws Exception {
        log.info("Ai Agent 构建节点，Tool MCP 工具配置{}", JSON.toJSONString(requestParameter));

        DefaultArmoryStrategyFactory.DynamicContext context = (DefaultArmoryStrategyFactory.DynamicContext) dynamicContext;
        List<AiClientToolMcpVO> aiClientToolMcpList = context.getValue(dataName());

        if (aiClientToolMcpList == null || aiClientToolMcpList.isEmpty()) {
            log.warn("没有需要被初始化的 ai client tool mcp");
            return "SUCCESS";
        }

        for (AiClientToolMcpVO aiClientToolMcpVO : aiClientToolMcpList) {
            log.info("处理MCP配置: mcpId={}, mcpName={}, transportType={}", 
                    aiClientToolMcpVO.getMcpId(), 
                    aiClientToolMcpVO.getMcpName(), 
                    aiClientToolMcpVO.getTransportType());

            // 构建MCP客户端
            log.info("开始创建MCP客户端: mcpId={}", aiClientToolMcpVO.getMcpId());
            McpSyncClient mcpClient = createMcpClient(aiClientToolMcpVO);
            
            if (mcpClient != null) {
                // 注册Bean对象
                registerBean(beanName(aiClientToolMcpVO.getMcpId()), McpSyncClient.class, mcpClient);
                
                log.info("成功创建MCP客户端: mcpId={}, mcpName={}, transportType={}, beanName={}", 
                        aiClientToolMcpVO.getMcpId(), 
                        aiClientToolMcpVO.getMcpName(),
                        aiClientToolMcpVO.getTransportType(),
                        beanName(aiClientToolMcpVO.getMcpId()));
            } else {
                log.warn("MCP客户端创建失败: mcpId={}, transportType={}", 
                        aiClientToolMcpVO.getMcpId(), 
                        aiClientToolMcpVO.getTransportType());
            }
        }

        return "SUCCESS";
    }

    /**
     * 获取下一个处理节点
     */
    public DefaultArmoryStrategyFactory.StrategyHandler<ArmoryCommandEntity, DefaultArmoryStrategyFactory.DynamicContext, String> get(
            ArmoryCommandEntity requestParameter, 
            DefaultArmoryStrategyFactory.DynamicContext dynamicContext) throws Exception {
        
        try {
            // 通过ApplicationContext获取下一个节点，避免循环依赖
            AiClientModelNode aiClientModelNode = applicationContext.getBean(AiClientModelNode.class);
            log.info("✅ 成功获取 AiClientModelNode: {}", aiClientModelNode.getClass().getSimpleName());
            
            return new DefaultArmoryStrategyFactory.StrategyHandler<ArmoryCommandEntity, DefaultArmoryStrategyFactory.DynamicContext, String>() {
                @Override
                public String apply(ArmoryCommandEntity entity, DefaultArmoryStrategyFactory.DynamicContext context) throws Exception {
                    return aiClientModelNode.process(entity, context);
                }
            };
        } catch (Exception e) {
            log.error("⚠️ 获取AiClientModelNode失败: {}", e.getMessage());
            return null;
        }
    }

    @Override
    protected String beanName(String beanId) {
        return AiAgentEnumVO.AI_CLIENT_TOOL_MCP.getBeanName(beanId);
    }

    @Override
    protected String dataName() {
        return AiAgentEnumVO.AI_CLIENT_TOOL_MCP.getDataName();
    }

    @Override
    protected String router(ArmoryCommandEntity requestParameter, Object dynamicContext) throws Exception {
        // 路由到下一个节点
        DefaultArmoryStrategyFactory.StrategyHandler<ArmoryCommandEntity, DefaultArmoryStrategyFactory.DynamicContext, String> nextHandler = 
                get(requestParameter, (DefaultArmoryStrategyFactory.DynamicContext) dynamicContext);
        
        if (nextHandler != null) {
            return nextHandler.apply(requestParameter, (DefaultArmoryStrategyFactory.DynamicContext) dynamicContext);
        }
        
        return "SUCCESS";
    }

    /**
     * 创建MCP客户端（带重试机制）
     * 根据传输类型和配置创建相应的MCP客户端
     * 支持 SSE 和 STDIO 两种传输方式，连接失败时自动重试
     */
    private McpSyncClient createMcpClient(AiClientToolMcpVO mcpConfig) {
        String transportType = mcpConfig.getTransportType();
        
        if (!"sse".equals(transportType) && !"stdio".equals(transportType)) {
            log.warn("不支持的传输类型: {}, mcpId={}", transportType, mcpConfig.getMcpId());
            return null;
        }
        
        Exception lastException = null;
        
        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            try {
                log.info("创建MCP客户端: mcpId={}, transportType={}, 第{}次尝试（共{}次）", 
                        mcpConfig.getMcpId(), transportType, attempt, MAX_RETRIES);
                
                McpSyncClient client;
                if ("sse".equals(transportType)) {
                    client = createSseMcpClient(mcpConfig);
                } else {
                    client = createStdioMcpClient(mcpConfig);
                }
                
                if (client != null) {
                    log.info("MCP客户端创建成功: mcpId={}, transportType={}, 第{}次尝试成功", 
                            mcpConfig.getMcpId(), transportType, attempt);
                    return client;
                }
                
                log.warn("MCP客户端创建返回null: mcpId={}, 第{}次尝试", mcpConfig.getMcpId(), attempt);
                
                // 返回 null 也需要等待后重试（如健康检查失败的情况）
                if (attempt < MAX_RETRIES) {
                    long delayMs = RETRY_BASE_DELAY_MS * attempt;
                    log.info("等待 {} ms 后重试: mcpId={}", delayMs, mcpConfig.getMcpId());
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        log.error("重试等待被中断: mcpId={}", mcpConfig.getMcpId());
                        break;
                    }
                }
                
            } catch (Exception e) {
                lastException = e;
                log.warn("创建MCP客户端失败: mcpId={}, transportType={}, 第{}次尝试, 错误: {}", 
                        mcpConfig.getMcpId(), transportType, attempt, e.getMessage());
                
                if (attempt < MAX_RETRIES) {
                    long delayMs = RETRY_BASE_DELAY_MS * attempt;
                    log.info("等待 {} ms 后重试: mcpId={}", delayMs, mcpConfig.getMcpId());
                    try {
                        Thread.sleep(delayMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        log.error("重试等待被中断: mcpId={}", mcpConfig.getMcpId());
                        break;
                    }
                }
            }
        }
        
        log.error("MCP客户端创建最终失败（已重试{}次）: mcpId={}, transportType={}, mcpName={}, 最后错误: {}", 
                MAX_RETRIES, mcpConfig.getMcpId(), mcpConfig.getTransportType(), mcpConfig.getMcpName(),
                lastException != null ? lastException.getMessage() : "unknown");
        return null;
    }

    /**
     * 创建SSE类型的MCP客户端（带服务器存活检查）
     */
    private McpSyncClient createSseMcpClient(AiClientToolMcpVO mcpConfig) {
        log.info("创建SSE MCP客户端: mcpId={}, mcpName={}", mcpConfig.getMcpId(), mcpConfig.getMcpName());
        
        AiClientToolMcpVO.TransportConfigSse sseConfig = mcpConfig.getTransportConfigSse();
        if (sseConfig == null) {
            log.warn("SSE配置为空，无法创建客户端: mcpId={}", mcpConfig.getMcpId());
            return null;
        }
        
        String baseUri = sseConfig.getBaseUri();
        if (baseUri == null || baseUri.isEmpty()) {
            log.warn("SSE baseUri 为空，无法创建客户端: mcpId={}", mcpConfig.getMcpId());
            return null;
        }
        
        try {
            // 1. MCP 服务器存活检查（连接前验证服务器是否可达）
            boolean serverAlive = checkSseServerHealth(baseUri);
            if (!serverAlive) {
                log.error("❌ MCP SSE 服务器不可达: mcpId={}, mcpName={}, baseUri={}。请确认：\n" +
                        "  1. MCP 服务器是否已启动\n" +
                        "  2. baseUri 配置是否正确: {}\n" +
                        "  3. 网络连接是否正常（防火墙/代理）\n" +
                        "  4. 如果服务器在其他主机，请确认跨域访问配置", 
                        mcpConfig.getMcpId(), mcpConfig.getMcpName(), baseUri, baseUri);
                return null;
            }
            log.info("✅ MCP SSE 服务器存活检查通过: mcpId={}, baseUri={}", mcpConfig.getMcpId(), baseUri);
            
            // 2. 创建SSE传输
            HttpClientSseClientTransport transport;
            if (sseConfig.getSseEndpoint() != null && !sseConfig.getSseEndpoint().isEmpty()) {
                transport = HttpClientSseClientTransport.builder(baseUri)
                        .sseEndpoint(sseConfig.getSseEndpoint())
                        .build();
                log.info("SSE传输配置: baseUri={}, sseEndpoint={}", baseUri, sseConfig.getSseEndpoint());
            } else {
                transport = HttpClientSseClientTransport.builder(baseUri).build();
                log.info("SSE传输配置: baseUri={}（使用默认端点）", baseUri);
            }
            
            // 3. 创建MCP同步客户端
            McpSyncClient mcpClient = McpClient.sync(transport)
                    .requestTimeout(Duration.ofSeconds(mcpConfig.getRequestTimeout()))
                    .build();
            
            // 4. 初始化客户端（验证连接可用性）
            log.info("正在初始化MCP客户端: mcpId={}, baseUri={}", mcpConfig.getMcpId(), baseUri);
            var initResult = mcpClient.initialize();
            log.info("✅ SSE MCP客户端初始化成功: mcpId={}, mcpName={}, baseUri={}, initResult={}", 
                    mcpConfig.getMcpId(), mcpConfig.getMcpName(), baseUri, initResult);
            
            return mcpClient;
            
        } catch (Exception e) {
            log.error("❌ 创建SSE MCP客户端失败: mcpId={}, mcpName={}, baseUri={}。错误原因: {}\n" +
                    "可能的原因：\n" +
                    "  1. SSE 端点路径不正确（当前 baseUri: {}）\n" +
                    "  2. MCP 服务器版本不兼容\n" +
                    "  3. 服务器启动但 MCP 协议握手失败\n" +
                    "  4. 请求超时（当前超时: {}秒）\n" +
                    "  建议：检查 MCP 服务器日志，确认 SSE 端点是否就绪", 
                    mcpConfig.getMcpId(), mcpConfig.getMcpName(), baseUri, 
                    e.getMessage(), baseUri, mcpConfig.getRequestTimeout(), e);
            return null;
        }
    }

    /**
     * 检查 SSE MCP 服务器是否存活
     * 通过 HTTP HEAD/GET 请求检查 baseUri 是否可达
     */
    private boolean checkSseServerHealth(String baseUri) {
        try {
            URI uri = URI.create(baseUri);
            HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setRequestMethod("HEAD");
            connection.setConnectTimeout(HEALTH_CHECK_TIMEOUT_MS);
            connection.setReadTimeout(HEALTH_CHECK_TIMEOUT_MS);
            connection.setInstanceFollowRedirects(true);
            
            int responseCode = connection.getResponseCode();
            connection.disconnect();
            
            // 任何 2xx/3xx 响应都认为服务器可达
            boolean reachable = (responseCode >= 200 && responseCode < 400);
            log.debug("SSE服务器健康检查: baseUri={}, responseCode={}, reachable={}", 
                    baseUri, responseCode, reachable);
            return reachable;
            
        } catch (java.net.ConnectException e) {
            log.warn("SSE服务器连接被拒绝: baseUri={}，服务可能未启动", baseUri);
            return false;
        } catch (java.net.SocketTimeoutException e) {
            log.warn("SSE服务器连接超时: baseUri={}，超时时间={}ms", baseUri, HEALTH_CHECK_TIMEOUT_MS);
            return false;
        } catch (java.net.UnknownHostException e) {
            log.warn("SSE服务器地址无法解析: baseUri={}", baseUri);
            return false;
        } catch (Exception e) {
            log.warn("SSE服务器健康检查异常: baseUri={}, 错误: {}", baseUri, e.getMessage());
            // 无法确认状态时，返回 true 让后续流程尝试连接（由 createSseMcpClient 的异常处理兜底）
            return true;
        }
    }

    /**
     * 创建STDIO类型的MCP客户端
     */
    private McpSyncClient createStdioMcpClient(AiClientToolMcpVO mcpConfig) {
        log.info("创建STDIO MCP客户端: mcpId={}", mcpConfig.getMcpId());
        
        AiClientToolMcpVO.TransportConfigStdio stdioConfig = mcpConfig.getTransportConfigStdio();
        if (stdioConfig == null || stdioConfig.getStdio() == null || stdioConfig.getStdio().isEmpty()) {
            log.warn("STDIO配置为空，无法创建客户端: mcpId={}", mcpConfig.getMcpId());
            return null;
        }
        
        try {
            // 获取第一个stdio配置（通常只有一个）
            Map.Entry<String, AiClientToolMcpVO.TransportConfigStdio.Stdio> firstEntry = 
                    stdioConfig.getStdio().entrySet().iterator().next();
            AiClientToolMcpVO.TransportConfigStdio.Stdio stdio = firstEntry.getValue();
            
            log.info("STDIO配置详情: key={}, command={}, args={}", 
                    firstEntry.getKey(), stdio.getCommand(), 
                    stdio.getArgs() != null ? String.join(" ", stdio.getArgs()) : "null");
            
            // 构建服务器参数
            ServerParameters.Builder paramBuilder = ServerParameters.builder(stdio.getCommand());
            
            // 添加参数
            if (stdio.getArgs() != null && stdio.getArgs().length > 0) {
                paramBuilder.args(stdio.getArgs());
                log.info("添加命令参数: {}", String.join(" ", stdio.getArgs()));
            }
            
            // 注意：当前版本的ServerParameters可能不支持environment方法
            // 如果需要环境变量，可能需要通过其他方式设置
            
            ServerParameters serverParams = paramBuilder.build();
            
            // 创建STDIO传输
            StdioClientTransport transport = new StdioClientTransport(serverParams);
            
            // 创建MCP同步客户端
            McpSyncClient mcpClient = McpClient.sync(transport)
                    .requestTimeout(Duration.ofSeconds(mcpConfig.getRequestTimeout()))
                    .build();
            
            // 初始化客户端
            var initResult = mcpClient.initialize();
            log.info("STDIO MCP客户端初始化成功: mcpId={}, command={}, initResult={}", 
                    mcpConfig.getMcpId(), stdio.getCommand(), initResult);
            
            return mcpClient;
            
        } catch (Exception e) {
            log.error("创建STDIO MCP客户端失败: mcpId={}, 错误: {}", mcpConfig.getMcpId(), e.getMessage(), e);
            return null;
        }
    }

} 