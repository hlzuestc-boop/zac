package com.example.demoailocation;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class SessionMemoryTests {

    @Autowired
    private ChatClient chatClient;

    @Autowired
    private SessionService sessionService;

    @MockitoBean
    private ChatModel chatModel;

    @Test
    void remembersHistoryPerSessionAndRemovesItOnDelete() {
        when(chatModel.getOptions()).thenReturn(OllamaChatOptions.builder().build());
        when(chatModel.call(any(Prompt.class))).thenAnswer(invocation -> {
            Prompt prompt = invocation.getArgument(0);
            List<Message> instructions = prompt.getInstructions();
            String lastUserText = instructions.get(instructions.size() - 1).getText();
            return new ChatResponse(List.of(new Generation(new AssistantMessage("reply:" + lastUserText))));
        });

        String first = chatClient.prompt()
                .user("我叫小明")
                .advisors(SessionAdvisors.session("session-a"))
                .call()
                .content();
        assertThat(first).isEqualTo("reply:我叫小明");

        String second = chatClient.prompt()
                .user("我叫什么名字？")
                .advisors(SessionAdvisors.session("session-a"))
                .call()
                .content();
        assertThat(second).isEqualTo("reply:我叫什么名字？");

        // 不同会话之间互不共享记忆
        chatClient.prompt()
                .user("你好")
                .advisors(SessionAdvisors.session("session-b"))
                .call()
                .content();

        ArgumentCaptor<Prompt> captor = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel, times(3)).call(captor.capture());

        List<Message> secondPrompt = captor.getAllValues().get(1).getInstructions();
        assertThat(secondPrompt).extracting(Message::getText)
                .contains("我叫小明", "reply:我叫小明", "我叫什么名字？");

        List<Message> otherSessionPrompt = captor.getAllValues().get(2).getInstructions();
        assertThat(otherSessionPrompt).extracting(Message::getText)
                .doesNotContain("我叫小明", "reply:我叫小明");

        // 清除会话后记忆一并删除
        assertThat(sessionService.findById("session-a")).isNotNull();
        sessionService.delete("session-a");
        assertThat(sessionService.findById("session-a")).isNull();
    }
}
