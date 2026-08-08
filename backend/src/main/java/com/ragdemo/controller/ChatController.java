package com.ragdemo.controller;

import com.ragdemo.dto.ChatRequest;
import com.ragdemo.service.ChatService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    /**
     * Streams the answer as Server-Sent Events so the Angular UI can render tokens
     * as they arrive. Sources are sent first as a single JSON-ish event, then the
     * answer text streams token-by-token, ending with [DONE].
     */
    @PostMapping(value = "/ask", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> ask(@RequestBody ChatRequest request) {
        var result = chatService.answerStreaming(request.question());
        String sourcesJson = toJson(result.sources());

        return Flux.concat(
                Flux.just("__SOURCES__" + sourcesJson),
                result.tokens(),
                Flux.just("[DONE]")
        );
    }

    private String toJson(List<?> sources) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(sources);
        } catch (Exception e) {
            return "[]";
        }
    }
}
