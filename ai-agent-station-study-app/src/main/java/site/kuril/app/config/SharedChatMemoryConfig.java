package site.kuril.app.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.InMemoryChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 共享 ChatMemory 配置
 * 
 * <p>提供一个全局共享的 {@link ChatMemory} Bean（单例），
 * 基于 {@link MessageWindowChatMemory} + {@link InMemoryChatMemoryRepository}，
 * 供 {@link org.springframework.ai.chat.client.advisor.PromptChatMemoryAdvisor} 使用，
 * 实现跨请求的多轮对话记忆。</p>
 * 
 * <p>内部通过 conversation_id（sessionId）隔离不同会话的对话历史。</p>
 */
@Configuration
public class SharedChatMemoryConfig {

    @Bean
    public ChatMemory sharedChatMemory() {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(new InMemoryChatMemoryRepository())
                .maxMessages(50)
                .build();
    }
}
