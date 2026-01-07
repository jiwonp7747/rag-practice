package com.example.rag_practice.domain.search.dto;

/**
 * 검색 결과 출처 정보 DTO
 *
 * @param sourceDocument  원본 문서 파일명
 * @param sectionTitle    섹션 제목
 * @param similarityScore 유사도 점수 (0.0 ~ 1.0)
 * @param contentSnippet  내용 스니펫
 */
public record SourceReference(
        String sourceDocument,
        String sectionTitle,
        Double similarityScore,
        String contentSnippet
) {
    private static final double MIN_SIMILARITY = 0.0;
    private static final double MAX_SIMILARITY = 1.0;

    public SourceReference {
        if (similarityScore != null && (similarityScore < MIN_SIMILARITY || similarityScore > MAX_SIMILARITY)) {
            throw new IllegalArgumentException(
                    String.format("similarity score는 %.1f~%.1f 범위여야 합니다. (입력값: %.2f)",
                            MIN_SIMILARITY, MAX_SIMILARITY, similarityScore)
            );
        }
    }
}
