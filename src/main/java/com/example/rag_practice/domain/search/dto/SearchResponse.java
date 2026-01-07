package com.example.rag_practice.domain.search.dto;

import java.util.List;

/**
 * RAG 검색 응답 DTO
 *
 * @param answer  LLM이 생성한 답변
 * @param sources 검색된 문서 출처 목록
 * @param query   원본 검색 쿼리
 */
public record SearchResponse(
        String answer,
        List<SourceReference> sources,
        String query
) {
    public SearchResponse {
        if (sources == null) {
            sources = List.of();
        }
    }
}
