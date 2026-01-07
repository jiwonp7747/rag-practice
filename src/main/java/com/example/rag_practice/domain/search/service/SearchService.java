package com.example.rag_practice.domain.search.service;

import com.example.rag_practice.domain.search.dto.SearchRequest;
import com.example.rag_practice.domain.search.dto.SearchResponse;
import com.example.rag_practice.domain.search.dto.SourceReference;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * RAG 검색 서비스
 * <p>
 * 벡터 유사도 검색과 LLM 답변 생성을 수행합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SearchService {

    private static final int MAX_SNIPPET_LENGTH = 200;
    private static final String DEFAULT_SOURCE = "알 수 없음";
    private static final String DEFAULT_SECTION_TITLE = "제목 없음";
    private static final String NO_RESULTS_MESSAGE = "검색 결과가 없습니다.";
    private static final String LLM_ERROR_MESSAGE = "답변을 생성할 수 없습니다. 검색된 출처를 참고해 주세요.";

    private final VectorStore vectorStore;
    private final ChatModel chatModel;
    private final PromptBuilder promptBuilder;

    /**
     * RAG 검색 수행
     * <p>
     * 1. 요청 검증
     * 2. 벡터 유사도 검색
     * 3. 결과 변환 (Document → SourceReference)
     * 4. LLM 답변 생성 (Phase 3에서 구현 예정)
     *
     * @param request 검색 요청 (query, topK 포함)
     * @return 검색 응답 (답변 + 출처 목록)
     * @throws IllegalArgumentException request가 null이거나 유효하지 않은 경우
     */
    public SearchResponse search(SearchRequest request) {
        long startTime = System.currentTimeMillis();

        // 1. 요청 검증
        if (request == null) {
            throw new IllegalArgumentException("request는 null일 수 없습니다.");
        }
        request.validate();

        log.info("RAG 검색 시작: query='{}', topK={}", request.query(), request.topK());

        // 2. 벡터 검색 수행
        List<Document> documents = performVectorSearch(request);
        long searchTime = System.currentTimeMillis() - startTime;
        log.info("벡터 검색 완료: {}개 문서 검색됨, 소요시간={}ms", documents.size(), searchTime);

        // 3. Document → SourceReference 변환
        List<SourceReference> sources = documents.stream()
                .map(this::convertToSourceReference)
                .toList();

        if (log.isDebugEnabled() && !sources.isEmpty()) {
            log.debug("상위 검색 결과: source='{}', section='{}', score={}",
                    sources.get(0).sourceDocument(),
                    sources.get(0).sectionTitle(),
                    sources.get(0).similarityScore());
        }

        // 4. LLM 답변 생성
        String answer = generateAnswer(request.query(), documents);

        long totalTime = System.currentTimeMillis() - startTime;
        log.info("RAG 검색 완료: 총 소요시간={}ms", totalTime);

        return new SearchResponse(answer, sources, request.query());
    }

    /**
     * LLM을 사용하여 답변 생성
     *
     * @param query     사용자 질문
     * @param documents 검색된 문서 목록
     * @return 생성된 답변
     */
    private String generateAnswer(String query, List<Document> documents) {
        if (documents.isEmpty()) {
            log.info("검색 결과 없음, LLM 호출 스킵");
            return NO_RESULTS_MESSAGE;
        }

        try {
            long llmStartTime = System.currentTimeMillis();
            String prompt = promptBuilder.buildRAGPrompt(query, documents);
            log.debug("프롬프트 생성 완료: {}자", prompt.length());

            String answer = chatModel.call(prompt);
            long llmTime = System.currentTimeMillis() - llmStartTime;
            log.info("LLM 답변 생성 완료: 소요시간={}ms, 답변길이={}자", llmTime, answer.length());

            return answer;
        } catch (Exception e) {
            log.error("LLM 답변 생성 실패: {}", e.getMessage(), e);
            return LLM_ERROR_MESSAGE;
        }
    }

    /**
     * 벡터 유사도 검색 수행
     *
     * @param request 검색 요청
     * @return 검색된 Document 목록
     */
    private List<Document> performVectorSearch(SearchRequest request) {
        org.springframework.ai.vectorstore.SearchRequest vectorSearchRequest =
                org.springframework.ai.vectorstore.SearchRequest.builder()
                        .query(request.query())
                        .topK(request.topK())
                        .build();

        return vectorStore.similaritySearch(vectorSearchRequest);
    }

    /**
     * Document를 SourceReference로 변환
     *
     * @param document Spring AI Document
     * @return 변환된 SourceReference
     */
    private SourceReference convertToSourceReference(Document document) {
        Map<String, Object> metadata = document.getMetadata();

        String sourceDocument = getMetadataString(metadata, "source", DEFAULT_SOURCE);
        String sectionTitle = getMetadataString(metadata, "section_title", DEFAULT_SECTION_TITLE);
        Double similarityScore = document.getScore();
        String contentSnippet = truncateContent(document.getText());

        return new SourceReference(sourceDocument, sectionTitle, similarityScore, contentSnippet);
    }

    /**
     * 메타데이터에서 문자열 값 추출
     *
     * @param metadata     메타데이터 맵
     * @param key          키
     * @param defaultValue 기본값
     * @return 추출된 문자열 또는 기본값
     */
    private String getMetadataString(Map<String, Object> metadata, String key, String defaultValue) {
        if (metadata == null || !metadata.containsKey(key)) {
            return defaultValue;
        }
        Object value = metadata.get(key);
        return value != null ? value.toString() : defaultValue;
    }

    /**
     * 메타데이터에서 Double 값 추출
     *
     * @param metadata 메타데이터 맵
     * @param key      키
     * @return 추출된 Double 또는 null
     */
    private Double getMetadataDouble(Map<String, Object> metadata, String key) {
        if (metadata == null || !metadata.containsKey(key)) {
            return null;
        }
        Object value = metadata.get(key);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return null;
    }

    /**
     * 컨텐츠를 지정된 길이로 truncate
     *
     * @param content 원본 컨텐츠
     * @return truncate된 컨텐츠 (200자 초과 시 말줄임)
     */
    private String truncateContent(String content) {
        if (content == null) {
            return "";
        }
        if (content.length() <= MAX_SNIPPET_LENGTH) {
            return content;
        }
        return content.substring(0, MAX_SNIPPET_LENGTH) + "...";
    }
}
