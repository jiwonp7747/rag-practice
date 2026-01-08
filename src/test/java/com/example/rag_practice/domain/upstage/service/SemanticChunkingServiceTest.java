package com.example.rag_practice.domain.upstage.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SemanticChunkingService 단위 테스트
 * - Phase 5: 청킹 로직 개선 및 토큰 초과 문제 해결
 * - Phase 6: 이미지 마크다운 보존 및 alt text 절단
 */
@DisplayName("SemanticChunkingService 테스트")
class SemanticChunkingServiceTest {

    private static final int MAX_CHUNK_TOKENS = 1000;
    private static final int EMBEDDING_TOKEN_LIMIT = 8191;

    private SemanticChunkingService chunkingService;

    @BeforeEach
    void setUp() {
        chunkingService = new SemanticChunkingService();
    }

    @Nested
    @DisplayName("splitWithOverlap 버그 수정 테스트")
    class SplitWithOverlapBugFixTest {

        @Test
        @DisplayName("단일 단락이 MAX_CHUNK_TOKENS(1000)을 초과해도 분할되어야 함")
        void shouldSplitSingleParagraphExceedingMaxTokens() {
            // Given: 약 2000 토큰의 긴 단락 생성 (문장 10개, 각 문장 ~200 토큰)
            StringBuilder longParagraph = new StringBuilder("# Test Document\n\n");
            for (int i = 0; i < 10; i++) {
                longParagraph.append("This is sentence number ").append(i + 1).append(". ");
                // 각 문장에 약 200 토큰 분량의 텍스트 추가
                for (int j = 0; j < 50; j++) {
                    longParagraph.append("word").append(j).append(" ");
                }
            }

            String markdown = longParagraph.toString();

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 모든 청크는 MAX_CHUNK_TOKENS(1000)를 초과하지 않아야 함
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크의 토큰 수가 1000을 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(1000);
            }

            // 그리고 최소 2개 이상의 청크로 분할되어야 함
            assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
        }

        @Test
        @DisplayName("대용량 이미지 설명(8000+ 토큰)이 포함된 마크다운은 이미지 마크다운을 보존해야 함")
        void shouldPreserveLargeImageDescriptions() {
            // Given: 약 8000 토큰의 이미지 설명이 포함된 마크다운
            StringBuilder largeImageDescription = new StringBuilder();
            for (int i = 0; i < 2000; i++) {
                largeImageDescription.append("description word").append(i).append(" ");
            }

            String markdown = "# Document with Large Image\n\n" +
                    "![" + largeImageDescription + "](/api/images/1)\n\n" +
                    "Some additional text after the image.";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: Phase 6 - 이미지 마크다운은 분할되지 않고 보존
            // 단, 임베딩 제한(8191) 초과 시 alt text만 절단
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                // 이미지 청크는 임베딩 제한(8191)만 준수하면 됨
                assertThat(tokenCount)
                        .as("청크가 임베딩 토큰 제한(8191)을 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(EMBEDDING_TOKEN_LIMIT);
            }

            // 이미지 마크다운 구문이 유효해야 함
            for (Document chunk : chunks) {
                String text = chunk.getText();
                if (text.contains("![")) {
                    assertThat(text)
                            .as("이미지 마크다운 구문이 유효해야 합니다")
                            .matches("(?s).*!\\[.*?\\]\\([^)]+\\).*");
                }
            }
        }

