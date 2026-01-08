package com.example.rag_practice.e2e;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.repository.ImageRepository;
import com.example.rag_practice.domain.image.service.ImageService;
import com.example.rag_practice.domain.upstage.business.UpstageExampleBusiness;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.ContentData;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.Element;
import com.example.rag_practice.domain.upstage.service.SemanticChunkingService;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * E2E 테스트: 문서 업로드 → 파싱 → 이미지 저장 → 청킹 → 토큰 검증
 * Phase 5: 토큰 초과 문제 해결 및 전체 흐름 검증
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("E2E: 문서 파싱 및 청킹 전체 흐름 테스트")
class DocumentParsingE2ETest {

    private static final int MAX_CHUNK_TOKENS = 1000;
    private static final int EMBEDDING_TOKEN_LIMIT = 8191;

    @MockBean
    private UpstageDocumentService documentService;

    @Autowired
    private ImageService imageService;

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private SemanticChunkingService chunkingService;

    @TempDir
    Path tempDir;

    private UpstageExampleBusiness business;

    @BeforeEach
    void setUp() throws Exception {
        business = new UpstageExampleBusiness(documentService, imageService, tempDir);
    }

    @Nested
    @DisplayName("토큰 초과 없이 PPTX 파싱 성공 테스트")
    class TokenLimitComplianceTest {

        @Test
        @DisplayName("대용량 이미지 설명이 포함된 PPTX 파싱 시 토큰 초과 없어야 함")
        void shouldParseWithoutTokenOverflow_LargeImageDescription() throws Exception {
            // Given: 대용량 이미지 설명 (약 3000 토큰)
            StringBuilder largeDescription = new StringBuilder();
            for (int i = 0; i < 500; i++) {
                largeDescription.append("이것은 매우 긴 이미지 설명입니다. 설명 번호 ").append(i).append(". ");
            }

            String testBase64 = createTestBase64Image();
            UpstageParseResponse response = createMockResponseWithLargeDescription(
                    testBase64, largeDescription.toString()
            );

            MockMultipartFile file = new MockMultipartFile(
                    "file", "large-description.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

            // Then: 청킹 후 모든 청크가 토큰 제한 내에 있어야 함
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "large-description.pptx",
                    result.filePath()
            );

            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 MAX_CHUNK_TOKENS(%d)를 초과하면 안됩니다. 실제: %d", MAX_CHUNK_TOKENS, tokenCount)
                        .isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
                assertThat(tokenCount)
                        .as("청크가 임베딩 토큰 제한(%d)을 초과하면 안됩니다", EMBEDDING_TOKEN_LIMIT)
                        .isLessThanOrEqualTo(EMBEDDING_TOKEN_LIMIT);
            }
        }

        @Test
        @DisplayName("다수의 이미지가 포함된 PPTX 파싱 시 토큰 초과 없어야 함")
        void shouldParseWithoutTokenOverflow_MultipleImages() throws Exception {
            // Given: 5개의 이미지와 각각 긴 설명
            String testBase64 = createTestBase64Image();
            UpstageParseResponse response = createMockResponseWithMultipleLargeImages(testBase64, 5);

            MockMultipartFile file = new MockMultipartFile(
                    "file", "multiple-images.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

            // Then
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "multiple-images.pptx",
                    result.filePath()
            );

            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 MAX_CHUNK_TOKENS를 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
            }

