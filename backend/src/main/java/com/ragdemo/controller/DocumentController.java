package com.ragdemo.controller;

import com.ragdemo.dto.UploadResponse;
import com.ragdemo.service.IngestionService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final IngestionService ingestionService;

    public DocumentController(IngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    /** Upload a PDF or text file: it gets chunked, embedded, and stored in pgvector. */
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    public UploadResponse upload(@RequestParam("file") MultipartFile file) throws IOException {
        int chunks = ingestionService.ingest(file);
        return new UploadResponse(file.getOriginalFilename(), chunks);
    }
}
