package com.ragdemo.dto;

public record SourceChunk(
        String documentName,
        Integer pageNumber,
        Integer chunkIndex,
        String content,
        double similarity
) {}
