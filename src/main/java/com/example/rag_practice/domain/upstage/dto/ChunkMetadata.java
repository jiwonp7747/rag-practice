package com.example.rag_practice.domain.upstage.dto;

import java.util.HashMap;
import java.util.Map;

/**
 * 청크 메타데이터 - 청크 출처 추적을 위한 상세 정보
 *
 * @param sourceDocument 원본 PDF 파일명 (예: "split_2.pdf")
 * @param savedPath 저장된 마크다운 파일 경로
 * @param chunkIndex 청크 순서 번호 (0부터 시작)
 * @param totalChunks 해당 문서의 총 청크 수
 * @param sectionTitle 섹션 헤더 텍스트 (예: "인터페이스 데이터 표준")
 * @param sectionLevel 헤더 레벨 (1-6, 헤더 없으면 0)
 * @param hasImages 이미지 참조 포함 여부
 * @param tokenCount 청크의 토큰 수 (정확한 계산)
 * @param language 언어 감지 ("ko" 또는 "en")
 */
public record ChunkMetadata(
    String sourceDocument,
    String savedPath,
    int chunkIndex,
    int totalChunks,
    String sectionTitle,
    int sectionLevel,
    boolean hasImages,
    int tokenCount,
    String language
) {
    /**
     * Spring AI Document metadata Map으로 변환
     */
    public Map<String, Object> toMetadataMap() {
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("source", sourceDocument);
        metadata.put("saved_path", savedPath);
        metadata.put("chunk_index", chunkIndex);
        metadata.put("total_chunks", totalChunks);
        metadata.put("section_title", sectionTitle);
        metadata.put("section_level", sectionLevel);
        metadata.put("has_images", hasImages);
        metadata.put("token_count", tokenCount);
        metadata.put("language", language);
        metadata.put("type", "chunked_markdown");
        return metadata;
    }
}