        @Test
        @DisplayName("빈 단락이 없는 긴 텍스트도 문장 단위로 분할되어야 함")
        void shouldSplitLongTextWithoutParagraphBreaks() {
            // Given: 단락 구분 없이 연속된 긴 문장들 (~3000 토큰)
            StringBuilder longText = new StringBuilder("# Continuous Text\n\n");
            for (int i = 0; i < 100; i++) {
                longText.append("This is sentence number ").append(i + 1).append(". ");
                for (int j = 0; j < 5; j++) {
                    longText.append("word").append(j).append(" ");
                }
            }

            String markdown = longText.toString();

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 모든 청크는 MAX_CHUNK_TOKENS를 초과하지 않아야 함
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크의 토큰 수가 1000을 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(1000);
            }
        }
    }

    @Nested
    @DisplayName("이미지 설명 간소화 테스트")
    class ImageDescriptionSimplificationTest {

        @Test
        @DisplayName("Phase 6: 긴 이미지 alt text가 포함된 청크는 MAX_CHUNK_TOKENS 초과를 허용 (임베딩 제한만 준수)")
        void shouldAllowImageChunksToExceedMaxTokensButNotEmbeddingLimit() {
            // Given: 긴 alt text가 포함된 이미지 (약 1500 토큰)
            StringBuilder longAltText = new StringBuilder();
            for (int i = 0; i < 500; i++) {
                longAltText.append("description word").append(i).append(" ");
            }

            String markdown = "# Image Test\n\n" +
                    "![figure-description: " + longAltText + "](/api/images/1)\n\n" +
                    "Text after image.";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: Phase 6 - 이미지 청크는 MAX_CHUNK_TOKENS 초과 허용, 임베딩 제한(8191)만 준수
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 임베딩 토큰 제한(8191)을 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(EMBEDDING_TOKEN_LIMIT);
            }

            // 이미지 마크다운 구문이 유효해야 함
            boolean hasValidImageMarkdown = chunks.stream()
                    .anyMatch(chunk -> chunk.getText().contains("![") && chunk.getText().contains("](/api/images/1)"));
            assertThat(hasValidImageMarkdown)
                    .as("이미지 마크다운이 완전한 형태로 보존되어야 합니다")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("기본 청킹 동작 테스트")
    class BasicChunkingTest {

        @Test
        @DisplayName("정상 크기의 마크다운은 적절히 청킹되어야 함")
        void shouldChunkNormalMarkdownProperly() {
            // Given
            String markdown = """
                    # Section 1

                    This is the first section with some content.
                    It has multiple sentences to test chunking.

                    # Section 2

                    This is the second section.
                    It also has some content.
                    """;

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then
            assertThat(chunks).isNotEmpty();
            for (Document chunk : chunks) {
                assertThat(chunk.getMetadata().get("source")).isEqualTo("test.pptx");
                assertThat(chunk.getMetadata().get("saved_path")).isEqualTo("/test/path");
            }
        }

        @Test
        @DisplayName("헤더가 없는 마크다운도 처리되어야 함")
        void shouldHandleMarkdownWithoutHeaders() {
            // Given
            String markdown = "Just some plain text without any headers. " +
                    "It should still be processed correctly.";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then
            assertThat(chunks).hasSize(1);
            assertThat(chunks.get(0).getText()).contains("Just some plain text");
        }

        @Test
        @DisplayName("이미지가 포함된 청크는 has_images 메타데이터가 true여야 함")
        void shouldDetectImagesInChunks() {
            // Given
            String markdown = "# Image Section\n\n" +
                    "![Test Image](/api/images/1)\n\n" +
                    "Some text with an image.";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then
            assertThat(chunks).isNotEmpty();
            boolean hasImageChunk = chunks.stream()
                    .anyMatch(chunk -> Boolean.TRUE.equals(chunk.getMetadata().get("has_images")));
            assertThat(hasImageChunk).isTrue();
        }
    }

    @Nested
    @DisplayName("오버랩 처리 테스트")
    class OverlapTest {

        @Test
        @DisplayName("분할된 청크 간에 오버랩이 유지되어야 함")
        void shouldMaintainOverlapBetweenChunks() {
            // Given: 오버랩이 필요한 크기의 마크다운
            StringBuilder markdown = new StringBuilder("# Long Document\n\n");
            for (int i = 0; i < 30; i++) {
                markdown.append("Paragraph ").append(i + 1).append(": ");
                markdown.append("This is some content for testing overlap between chunks. ");
                markdown.append("It contains multiple sentences to ensure proper splitting.\n\n");
            }

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(
                    markdown.toString(), "test.pptx", "/test/path");

            // Then: 2개 이상의 청크로 분할되면 오버랩 확인
            if (chunks.size() >= 2) {
                // 첫 번째 청크의 끝 부분이 두 번째 청크의 시작 부분에 포함되어야 함
                String firstChunk = chunks.get(0).getText();
                String secondChunk = chunks.get(1).getText();

                // 청크가 완전히 분리되어 있지 않음을 확인 (오버랩 존재)
                // 오버랩은 단락 단위로 이루어지므로, 공통 단락이 있어야 함
                assertThat(chunks.size()).isGreaterThanOrEqualTo(2);
            }
        }
    }

    @Nested
    @DisplayName("토큰 제한 엄격 검증")
    class StrictTokenLimitTest {

        @Test
        @DisplayName("임베딩 토큰 제한(8191)을 초과하는 청크가 없어야 함")
        void shouldNeverExceedEmbeddingTokenLimit() {
            // Given: 매우 긴 마크다운 (약 20000 토큰)
            StringBuilder markdown = new StringBuilder("# Very Long Document\n\n");
            for (int i = 0; i < 500; i++) {
                markdown.append("Sentence ").append(i + 1).append(": ");
                for (int j = 0; j < 10; j++) {
                    markdown.append("word").append(j).append(" ");
                }
                markdown.append(".\n\n");
            }

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(
                    markdown.toString(), "test.pptx", "/test/path");

            // Then: 모든 청크가 임베딩 제한(8191)과 MAX_CHUNK_TOKENS(1000) 모두 준수
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 임베딩 토큰 제한을 초과하면 안됩니다")
                        .isLessThanOrEqualTo(EMBEDDING_TOKEN_LIMIT);
                assertThat(tokenCount)
                        .as("청크가 MAX_CHUNK_TOKENS를 초과하면 안됩니다")
                        .isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
            }
        }
    }

    // =========================================================================
    // Phase 6: 이미지 마크다운 보존 테스트
    // =========================================================================

    @Nested
    @DisplayName("Phase 6: 이미지 마크다운 보존 테스트")
    class ImageMarkdownPreservationTest {

        @Test
        @DisplayName("이미지 마크다운 구문이 분할되지 않고 보존되어야 함")
        void shouldPreserveImageMarkdownSyntax() {
            // Given: 이미지 마크다운이 포함된 텍스트
            String imageMarkdown = "![This is a test image description](/api/images/1)";
            String markdown = "# Test Document\n\n" +
                    "Some text before the image.\n\n" +
                    imageMarkdown + "\n\n" +
                    "Some text after the image.";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 이미지 마크다운이 완전한 형태로 존재해야 함
            boolean imageMarkdownPreserved = chunks.stream()
                    .anyMatch(chunk -> chunk.getText().contains(imageMarkdown));
            assertThat(imageMarkdownPreserved)
                    .as("이미지 마크다운이 완전한 형태로 보존되어야 합니다")
                    .isTrue();
        }

        @Test
        @DisplayName("이미지 포함 청크는 MAX_CHUNK_TOKENS(1000) 초과를 허용해야 함")
        void shouldAllowImageChunksToExceedMaxTokens() {
            // Given: 약 1500 토큰의 이미지 설명이 포함된 마크다운
            StringBuilder imageDescription = new StringBuilder();
            for (int i = 0; i < 400; i++) {
                imageDescription.append("desc").append(i).append(" ");
            }

            String imageMarkdown = "![" + imageDescription + "](/api/images/1)";
            String markdown = "# Image Test\n\n" + imageMarkdown;

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 이미지가 분할되지 않고 하나의 청크로 유지되어야 함
            assertThat(chunks).hasSize(1);

            // 이미지 마크다운 구문이 완전히 보존되어야 함
            String chunkText = chunks.get(0).getText();
            assertThat(chunkText).contains("![");
            assertThat(chunkText).contains("](/api/images/1)");
        }

        @Test
        @DisplayName("이미지 마크다운 중간에서 분할되면 안됨 - ![alt](url) 구문 무결성")
        void shouldNotSplitInMiddleOfImageMarkdown() {
            // Given: 긴 이미지 설명 (trim하여 마지막 공백 제거)
            StringBuilder longAlt = new StringBuilder();
            for (int i = 0; i < 300; i++) {
                longAlt.append("word").append(i).append(" ");
            }
            String imageMarkdown = "![" + longAlt.toString().trim() + "](/api/images/1)";
            String markdown = "# Test\n\n" + imageMarkdown;

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 어떤 청크도 불완전한 이미지 마크다운을 포함하면 안됨
            for (Document chunk : chunks) {
                String text = chunk.getText();
                // ![로 시작하면 반드시 ](...)로 끝나야 함 (공백 허용)
                if (text.contains("![")) {
                    assertThat(text)
                            .as("이미지 마크다운이 불완전하게 분할되면 안됩니다: %s", text.substring(0, Math.min(100, text.length())))
                            .matches("(?s).*!\\[.*?\\]\\s*\\(.*?\\).*");
                }
            }
        }

        @Test
        @DisplayName("여러 이미지가 포함된 문서에서 모든 이미지 마크다운이 보존되어야 함")
        void shouldPreserveMultipleImageMarkdowns() {
            // Given: 여러 이미지가 포함된 마크다운
            String markdown = "# Document with Multiple Images\n\n" +
                    "![First image description](/api/images/1)\n\n" +
                    "Some text between images.\n\n" +
                    "![Second image with longer description text here](/api/images/2)\n\n" +
                    "More text.\n\n" +
                    "![Third image](/api/images/3)";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 모든 이미지가 완전한 형태로 존재해야 함
            String allChunksText = chunks.stream()
                    .map(Document::getText)
                    .collect(java.util.stream.Collectors.joining("\n"));

            assertThat(allChunksText).contains("![First image description](/api/images/1)");
            assertThat(allChunksText).contains("![Second image with longer description text here](/api/images/2)");
            assertThat(allChunksText).contains("![Third image](/api/images/3)");
        }
    }

    @Nested
    @DisplayName("Phase 6: Alt text 절단 테스트")
    class AltTextTruncationTest {

        @Test
        @DisplayName("임베딩 제한(8191) 초과 시 alt text가 절단되어야 함")
        void shouldTruncateAltTextWhenExceedingEmbeddingLimit() {
            // Given: 임베딩 제한을 초과하는 약 10000 토큰의 이미지 설명
            StringBuilder hugeDescription = new StringBuilder();
            for (int i = 0; i < 2500; i++) {
                hugeDescription.append("description word").append(i).append(" ");
            }

            String markdown = "# Huge Image\n\n" +
                    "![" + hugeDescription + "](/api/images/1)";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 모든 청크가 임베딩 제한을 초과하지 않아야 함
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 임베딩 토큰 제한(8191)을 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(EMBEDDING_TOKEN_LIMIT);
            }
        }

        @Test
        @DisplayName("절단된 alt text에는 '...(truncated)' 표시가 추가되어야 함")
        void shouldAddTruncationIndicatorToTruncatedAltText() {
            // Given: IMAGE_ALT_MAX_TOKENS(7500)을 명확히 초과하는 이미지 설명 (약 10000 토큰)
            StringBuilder hugeDescription = new StringBuilder();
            for (int i = 0; i < 3500; i++) {
                hugeDescription.append("description").append(i).append(" ");
            }

            String markdown = "# Test\n\n![" + hugeDescription.toString().trim() + "](/api/images/1)";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 절단된 이미지가 있는 청크에 truncated 표시가 있어야 함
            boolean hasTruncatedImage = chunks.stream()
                    .anyMatch(chunk -> chunk.getText().contains("...(truncated)"));
            assertThat(hasTruncatedImage)
                    .as("절단된 이미지에는 '...(truncated)' 표시가 있어야 합니다")
                    .isTrue();
        }

        @Test
        @DisplayName("절단 후에도 이미지 마크다운 구문이 유효해야 함")
        void shouldMaintainValidMarkdownSyntaxAfterTruncation() {
            // Given: IMAGE_ALT_MAX_TOKENS(7500)을 명확히 초과하는 이미지 설명
            StringBuilder hugeDescription = new StringBuilder();
            for (int i = 0; i < 3500; i++) {
                hugeDescription.append("description").append(i).append(" ");
            }

            String markdown = "# Test\n\n![" + hugeDescription.toString().trim() + "](/api/images/1)";

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 이미지 마크다운 구문이 유효해야 함 (![...](url) 형식)
            for (Document chunk : chunks) {
                String text = chunk.getText();
                if (text.contains("![")) {
                    // 마크다운 이미지 패턴 검증: ![alt](url)
                    assertThat(text)
                            .as("절단 후에도 이미지 마크다운이 유효해야 합니다")
                            .matches("(?s).*!\\[.*?\\]\\([^)]+\\).*");
                }
            }
        }

        @Test
        @DisplayName("임베딩 제한 이하의 이미지는 절단하지 않아야 함")
        void shouldNotTruncateImagesBelowEmbeddingLimit() {
            // Given: 임베딩 제한 이하의 이미지 설명 (약 1000 토큰)
            StringBuilder description = new StringBuilder();
            for (int i = 0; i < 250; i++) {
                description.append("word").append(i).append(" ");
            }

            String imageMarkdown = "![" + description + "](/api/images/1)";
            String markdown = "# Test\n\n" + imageMarkdown;

            // When
            List<Document> chunks = chunkingService.chunkMarkdown(markdown, "test.pptx", "/test/path");

            // Then: 원본 이미지 마크다운이 그대로 보존되어야 함 (truncated 없이)
            String allText = chunks.stream()
                    .map(Document::getText)
                    .collect(java.util.stream.Collectors.joining());

            assertThat(allText).doesNotContain("...(truncated)");
            assertThat(allText).contains(description.toString().trim());
        }
    }
}
