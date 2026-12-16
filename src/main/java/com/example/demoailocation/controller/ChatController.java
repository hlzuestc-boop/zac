package com.example.demoailocation.controller;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class ChatController {

    /**
     * 响应头：返回本次对话实际使用的会话 ID，未传 sessionId 时为新生成的 UUID
     */
    public static final String SESSION_ID_HEADER = "X-Session-Id";

    private final ChatClient chatClient;

    private final SessionService sessionService;

    // 流式对话；同一 sessionId 的多次请求共享上下文，不传则自动新建会话
    @RequestMapping(value = "/chat", produces = "text/html;charset=utf-8")
    public Flux<String> chat(String prompt,
                             @RequestParam(required = false) String sessionId,
                             HttpServletResponse response) {
        String resolvedSessionId = StringUtils.hasText(sessionId) ? sessionId.trim()
                : UUID.randomUUID().toString();
        response.setHeader(SESSION_ID_HEADER, resolvedSessionId);
        return chatClient.prompt()
                .user(prompt)
                .advisors(SessionAdvisors.session(resolvedSessionId))
                .stream()
                .content();
    }

    // 查看某个会话当前生效的历史消息
    @GetMapping("/sessions/{sessionId}/messages")
    public ResponseEntity<List<SessionMessage>> messages(@PathVariable String sessionId) {
        Session session = sessionService.findById(sessionId);
        if (session == null) {
            return ResponseEntity.notFound().build();
        }
        List<SessionMessage> messages = sessionService.getEvents(sessionId, EventFilter.active())
                .stream()
                .filter(SessionEvent::hasMessage)
                .map(event -> new SessionMessage(event.getMessageType().getValue(),
                        event.getMessage().getText()))
                .toList();
        return ResponseEntity.ok(messages);
    }

    // 清除（删除）某个会话的全部记忆
    @DeleteMapping("/sessions/{sessionId}")
    public ResponseEntity<Void> deleteSession(@PathVariable String sessionId) {
        if (sessionService.findById(sessionId) == null) {
            return ResponseEntity.notFound().build();
        }
        sessionService.delete(sessionId);
        return ResponseEntity.noContent().build();
    }

    public record SessionMessage(String role, String content) {
    }
}
