package com.example.rag_practice.domain.search.service;

import com.example.rag_practice.domain.search.dto.SearchRequest;
import com.example.rag_practice.domain.search.dto.SearchResponse;
import com.example.rag_practice.domain.search.dto.SourceReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * SearchService 단위 테스트 - TDD RED Phase
 */
@ExtendWith(MockitoExtension.class)
class SearchServiceTest {

    @Mock
    private VectorStore vectorStore;

    @Mock
    private ChatModel chatModel;

    @Mock
    private PromptBuilder promptBuilder;

    private SearchService searchService;

    @BeforeEach
    void setUp() {
        searchService = new SearchService(vectorStore, chatModel, promptBuilder);
    }

    @Nested
    @DisplayName("search() 메서드 테스트")
    class SearchMethodTest {

        @Test
        @DisplayName("null request 전달 시 예외 발생")
        void shouldThrowExceptionWhenRequestIsNull() {
            // When & Then
            assertThatThrownBy(() -> searchService.search(null))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("request");
        }

        @Test
        @DisplayName("유효하지 않은 request 전달 시 예외 발생")
        void shouldThrowExceptionWhenRequestIsInvalid() {
            // Given
            SearchRequest invalidRequest = new SearchRequest("", 5);

            // When & Then
            assertThatThrownBy(() -> searchService.search(invalidRequest))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("유효한 request로 검색 시 SearchResponse 반환")
        void shouldReturnSearchResponseWithValidRequest() {
            // Given
            SearchRequest request = new SearchRequest("테스트 질문", 5);

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response).isNotNull();
            assertThat(response.query()).isEqualTo("테스트 질문");
            assertThat(response.sources()).isNotNull();
        }
    }

    // ============================================================
    // Phase 2: Vector Retrieval Logic Tests
    // ============================================================

    @Nested
    @DisplayName("Phase 2 - VectorStore 검색 테스트")
    class VectorStoreSearchTest {

