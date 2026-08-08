package com.ragdemo.dto;

import java.util.List;

public record ChatResponse(String answer, List<SourceChunk> sources) {}
