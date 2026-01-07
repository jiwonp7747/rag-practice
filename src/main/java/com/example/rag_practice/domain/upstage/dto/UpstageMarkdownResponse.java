package com.example.rag_practice.domain.upstage.dto;

public record UpstageMarkdownResponse(Content content) {
    public record Content(String markdown) {}
}