            // 이미지가 모두 DB에 저장되었는지 확인
            List<ImageEntity> savedImages = imageRepository.findBySourceDocument("multiple-images.pptx");
            assertThat(savedImages).hasSize(5);
        }

        @Test
        @DisplayName("긴 텍스트 섹션과 이미지가 혼합된 문서 처리 시 토큰 초과 없어야 함")
        void shouldParseWithoutTokenOverflow_MixedContent() throws Exception {
            // Given: 긴 텍스트와 이미지가 혼합된 문서
            String testBase64 = createTestBase64Image();
            UpstageParseResponse response = createMockResponseWithMixedContent(testBase64);

            MockMultipartFile file = new MockMultipartFile(
                    "file", "mixed-content.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

            // Then
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "mixed-content.pptx",
                    result.filePath()
            );

            assertThat(chunks).isNotEmpty();

            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount)
                        .as("청크가 MAX_CHUNK_TOKENS를 초과하면 안됩니다. 실제: %d", tokenCount)
                        .isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
            }
        }
    }

    @Nested
    @DisplayName("전체 파이프라인 통합 테스트")
    class FullPipelineIntegrationTest {

        @Test
        @DisplayName("문서 파싱 → 이미지 저장 → 청킹 전체 흐름이 정상 작동해야 함")
        void shouldWorkEntirePipeline() throws Exception {
            // Given
            String testBase64 = createTestBase64Image();
            UpstageParseResponse response = createStandardMockResponse(testBase64);

            MockMultipartFile file = new MockMultipartFile(
                    "file", "pipeline-test.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When: 1단계 - 파싱 및 이미지 저장
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

            // Then: 1단계 검증
            assertThat(result.processedMarkdown()).isNotEmpty();
            assertThat(result.processedMarkdown()).contains("/api/images/");

            // When: 2단계 - 청킹
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "pipeline-test.pptx",
                    result.filePath()
            );

            // Then: 2단계 검증
            assertThat(chunks).isNotEmpty();
            for (Document chunk : chunks) {
                // 메타데이터 검증
                assertThat(chunk.getMetadata().get("source")).isEqualTo("pipeline-test.pptx");
                assertThat(chunk.getMetadata().get("token_count")).isNotNull();

                // 토큰 제한 검증
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount).isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
            }

            // 3단계 검증: 이미지 DB 저장
            List<ImageEntity> savedImages = imageRepository.findBySourceDocument("pipeline-test.pptx");
            assertThat(savedImages).isNotEmpty();
        }

        @Test
        @DisplayName("청크에 이미지 참조가 올바르게 포함되어야 함")
        void shouldContainCorrectImageReferences() throws Exception {
            // Given
            String testBase64 = createTestBase64Image();
            UpstageParseResponse response = createStandardMockResponse(testBase64);

            MockMultipartFile file = new MockMultipartFile(
                    "file", "image-ref-test.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "image-ref-test.pptx",
                    result.filePath()
            );

            // Then: 이미지 참조가 있는 청크 확인
            boolean hasImageChunk = chunks.stream()
                    .anyMatch(chunk -> Boolean.TRUE.equals(chunk.getMetadata().get("has_images")));

            // 이미지가 있으므로 has_images = true인 청크가 있어야 함
            assertThat(hasImageChunk)
                    .as("이미지가 포함된 청크가 있어야 합니다")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("에지 케이스 테스트")
    class EdgeCaseTest {

        @Test
        @DisplayName("최소 내용만 있는 문서도 정상 처리되어야 함")
        void shouldHandleMinimalContent() throws Exception {
            // Given: 최소 내용만 있는 문서 (빈 문서는 Upstage Parser에서 거의 발생하지 않음)
            UpstageParseResponse response = new UpstageParseResponse(
                    "document-digitize",
                    new ContentData(".", null, null),
                    List.of(),
                    "test-model",
                    true,
                    null
            );

            MockMultipartFile file = new MockMultipartFile(
                    "file", "minimal.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

            // Then: 최소 내용 문서도 처리 가능해야 함
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "minimal.pptx",
                    result.filePath()
            );

            // 최소 문서는 1개 청크 생성
            assertThat(result.processedMarkdown()).isNotNull();
            assertThat(chunks).isNotEmpty();
        }

        @Test
        @DisplayName("헤더만 있는 문서도 정상 처리되어야 함")
        void shouldHandleHeaderOnlyDocument() throws Exception {
            // Given
            UpstageParseResponse response = new UpstageParseResponse(
                    "document-digitize",
                    new ContentData("# Header 1\n\n## Header 2\n\n### Header 3", null, null),
                    List.of(),
                    "test-model",
                    true,
                    null
            );

            MockMultipartFile file = new MockMultipartFile(
                    "file", "headers-only.pptx",
                    "application/vnd.ms-powerpoint", "test content".getBytes()
            );

            when(documentService.parseFile(any())).thenReturn(response);

            // When
            UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);
            List<Document> chunks = chunkingService.chunkMarkdown(
                    result.processedMarkdown(),
                    "headers-only.pptx",
                    result.filePath()
            );

            // Then
            assertThat(chunks).isNotEmpty();
            for (Document chunk : chunks) {
                int tokenCount = (int) chunk.getMetadata().get("token_count");
                assertThat(tokenCount).isLessThanOrEqualTo(MAX_CHUNK_TOKENS);
            }
        }
    }

    // === Helper Methods ===

    private String createTestBase64Image() {
        // 1x1 PNG 이미지 (테스트용 최소 크기)
        byte[] pngData = new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 'I', 'H', 'D', 'R',
                0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
                0x08, 0x02, 0x00, 0x00, 0x00, (byte) 0x90, 0x77, 0x53,
                (byte) 0xDE, 0x00, 0x00, 0x00, 0x0C, 'I', 'D', 'A',
                'T', 0x08, (byte) 0xD7, 0x63, (byte) 0xF8, (byte) 0xFF, (byte) 0xFF,
                (byte) 0x3F, 0x00, 0x05, (byte) 0xFE, 0x02, (byte) 0xFE,
                (byte) 0xDC, (byte) 0xCC, 0x59, (byte) 0xE7, 0x00, 0x00,
                0x00, 0x00, 'I', 'E', 'N', 'D', (byte) 0xAE, 0x42,
                0x60, (byte) 0x82
        };
        return Base64.getEncoder().encodeToString(pngData);
    }

    private UpstageParseResponse createMockResponseWithLargeDescription(String base64Image, String description) {
        ContentData elementContent = new ContentData(description, description, description);
        Element imageElement = new Element(
                "figure",
                elementContent,
                List.of(),
                1,
                1,
                base64Image
        );

        // 긴 이미지 설명이 alt text에 포함된 마크다운
        String markdownWithLargeAlt = "# Document with Large Image Description\n\n" +
                "![" + description.substring(0, Math.min(200, description.length())) + "...](/image/placeholder)\n\n" +
                "Some text after the image.";

        ContentData mainContent = new ContentData(markdownWithLargeAlt, null, null);

        return new UpstageParseResponse(
                "document-digitize",
                mainContent,
                List.of(imageElement),
                "test-model",
                true,
                null
        );
    }

    private UpstageParseResponse createMockResponseWithMultipleLargeImages(String base64Image, int count) {
        List<Element> elements = new java.util.ArrayList<>();
        StringBuilder markdown = new StringBuilder("# Multi Image Document\n\n");

        for (int i = 0; i < count; i++) {
            StringBuilder description = new StringBuilder();
            for (int j = 0; j < 100; j++) {
                description.append("이미지 ").append(i + 1).append(" 설명 ").append(j).append(". ");
            }

            elements.add(new Element(
                    "figure",
                    new ContentData(description.toString(), null, null),
                    List.of(),
                    i + 1,
                    1,
                    base64Image
            ));

            markdown.append("## 섹션 ").append(i + 1).append("\n\n");
            markdown.append("![이미지 ").append(i + 1).append("](/image/placeholder)\n\n");
            markdown.append("이미지 ").append(i + 1).append("에 대한 설명입니다.\n\n");
        }

        return new UpstageParseResponse(
                "document-digitize",
                new ContentData(markdown.toString(), null, null),
                elements,
                "test-model",
                true,
                null
        );
    }

    private UpstageParseResponse createMockResponseWithMixedContent(String base64Image) {
        // 긴 텍스트 섹션 생성
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            longText.append("이것은 매우 긴 텍스트 단락입니다. 문장 번호 ").append(i).append(". ");
            longText.append("추가적인 내용이 여기에 포함됩니다. ");
        }

        Element imageElement = new Element(
                "figure",
                new ContentData("이미지 설명", null, null),
                List.of(),
                1,
                1,
                base64Image
        );

        String markdown = "# Mixed Content Document\n\n" +
                "## 첫 번째 섹션\n\n" +
                longText + "\n\n" +
                "## 이미지 섹션\n\n" +
                "![이미지](/image/placeholder)\n\n" +
                "## 두 번째 섹션\n\n" +
                longText + "\n\n" +
                "마지막 문장입니다.";

        return new UpstageParseResponse(
                "document-digitize",
                new ContentData(markdown, null, null),
                List.of(imageElement),
                "test-model",
                true,
                null
        );
    }

    private UpstageParseResponse createStandardMockResponse(String base64Image) {
        Element imageElement = new Element(
                "figure",
                new ContentData("표준 이미지 설명입니다.", null, null),
                List.of(),
                1,
                1,
                base64Image
        );

        String markdown = "# Standard Test Document\n\n" +
                "## Introduction\n\n" +
                "This is a standard test document for E2E testing.\n\n" +
                "## Image Section\n\n" +
                "![Standard Image](/image/placeholder)\n\n" +
                "Text after the image.\n\n" +
                "## Conclusion\n\n" +
                "This is the conclusion of the document.";

        return new UpstageParseResponse(
                "document-digitize",
                new ContentData(markdown, null, null),
                List.of(imageElement),
                "test-model",
                true,
                null
        );
    }
}
