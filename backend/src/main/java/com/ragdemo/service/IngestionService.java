package com.ragdemo.service;

import com.ragdemo.repository.DocumentChunkRepository;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Handles the "ingestion" half of RAG: extract text -> chunk it -> embed each
 * chunk -> persist to the vector store.
 */
@Service
public class IngestionService {

    private final EmbeddingService embeddingService;
    private final DocumentChunkRepository repository;
    private final int chunkSize;
    private final int chunkOverlap;

    public IngestionService(EmbeddingService embeddingService,
                             DocumentChunkRepository repository,
                             @Value("${rag.chunk-size}") int chunkSize,
                             @Value("${rag.chunk-overlap}") int chunkOverlap) {
        this.embeddingService = embeddingService;
        this.repository = repository;
        this.chunkSize = chunkSize;
        this.chunkOverlap = chunkOverlap;
    }

    public int ingest(MultipartFile file) throws IOException {
        String text = extractText(file);
        List<String> chunks = splitIntoChunks(text, chunkSize, chunkOverlap);

        int index = 0;
        for (String chunk : chunks) {
            if (chunk.isBlank()) continue;
            float[] embedding = embeddingService.embed(chunk);
            repository.save(file.getOriginalFilename(), null, index++, chunk, embedding);
        }
        return index;
    }

    private String extractText(MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        String raw;
        if (filename.endsWith(".pdf")) {
            try (PDDocument document = Loader.loadPDF(file.getBytes())) {
                raw = new PDFTextStripper().getText(document);
            }
        } else {
            // Fall back to treating it as plain text (.txt, .md, etc.)
            raw = new String(file.getBytes());
        }
        return sanitize(raw);
    }

    /**
     * PDF extraction (and some odd text files) can emit null bytes / other control
     * characters that Postgres's UTF8 text columns reject outright. Strip them so
     * the insert doesn't blow up with "invalid byte sequence for encoding UTF8".
     */
    private String sanitize(String text) {
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            boolean isControlButNotWhitespace = c < 0x20 && c != '\t' && c != '\n' && c != '\r';
            if (!isControlButNotWhitespace) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * Simple fixed-size character chunking with overlap. Good enough for a demo;
     * a production system would chunk on sentence/paragraph boundaries and use
     * a tokenizer instead of raw character counts.
     */
    private List<String> splitIntoChunks(String text, int size, int overlap) {
        List<String> chunks = new ArrayList<>();
        String normalized = text.replaceAll("\\s+", " ").trim();
        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(start + size, normalized.length());
            chunks.add(normalized.substring(start, end));
            if (end == normalized.length()) break;
            start = end - overlap;
        }
        return chunks;
    }
}
