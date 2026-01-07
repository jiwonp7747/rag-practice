package com.example.rag_practice.domain.search.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

/**
 * PromptBuilder 단위 테스트 - TDD RED Phase
 */
class PromptBuilderTest {

    private PromptBuilder promptBuilder;

    @BeforeEach
    void setUp() {
        promptBuilder = new PromptBuilder();
    }

    @Nested
    @DisplayName("buildRAGPrompt() 메서드 테스트")
    class BuildRAGPromptTest {

        @Test
        @DisplayName("쿼리와 문서로 RAG 프롬프트 생성")
        void shouldBuildPromptWithQueryAndDocuments() {
            // Given
            String query = "Spring AI란 무엇인가요?";
            List<Document> documents = List.of(
                    createDocument("Spring AI는 AI 애플리케이션 개발 프레임워크입니다.", "doc1.pdf", "개요")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).isNotNull();
            assertThat(prompt).contains(query);
            assertThat(prompt).contains("Spring AI는 AI 애플리케이션");
        }

        @Test
        @DisplayName("프롬프트에 컨텍스트 섹션 포함")
        void shouldIncludeContextSection() {
            // Given
            String query = "테스트 질문";
            List<Document> documents = List.of(
                    createDocument("문서 내용입니다.", "source.pdf", "섹션1")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).containsIgnoringCase("context");
        }

        @Test
        @DisplayName("프롬프트에 출처 정보 포함")
        void shouldIncludeSourceReferences() {
            // Given
            String query = "테스트 질문";
            List<Document> documents = List.of(
                    createDocument("내용1", "doc1.pdf", "섹션A"),
                    createDocument("내용2", "doc2.pdf", "섹션B")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).contains("doc1.pdf");
            assertThat(prompt).contains("doc2.pdf");
        }

        @Test
        @DisplayName("빈 문서 리스트일 때 적절한 프롬프트 생성")
        void shouldHandleEmptyDocuments() {
            // Given
            String query = "테스트 질문";
            List<Document> documents = List.of();

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).isNotNull();
            assertThat(prompt).contains(query);
        }

        @Test
        @DisplayName("null 쿼리 전달 시 예외 발생")
        void shouldThrowExceptionWhenQueryIsNull() {
            // Given
            List<Document> documents = List.of();

            // When & Then
            assertThatThrownBy(() -> promptBuilder.buildRAGPrompt(null, documents))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("null 문서 리스트 전달 시 예외 발생")
        void shouldThrowExceptionWhenDocumentsIsNull() {
            // Given
            String query = "테스트 질문";

            // When & Then
            assertThatThrownBy(() -> promptBuilder.buildRAGPrompt(query, null))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("토큰 제한 테스트")
    class TokenLimitTest {

        @Test
        @DisplayName("컨텍스트가 12000자 이내로 제한됨")
        void shouldLimitContextTo12000Characters() {
            // Given
            String query = "테스트 질문";
            String longContent = "가".repeat(5000); // 각 문서 5000자
            List<Document> documents = List.of(
                    createDocument(longContent, "doc1.pdf", "섹션1"),
                    createDocument(longContent, "doc2.pdf", "섹션2"),
                    createDocument(longContent, "doc3.pdf", "섹션3")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            // 프롬프트 전체가 아닌 컨텍스트 부분만 12000자 제한
            assertThat(prompt.length()).isLessThan(15000); // 컨텍스트 + 시스템 프롬프트 + 쿼리
        }

        @Test
        @DisplayName("긴 컨텍스트는 truncation됨")
        void shouldTruncateLongContext() {
            // Given
            String query = "테스트 질문";
            String veryLongContent = "가".repeat(15000);
            List<Document> documents = List.of(
                    createDocument(veryLongContent, "doc.pdf", "섹션")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).doesNotContain(veryLongContent); // 전체 내용이 포함되지 않음
        }
    }

    @Nested
    @DisplayName("프롬프트 포맷 테스트")
    class PromptFormatTest {

        @Test
        @DisplayName("한국어 응답 지시 포함")
        void shouldIncludeKoreanResponseInstruction() {
            // Given
            String query = "Spring AI 사용법";
            List<Document> documents = List.of(
                    createDocument("내용", "doc.pdf", "섹션")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            assertThat(prompt).containsIgnoringCase("한국어");
        }

        @Test
        @DisplayName("출처 기반 답변 지시 포함")
        void shouldIncludeSourceBasedAnswerInstruction() {
            // Given
            String query = "테스트 질문";
            List<Document> documents = List.of(
                    createDocument("내용", "doc.pdf", "섹션")
            );

            // When
            String prompt = promptBuilder.buildRAGPrompt(query, documents);

            // Then
            // 컨텍스트 기반 답변 지시가 포함되어야 함
            assertThat(prompt).containsAnyOf("컨텍스트", "context", "제공된", "기반");
        }
    }

    // ============================================================
    // Helper Methods
    // ============================================================

    private Document createDocument(String content, String source, String sectionTitle) {
        Map<String, Object> metadata = Map.of(
                "source", source,
                "section_title", sectionTitle
        );
        return new Document(content, metadata);
    }
}
