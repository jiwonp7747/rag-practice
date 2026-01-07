package com.example.rag_practice.domain.search.controller;

import com.example.rag_practice.domain.search.dto.SearchRequest;
import com.example.rag_practice.domain.search.dto.SearchResponse;
import com.example.rag_practice.domain.search.service.SearchService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * RAG 검색 REST API 컨트롤러
 */
@RestController
@RequestMapping("/api/search")
@RequiredArgsConstructor
@Slf4j
public class SearchController {

    private final SearchService searchService;

    /**
     * RAG 검색 수행
     *
     * @param request 검색 요청 (query, topK)
     * @return 검색 응답 (answer, sources, query)
     */
    @PostMapping(consumes = org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SearchResponse> search(@Valid @RequestBody SearchRequest request) {
        log.info("검색 요청 수신: query='{}', topK={}", request.query(), request.topK());
        SearchResponse response = searchService.search(request);
        log.info("검색 응답 완료: answer length={}, sources count={}",
                response.answer().length(), response.sources().size());
        return ResponseEntity.ok(response);
    }

    /**
     * 헬스체크 엔드포인트
     *
     * @return 서비스 상태
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }

    /**
     * 유효성 검사 실패 처리
     */
    @ExceptionHandler(org.springframework.web.bind.MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationException(
            org.springframework.web.bind.MethodArgumentNotValidException ex) {
        log.warn("유효성 검사 실패: {}", ex.getMessage());
        return ResponseEntity.badRequest()
                .body(Map.of("error", "Validation failed", "message", ex.getMessage()));
    }

    /**
     * IllegalArgumentException 처리
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgumentException(
            IllegalArgumentException ex) {
        log.warn("잘못된 요청: {}", ex.getMessage());
        return ResponseEntity.badRequest()
                .body(Map.of("error", "Bad request", "message", ex.getMessage()));
    }

    /**
     * 일반 예외 처리
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> handleException(Exception ex) {
        log.error("서비스 오류: {}", ex.getMessage(), ex);
        return ResponseEntity.internalServerError()
                .body(Map.of("error", "Internal server error", "message", ex.getMessage()));
    }
}
