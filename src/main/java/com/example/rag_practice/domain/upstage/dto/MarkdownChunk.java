package com.example.rag_practice.domain.upstage.dto;

/**
 * 의미 기반으로 분할된 마크다운 청크
 *
 * @param content 청크 텍스트 내용
 * @param metadata 청크 메타데이터 (출처, 섹션 정보 등)
 */
public record MarkdownChunk(
    String content,
    ChunkMetadata metadata
) {}
