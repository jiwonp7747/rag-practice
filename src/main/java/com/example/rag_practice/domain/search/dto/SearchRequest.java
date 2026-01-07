package com.example.rag_practice.domain.search.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/**
 * RAG 검색 요청 DTO
 *
 * @param query 검색 쿼리 (필수)
 * @param topK  검색할 상위 문서 수 (기본값: 5, 범위: 1-20)
 */
public record SearchRequest(
        @NotBlank(message = "query는 필수 입력값입니다.")
        String query,

        @Min(value = 1, message = "topK는 1 이상이어야 합니다.")
        @Max(value = 20, message = "topK는 20 이하여야 합니다.")
        Integer topK
) {
    private static final int DEFAULT_TOP_K = 5;
    private static final int MIN_TOP_K = 1;
    private static final int MAX_TOP_K = 20;

    public SearchRequest {
        if (topK == null) {
            topK = DEFAULT_TOP_K;
        }
    }

    /**
     * 요청 유효성 검증
     *
     * @throws IllegalArgumentException query가 null/empty/blank이거나 topK가 범위 밖인 경우
     */
    public void validate() {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query는 필수 입력값입니다.");
        }
        if (topK < MIN_TOP_K || topK > MAX_TOP_K) {
            throw new IllegalArgumentException(
                    String.format("topK는 %d~%d 범위여야 합니다. (입력값: %d)", MIN_TOP_K, MAX_TOP_K, topK)
            );
        }
    }
}
