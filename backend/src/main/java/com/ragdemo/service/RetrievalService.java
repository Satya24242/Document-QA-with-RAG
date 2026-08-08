package com.ragdemo.service;

import com.ragdemo.dto.SourceChunk;
import com.ragdemo.model.DocumentChunk;
import com.ragdemo.repository.DocumentChunkRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class RetrievalService {

    private final EmbeddingService embeddingService;
    private final DocumentChunkRepository repository;
    private final int topK;

    public RetrievalService(EmbeddingService embeddingService,
                             DocumentChunkRepository repository,
                             @Value("${rag.top-k}") int topK) {
        this.embeddingService = embeddingService;
        this.repository = repository;
        this.topK = topK;
    }

    /** Embed the question and pull the top-k most similar chunks from Postgres/pgvector. */
    public List<SourceChunk> retrieve(String question) {
        float[] queryEmbedding = embeddingService.embed(question);
        List<DocumentChunk> nearest = repository.findNearest(queryEmbedding, topK);

        return nearest.stream()
                .map(c -> new SourceChunk(
                        c.getDocumentName(),
                        c.getPageNumber(),
                        c.getChunkIndex(),
                        c.getContent(),
                        EmbeddingService.cosineSimilarity(queryEmbedding, c.getEmbedding())
                ))
                .collect(Collectors.toList());
    }
}
