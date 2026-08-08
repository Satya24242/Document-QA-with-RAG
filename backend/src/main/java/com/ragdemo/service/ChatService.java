package com.ragdemo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ragdemo.dto.SourceChunk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Generation half of RAG: assemble a grounded prompt from retrieved chunks and
 * stream the model's answer back token-by-token (SSE) so the UI can render it
 * as it's produced, like a typical chat product.
 */
@Service
public class ChatService {

    private final RetrievalService retrievalService;
    private final WebClient client;
    private final String model;
    private final ObjectMapper mapper = new ObjectMapper();

    public ChatService(RetrievalService retrievalService,
                        WebClient.Builder builder,
                        @Value("${groq.base-url}") String baseUrl,
                        @Value("${groq.api-key}") String apiKey,
                        @Value("${groq.chat-model}") String model) {
        this.retrievalService = retrievalService;
        this.model = model;
        this.client = builder.baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();
    }

    public record StreamResult(Flux<String> tokens, List<SourceChunk> sources) {}

    public StreamResult answerStreaming(String question) {
        List<SourceChunk> sources = retrievalService.retrieve(question);
        String context = sources.stream()
                .map(s -> "Source [%s, chunk %d]: %s".formatted(s.documentName(), s.chunkIndex(), s.content()))
                .collect(Collectors.joining("\n\n"));

        String systemPrompt = """
                You are a helpful assistant that answers questions using ONLY the provided context.
                If the answer isn't in the context, say you don't have enough information.
                Cite sources inline like [doc_name, chunk N] when you use them.
                """;

        String userPrompt = "Context:\n" + context + "\n\nQuestion: " + question;

        String body = """
                {
                  "model": "%s",
                  "stream": true,
                  "messages": [
                    {"role": "system", "content": %s},
                    {"role": "user", "content": %s}
                  ]
                }
                """.formatted(model,
                mapper.valueToTree(systemPrompt).toString(),
                mapper.valueToTree(userPrompt).toString());

        // Accepting text/event-stream tells WebClient's SSE reader to split the
        // response into individual "data:" payloads for us, one JSON chunk per element.
        // The explicit ParameterizedTypeReference<ServerSentEvent<String>> matters:
        // without it, Spring sees the payload looks like JSON and auto-parses it into
        // a Map instead of leaving it as a raw string for us to parse ourselves.
        Flux<String> tokens = client.post()
                .uri("/chat/completions")
                .accept(org.springframework.http.MediaType.TEXT_EVENT_STREAM)
                .header("Content-Type", "application/json")
                .bodyValue(body)
                .retrieve()
                .bodyToFlux(new org.springframework.core.ParameterizedTypeReference<org.springframework.http.codec.ServerSentEvent<String>>() {})
                .mapNotNull(event -> extractDelta(event.data()));

        return new StreamResult(tokens, sources);
    }

    private String extractDelta(String json) {
        try {
            if (json == null || json.isBlank() || json.equals("[DONE]")) return null;
            JsonNode root = mapper.readTree(json);
            JsonNode content = root.at("/choices/0/delta/content");
            return content.isMissingNode() ? null : content.asText();
        } catch (Exception e) {
            return null;
        }
    }
}
