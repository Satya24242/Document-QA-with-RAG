package com.ragdemo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * Calls a local Ollama server for embeddings (no API key, no cost, runs on your
 * machine). Requires Ollama installed and `ollama pull nomic-embed-text` run once.
 * Swap this out for a hosted provider later without touching any other class -
 * everything downstream just expects a float[] of the configured dimensionality.
 */
@Service
public class EmbeddingService {

    private final WebClient client;
    private final String model;
    private final ObjectMapper mapper = new ObjectMapper();

    public EmbeddingService(WebClient.Builder builder,
                             @Value("${ollama.base-url}") String baseUrl,
                             @Value("${ollama.embedding-model}") String model) {
        this.model = model;
        this.client = builder.baseUrl(baseUrl).build();
    }

    public float[] embed(String text) {
        String body = """
                {"model": "%s", "prompt": %s}
                """.formatted(model, mapper.valueToTree(text).toString());

        String response = client.post()
                .uri("/api/embeddings")
                .header("Content-Type", "application/json")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .block();

        try {
            JsonNode root = mapper.readTree(response);
            JsonNode vectorNode = root.get("embedding");
            if (vectorNode == null) {
                throw new IllegalStateException("No 'embedding' field in Ollama response: " + response);
            }
            float[] values = new float[vectorNode.size()];
            for (int i = 0; i < vectorNode.size(); i++) {
                values[i] = (float) vectorNode.get(i).asDouble();
            }
            return values;
        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to get embedding from Ollama. Is it running (`ollama serve`) with the model pulled "
                            + "(`ollama pull " + model + "`)? Raw response: " + response, e);
        }
    }

    /** Cosine similarity between two equal-length vectors. */
    public static double cosineSimilarity(float[] a, float[] b) {
        double dot = 0, normA = 0, normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) return 0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