        @Test
        @DisplayName("search() 호출 시 VectorStore.similaritySearch()가 호출되어야 함")
        void shouldCallVectorStoreSimilaritySearch() {
            // Given
            SearchRequest request = new SearchRequest("Spring AI 사용법", 5);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc1", "Spring AI 문서", "Spring AI는...", 0.95)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);

            // When
            searchService.search(request);

            // Then
            verify(vectorStore).similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class));
        }

        @Test
        @DisplayName("topK 값이 VectorStore 검색에 전달되어야 함")
        void shouldPassTopKToVectorStore() {
            // Given
            SearchRequest request = new SearchRequest("테스트 쿼리", 10);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of());

            // When
            searchService.search(request);

            // Then
            ArgumentCaptor<org.springframework.ai.vectorstore.SearchRequest> captor =
                    ArgumentCaptor.forClass(org.springframework.ai.vectorstore.SearchRequest.class);
            verify(vectorStore).similaritySearch(captor.capture());
            assertThat(captor.getValue().getTopK()).isEqualTo(10);
        }

        @Test
        @DisplayName("검색된 문서가 SourceReference로 변환되어야 함")
        void shouldConvertDocumentsToSourceReferences() {
            // Given
            SearchRequest request = new SearchRequest("테스트 쿼리", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc1.pdf", "섹션1", "내용1", 0.9),
                    createMockDocument("doc2.pdf", "섹션2", "내용2", 0.8)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources()).hasSize(2);
            assertThat(response.sources().get(0).sourceDocument()).isEqualTo("doc1.pdf");
            assertThat(response.sources().get(1).sourceDocument()).isEqualTo("doc2.pdf");
        }

        @Test
        @DisplayName("검색 결과가 없으면 빈 sources 리스트 반환")
        void shouldReturnEmptySourcesWhenNoResults() {
            // Given
            SearchRequest request = new SearchRequest("존재하지 않는 쿼리", 5);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of());

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Phase 2 - 메타데이터 추출 테스트")
    class MetadataExtractionTest {

        @Test
        @DisplayName("source 메타데이터가 sourceDocument로 추출되어야 함")
        void shouldExtractSourceAsSourceDocument() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("split_2.pdf", "인터페이스 표준", "내용", 0.9);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).sourceDocument()).isEqualTo("split_2.pdf");
        }

        @Test
        @DisplayName("section_title 메타데이터가 sectionTitle로 추출되어야 함")
        void shouldExtractSectionTitleFromMetadata() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("doc.pdf", "인터페이스 데이터 표준", "내용", 0.9);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).sectionTitle()).isEqualTo("인터페이스 데이터 표준");
        }

        @Test
        @DisplayName("메타데이터가 없으면 기본값 사용")
        void shouldUseDefaultValuesWhenMetadataIsMissing() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);
            Document docWithoutMetadata = new Document("문서 내용");
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(docWithoutMetadata));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            SourceReference source = response.sources().get(0);
            assertThat(source.sourceDocument()).isEqualTo("알 수 없음");
            assertThat(source.sectionTitle()).isEqualTo("제목 없음");
        }
    }

    @Nested
    @DisplayName("Phase 2 - 컨텐츠 스니펫 처리 테스트")
    class ContentSnippetTest {

        @Test
        @DisplayName("200자 이하 내용은 그대로 유지")
        void shouldKeepContentUnder200Characters() {
            // Given
            String shortContent = "짧은 내용입니다.";
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("doc.pdf", "섹션", shortContent, 0.9);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).contentSnippet()).isEqualTo(shortContent);
        }

        @Test
        @DisplayName("200자 초과 내용은 말줄임 처리")
        void shouldTruncateContentOver200Characters() {
            // Given
            String longContent = "가".repeat(250); // 250자
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("doc.pdf", "섹션", longContent, 0.9);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            String snippet = response.sources().get(0).contentSnippet();
            assertThat(snippet).hasSize(203); // 200 + "..."
            assertThat(snippet).endsWith("...");
        }

        @Test
        @DisplayName("정확히 200자 내용은 그대로 유지")
        void shouldKeepContentExactly200Characters() {
            // Given
            String exactContent = "가".repeat(200);
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("doc.pdf", "섹션", exactContent, 0.9);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).contentSnippet()).hasSize(200);
            assertThat(response.sources().get(0).contentSnippet()).doesNotEndWith("...");
        }
    }

    @Nested
    @DisplayName("Phase 2 - 유사도 점수 테스트")
    class SimilarityScoreTest {

        @Test
        @DisplayName("Document score가 SourceReference similarityScore로 변환")
        void shouldConvertDocumentScoreToSimilarityScore() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);
            Document doc = createMockDocument("doc.pdf", "섹션", "내용", 0.85);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(doc));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).similarityScore()).isEqualTo(0.85);
        }

        @Test
        @DisplayName("score가 없는 Document는 null similarity 반환")
        void shouldReturnNullSimilarityWhenNoScore() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);
            Document docWithoutScore = new Document("내용만 있는 문서");
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of(docWithoutScore));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources().get(0).similarityScore()).isNull();
        }

        @Test
        @DisplayName("검색 결과가 유사도 순으로 정렬되어 있어야 함")
        void shouldMaintainSimilarityOrder() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 3);
            List<Document> sortedDocs = List.of(
                    createMockDocument("doc1.pdf", "섹션1", "내용1", 0.95),
                    createMockDocument("doc2.pdf", "섹션2", "내용2", 0.85),
                    createMockDocument("doc3.pdf", "섹션3", "내용3", 0.75)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(sortedDocs);

            // When
            SearchResponse response = searchService.search(request);

            // Then
            List<SourceReference> sources = response.sources();
            assertThat(sources.get(0).similarityScore()).isGreaterThan(sources.get(1).similarityScore());
            assertThat(sources.get(1).similarityScore()).isGreaterThan(sources.get(2).similarityScore());
        }
    }

    // ============================================================
    // Phase 3: LLM Answer Generation Tests
    // ============================================================

    @Nested
    @DisplayName("Phase 3 - LLM 답변 생성 테스트")
    class LLMAnswerGenerationTest {

        @Test
        @DisplayName("검색된 문서가 있을 때 ChatModel.call()이 호출되어야 함")
        void shouldCallChatModelWhenDocumentsExist() {
            // Given
            SearchRequest request = new SearchRequest("Spring AI 사용법", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc.pdf", "섹션", "Spring AI 내용", 0.9)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(anyString(), anyList())).thenReturn("테스트 프롬프트");
            when(chatModel.call(anyString())).thenReturn("LLM 생성 답변입니다.");

            // When
            searchService.search(request);

            // Then
            verify(chatModel).call(anyString());
        }

        @Test
        @DisplayName("검색 결과가 없으면 ChatModel.call()이 호출되지 않아야 함")
        void shouldNotCallChatModelWhenNoDocuments() {
            // Given
            SearchRequest request = new SearchRequest("없는 내용", 3);
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(List.of());

            // When
            SearchResponse response = searchService.search(request);

            // Then
            verify(chatModel, never()).call(anyString());
            assertThat(response.answer()).contains("검색 결과가 없습니다");
        }

        @Test
        @DisplayName("LLM 응답이 SearchResponse.answer에 포함되어야 함")
        void shouldIncludeLLMResponseInAnswer() {
            // Given
            SearchRequest request = new SearchRequest("테스트 질문", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc.pdf", "섹션", "문서 내용", 0.9)
            );
            String expectedAnswer = "이것은 LLM이 생성한 답변입니다.";
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(anyString(), anyList())).thenReturn("테스트 프롬프트");
            when(chatModel.call(anyString())).thenReturn(expectedAnswer);

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.answer()).isEqualTo(expectedAnswer);
        }

        @Test
        @DisplayName("프롬프트에 검색 쿼리가 포함되어야 함")
        void shouldIncludeQueryInPrompt() {
            // Given
            String query = "Spring AI 벡터 검색 방법";
            SearchRequest request = new SearchRequest(query, 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc.pdf", "섹션", "내용", 0.9)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(eq(query), anyList())).thenReturn("프롬프트에 " + query + " 포함");
            when(chatModel.call(anyString())).thenReturn("답변");

            // When
            searchService.search(request);

            // Then
            // PromptBuilder에 쿼리가 전달되었는지 확인
            verify(promptBuilder).buildRAGPrompt(eq(query), anyList());
        }

        @Test
        @DisplayName("프롬프트에 검색된 문서 내용이 포함되어야 함")
        void shouldIncludeDocumentContentInPrompt() {
            // Given
            String documentContent = "Spring AI는 AI 애플리케이션 프레임워크입니다.";
            SearchRequest request = new SearchRequest("테스트", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc.pdf", "섹션", documentContent, 0.9)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(anyString(), anyList())).thenReturn("프롬프트: " + documentContent);
            when(chatModel.call(anyString())).thenReturn("답변");

            // When
            searchService.search(request);

            // Then
            // PromptBuilder에 문서 목록이 전달되었는지 확인
            ArgumentCaptor<List<Document>> docsCaptor = ArgumentCaptor.forClass(List.class);
            verify(promptBuilder).buildRAGPrompt(anyString(), docsCaptor.capture());
            assertThat(docsCaptor.getValue()).hasSize(1);
            assertThat(docsCaptor.getValue().get(0).getText()).isEqualTo(documentContent);
        }
    }

    @Nested
    @DisplayName("Phase 3 - LLM 에러 처리 테스트")
    class LLMErrorHandlingTest {

        @Test
        @DisplayName("ChatModel 예외 발생 시 graceful 에러 메시지 반환")
        void shouldReturnGracefulErrorWhenChatModelFails() {
            // Given
            SearchRequest request = new SearchRequest("테스트 질문", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc.pdf", "섹션", "내용", 0.9)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(anyString(), anyList())).thenReturn("테스트 프롬프트");
            when(chatModel.call(anyString())).thenThrow(new RuntimeException("LLM API 오류"));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.answer()).contains("답변을 생성할 수 없습니다");
            assertThat(response.sources()).isNotEmpty(); // 출처는 여전히 반환
        }

        @Test
        @DisplayName("ChatModel 타임아웃 시에도 sources는 반환")
        void shouldReturnSourcesEvenWhenChatModelTimesOut() {
            // Given
            SearchRequest request = new SearchRequest("테스트", 3);
            List<Document> mockDocuments = List.of(
                    createMockDocument("doc1.pdf", "섹션1", "내용1", 0.9),
                    createMockDocument("doc2.pdf", "섹션2", "내용2", 0.8)
            );
            when(vectorStore.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                    .thenReturn(mockDocuments);
            when(promptBuilder.buildRAGPrompt(anyString(), anyList())).thenReturn("테스트 프롬프트");
            when(chatModel.call(anyString())).thenThrow(new RuntimeException("Timeout"));

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response.sources()).hasSize(2);
            assertThat(response.query()).isEqualTo("테스트");
        }
    }

    // ============================================================
    // Helper Methods
    // ============================================================

    /**
     * 테스트용 Mock Document 생성
     */
    private Document createMockDocument(String source, String sectionTitle, String content, Double score) {
        Map<String, Object> metadata = Map.of(
                "source", source,
                "section_title", sectionTitle,
                "chunk_index", 0,
                "total_chunks", 1
        );

        // Document.Builder를 사용하여 score 설정
        return Document.builder()
                .text(content)
                .metadata(metadata)
                .score(score)
                .build();
    }
}
