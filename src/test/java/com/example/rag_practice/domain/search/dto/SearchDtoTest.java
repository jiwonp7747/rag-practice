package com.example.rag_practice.domain.search.dto;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

/**
 * Search DTO 단위 테스트 - TDD RED Phase
 */
class SearchDtoTest {

    @Nested
    @DisplayName("SearchRequest 테스트")
    class SearchRequestTest {

        @Test
        @DisplayName("유효한 쿼리로 SearchRequest 생성 성공")
        void shouldCreateSearchRequestWithValidQuery() {
            // Given & When
            SearchRequest request = new SearchRequest("테스트 질문", 5);

            // Then
            assertThat(request.query()).isEqualTo("테스트 질문");
            assertThat(request.topK()).isEqualTo(5);
        }

        @Test
        @DisplayName("topK가 null이면 기본값 5 적용")
        void shouldUseDefaultTopKWhenNull() {
            // Given & When
            SearchRequest request = new SearchRequest("테스트 질문", null);

            // Then
            assertThat(request.topK()).isEqualTo(5);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", "   "})
        @DisplayName("query가 null/empty/blank이면 validate() 시 예외 발생")
        void shouldThrowExceptionWhenQueryIsInvalid(String invalidQuery) {
            // Given
            SearchRequest request = new SearchRequest(invalidQuery, 5);

            // When & Then
            assertThatThrownBy(request::validate)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("query");
        }

        @ParameterizedTest
        @ValueSource(ints = {0, -1, -100, 21, 50, 100})
        @DisplayName("topK가 1-20 범위 밖이면 validate() 시 예외 발생")
        void shouldThrowExceptionWhenTopKOutOfRange(int invalidTopK) {
            // Given
            SearchRequest request = new SearchRequest("테스트", invalidTopK);

            // When & Then
            assertThatThrownBy(request::validate)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("topK");
        }

        @ParameterizedTest
        @ValueSource(ints = {1, 5, 10, 20})
        @DisplayName("topK가 1-20 범위 내면 validate() 성공")
        void shouldPassValidationWhenTopKInRange(int validTopK) {
            // Given
            SearchRequest request = new SearchRequest("테스트", validTopK);

            // When & Then
            assertThatCode(request::validate).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("SourceReference 테스트")
    class SourceReferenceTest {

        @Test
        @DisplayName("유효한 데이터로 SourceReference 생성 성공")
        void shouldCreateSourceReferenceWithValidData() {
            // Given & When
            SourceReference source = new SourceReference(
                    "document.pdf",
                    "Introduction",
                    0.95,
                    "This is a content snippet..."
            );

            // Then
            assertThat(source.sourceDocument()).isEqualTo("document.pdf");
            assertThat(source.sectionTitle()).isEqualTo("Introduction");
            assertThat(source.similarityScore()).isEqualTo(0.95);
            assertThat(source.contentSnippet()).isEqualTo("This is a content snippet...");
        }

        @ParameterizedTest
        @ValueSource(doubles = {-0.1, -1.0, 1.1, 2.0, 100.0})
        @DisplayName("similarityScore가 0-1 범위 밖이면 예외 발생")
        void shouldThrowExceptionWhenSimilarityScoreOutOfRange(double invalidScore) {
            // When & Then
            assertThatThrownBy(() -> new SourceReference(
                    "doc.pdf", "Title", invalidScore, "content"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("similarity");
        }

        @ParameterizedTest
        @ValueSource(doubles = {0.0, 0.5, 0.99, 1.0})
        @DisplayName("similarityScore가 0-1 범위 내면 생성 성공")
        void shouldCreateWhenSimilarityScoreInRange(double validScore) {
            // When & Then
            assertThatCode(() -> new SourceReference(
                    "doc.pdf", "Title", validScore, "content"))
                    .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("SearchResponse 테스트")
    class SearchResponseTest {

        @Test
        @DisplayName("유효한 데이터로 SearchResponse 생성 성공")
        void shouldCreateSearchResponseWithValidData() {
            // Given
            List<SourceReference> sources = List.of(
                    new SourceReference("doc1.pdf", "Section 1", 0.95, "content 1"),
                    new SourceReference("doc2.pdf", "Section 2", 0.85, "content 2")
            );

            // When
            SearchResponse response = new SearchResponse(
                    "This is the answer based on the context.",
                    sources,
                    "What is the question?"
            );

            // Then
            assertThat(response.answer()).isEqualTo("This is the answer based on the context.");
            assertThat(response.sources()).hasSize(2);
            assertThat(response.query()).isEqualTo("What is the question?");
        }

        @Test
        @DisplayName("빈 sources 리스트로 SearchResponse 생성 가능")
        void shouldCreateSearchResponseWithEmptySources() {
            // When
            SearchResponse response = new SearchResponse(
                    "No relevant documents found.",
                    List.of(),
                    "query"
            );

            // Then
            assertThat(response.sources()).isEmpty();
            assertThat(response.answer()).isNotEmpty();
        }
    }
}
