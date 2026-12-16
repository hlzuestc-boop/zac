package com.example.demoailocation.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CommonConfiguration {

    /**
     * 每次请求最多带入模型的历史消息条数（窗口会按完整轮次对齐，避免截断工具调用）
     */
    private static final int MAX_HISTORY_MESSAGES = 20;

    /**
     * 会话存储：演示环境使用内存实现，重启后会话会丢失。
     * 如需持久化到数据库，可替换为 JdbcSessionRepository（spring-ai-session-jdbc）。
     */
    @Bean
    public SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    public ChatClient chatClient(ChatModel model, SessionService sessionService) {
        return ChatClient.builder(model)
                .defaultSystem("你是可爱的助手，名字叫小团团")
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .defaultAdvisors(SessionAdvisors.builder(sessionService)
                        .memory(memory -> memory.eventFilter(
                                EventFilter.active().toBuilder().lastN(MAX_HISTORY_MESSAGES).build()))
                        .build())
                .build();
    }
}
