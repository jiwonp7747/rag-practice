package com.example.rag_practice.integration;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.repository.ImageRepository;
import com.example.rag_practice.domain.image.service.ImageService;
import com.example.rag_practice.domain.upstage.business.UpstageExampleBusiness;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.ContentData;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.Element;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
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
 * 문서 파싱 → 이미지 저장 → DB 연동 통합 테스트
 * Phase 4: 비즈니스 로직 통합 검증
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class DocumentIngestionIntegrationTest {

    @MockBean
    private UpstageDocumentService documentService;

    @Autowired
    private ImageService imageService;

    @Autowired
    private ImageRepository imageRepository;

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("문서 파싱 후 이미지가 DB에 저장되어야 한다")
    void shouldSaveImageToDbAfterParsing() throws Exception {
        // given
        UpstageExampleBusiness business = new UpstageExampleBusiness(
                documentService, imageService, tempDir
        );

        String testBase64 = createTestBase64Image();
        String imageDescription = "통합 테스트 이미지 설명";
        UpstageParseResponse response = createMockResponse(testBase64, imageDescription);

        MockMultipartFile file = new MockMultipartFile(
                "file", "integration-test.pptx",
                "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(any())).thenReturn(response);

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        // 이미지가 DB에 저장되었는지 확인
        List<ImageEntity> savedImages = imageRepository.findBySourceDocument("integration-test.pptx");
        assertThat(savedImages).hasSize(1);

        ImageEntity savedImage = savedImages.get(0);
        assertThat(savedImage.getDescription()).isEqualTo(imageDescription);
        assertThat(savedImage.getSourceDocument()).isEqualTo("integration-test.pptx");
        assertThat(savedImage.getOriginalFileName()).contains("integration-test.pptx");
    }

    @Test
    @DisplayName("마크다운에 이미지 API URL이 포함되어야 한다")
    void shouldContainImageApiUrlInMarkdown() throws Exception {
        // given
        UpstageExampleBusiness business = new UpstageExampleBusiness(
                documentService, imageService, tempDir
        );

        String testBase64 = createTestBase64Image();
        UpstageParseResponse response = createMockResponse(testBase64, "테스트 이미지");

        MockMultipartFile file = new MockMultipartFile(
                "file", "api-url-test.pptx",
                "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(any())).thenReturn(response);

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        assertThat(result.processedMarkdown()).contains("/api/images/");
        assertThat(result.processedMarkdown()).doesNotContain("/image/placeholder");
    }

    @Test
    @DisplayName("여러 이미지가 포함된 문서 처리 시 모든 이미지가 DB에 저장되어야 한다")
    void shouldSaveAllImagesToDb() throws Exception {
        // given
        UpstageExampleBusiness business = new UpstageExampleBusiness(
                documentService, imageService, tempDir
        );

        String testBase64 = createTestBase64Image();
        UpstageParseResponse response = createMockResponseWithMultipleImages(testBase64);

        MockMultipartFile file = new MockMultipartFile(
                "file", "multi-image-test.pptx",
                "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(any())).thenReturn(response);

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        List<ImageEntity> savedImages = imageRepository.findBySourceDocument("multi-image-test.pptx");
        assertThat(savedImages).hasSize(3);

        // 마크다운에 3개의 API URL이 포함되어야 함
        String markdown = result.processedMarkdown();
        long apiUrlCount = markdown.lines()
                .filter(line -> line.contains("/api/images/"))
                .count();
        assertThat(apiUrlCount).isGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("이미지가 없는 문서 처리 시 이미지 DB 레코드가 생성되지 않아야 한다")
    void shouldNotCreateImageRecordsWhenNoImages() throws Exception {
        // given
        UpstageExampleBusiness business = new UpstageExampleBusiness(
                documentService, imageService, tempDir
        );

        UpstageParseResponse response = createMockResponseWithoutImages();

        MockMultipartFile file = new MockMultipartFile(
                "file", "no-image-test.pptx",
                "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(any())).thenReturn(response);

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        List<ImageEntity> savedImages = imageRepository.findBySourceDocument("no-image-test.pptx");
        assertThat(savedImages).isEmpty();
        assertThat(result.processedMarkdown()).doesNotContain("/api/images/");
    }

    @Test
    @DisplayName("이미지 저장 후 ImageService를 통해 조회 가능해야 한다")
    void shouldBeAbleToRetrieveImageViaImageService() throws Exception {
        // given
        UpstageExampleBusiness business = new UpstageExampleBusiness(
                documentService, imageService, tempDir
        );

        String testBase64 = createTestBase64Image();
        UpstageParseResponse response = createMockResponse(testBase64, "조회 테스트 이미지");

        MockMultipartFile file = new MockMultipartFile(
                "file", "retrieve-test.pptx",
                "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(any())).thenReturn(response);

        // when
        business.parseAndSaveWithImages(file);

        // then
        List<ImageEntity> savedImages = imageRepository.findBySourceDocument("retrieve-test.pptx");
        assertThat(savedImages).isNotEmpty();

        Long imageId = savedImages.get(0).getId();
        ImageEntity retrievedImage = imageService.getImage(imageId);
        assertThat(retrievedImage).isNotNull();
        assertThat(retrievedImage.getDescription()).isEqualTo("조회 테스트 이미지");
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

    private UpstageParseResponse createMockResponse(String base64Image, String description) {
        ContentData elementContent = new ContentData(description, description, description);
        Element imageElement = new Element(
                "figure",
                elementContent,
                List.of(),
                1,
                1,
                base64Image
        );

        ContentData mainContent = new ContentData(
                "# Test Document\n\n![image](/image/placeholder)\n\n일반 텍스트 내용입니다.",
                null,
                null
        );

        return new UpstageParseResponse(
                "document-digitize",
                mainContent,
                List.of(imageElement),
                "test-model",
                true,
                null
        );
    }

    private UpstageParseResponse createMockResponseWithMultipleImages(String base64Image) {
        Element image1 = new Element("figure", new ContentData("설명1", null, null), List.of(), 1, 1, base64Image);
        Element image2 = new Element("figure", new ContentData("설명2", null, null), List.of(), 2, 1, base64Image);
        Element image3 = new Element("figure", new ContentData("설명3", null, null), List.of(), 3, 2, base64Image);

        ContentData mainContent = new ContentData(
                "# Multi Image Doc\n\n![img1](/image/placeholder)\n\n![img2](/image/placeholder)\n\n![img3](/image/placeholder)",
                null,
                null
        );

        return new UpstageParseResponse(
                "document-digitize",
                mainContent,
                List.of(image1, image2, image3),
                "test-model",
                true,
                null
        );
    }

    private UpstageParseResponse createMockResponseWithoutImages() {
        Element textElement = new Element(
                "paragraph",
                new ContentData("일반 텍스트", null, null),
                List.of(),
                1,
                1,
                null
        );

        ContentData mainContent = new ContentData(
                "# No Image Doc\n\n일반 텍스트만 있는 문서입니다.",
                null,
                null
        );

        return new UpstageParseResponse(
                "document-digitize",
                mainContent,
                List.of(textElement),
                "test-model",
                true,
                null
        );
    }
}
