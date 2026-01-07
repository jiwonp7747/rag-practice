package com.example.rag_practice.domain.upstage.business;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import com.example.rag_practice.domain.image.service.ImageService;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.ContentData;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse.Element;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * UpstageExampleBusiness의 이미지 저장 기능 테스트
 * Phase 4: 비즈니스 로직 통합
 */
@ExtendWith(MockitoExtension.class)
class UpstageExampleBusinessImageTest {

    @Mock
    private UpstageDocumentService documentService;

    @Mock
    private ImageService imageService;

    @TempDir
    Path tempDir;

    private UpstageExampleBusiness business;

    @BeforeEach
    void setUp() throws IOException {
        // TempDir을 사용하여 테스트용 business 생성
        business = new UpstageExampleBusiness(documentService, imageService, tempDir);
    }

    @Test
    @DisplayName("이미지가 포함된 문서 파싱 시 ImageService.saveImage()가 호출되어야 한다")
    void shouldCallImageServiceWhenParsingDocumentWithImages() throws IOException {
        // given
        String testBase64 = createTestBase64Image();
        String imageDescription = "테스트 이미지 설명입니다.";

        UpstageParseResponse response = createMockResponseWithImage(testBase64, imageDescription);
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        // 이미지 저장 후 반환될 엔티티 설정
        ImageEntity savedImage = ImageEntity.builder()
                .id(1L)
                .imagePath("test-path.png")
                .description(imageDescription)
                .storageType(StorageType.LOCAL)
                .sourceDocument("test.pptx")
                .originalFileName("test_1_figure.png")
                .build();
        when(imageService.saveImage(any(InputStream.class), anyString(), anyString(), anyString()))
                .thenReturn(savedImage);
        when(imageService.generateApiUrl(1L)).thenReturn("/api/images/1");

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        verify(imageService, times(1)).saveImage(
                any(InputStream.class),
                anyString(),
                eq(imageDescription),
                eq("test.pptx")
        );
    }

    @Test
    @DisplayName("마크다운의 이미지 경로가 API URL로 교체되어야 한다")
    void shouldReplaceImagePathWithApiUrl() throws IOException {
        // given
        String testBase64 = createTestBase64Image();
        String imageDescription = "이미지 설명";

        UpstageParseResponse response = createMockResponseWithImage(testBase64, imageDescription);
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        ImageEntity savedImage = createSavedImageEntity(1L);
        when(imageService.saveImage(any(InputStream.class), anyString(), anyString(), anyString()))
                .thenReturn(savedImage);
        when(imageService.generateApiUrl(1L)).thenReturn("/api/images/1");

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        assertThat(result.processedMarkdown()).contains("/api/images/1");
        assertThat(result.processedMarkdown()).doesNotContain("/image/placeholder");
    }

    @Test
    @DisplayName("Element의 content에서 이미지 설명이 추출되어야 한다")
    void shouldExtractDescriptionFromElementContent() throws IOException {
        // given
        String testBase64 = createTestBase64Image();
        String expectedDescription = "그림 1: 시스템 아키텍처 다이어그램";

        UpstageParseResponse response = createMockResponseWithImage(testBase64, expectedDescription);
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        ImageEntity savedImage = createSavedImageEntity(1L);
        when(imageService.saveImage(any(InputStream.class), anyString(), anyString(), anyString()))
                .thenReturn(savedImage);
        when(imageService.generateApiUrl(1L)).thenReturn("/api/images/1");

        // when
        business.parseAndSaveWithImages(file);

        // then - description 인자 캡처하여 검증
        ArgumentCaptor<String> descriptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(imageService).saveImage(
                any(InputStream.class),
                anyString(),
                descriptionCaptor.capture(),
                anyString()
        );
        assertThat(descriptionCaptor.getValue()).isEqualTo(expectedDescription);
    }

    @Test
    @DisplayName("여러 이미지가 포함된 문서 처리 시 각 이미지가 개별적으로 저장되어야 한다")
    void shouldSaveMultipleImagesIndividually() throws IOException {
        // given
        String testBase64 = createTestBase64Image();
        UpstageParseResponse response = createMockResponseWithMultipleImages(testBase64);
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        // 각 이미지 저장 시 다른 ID 반환
        ImageEntity image1 = createSavedImageEntity(1L);
        ImageEntity image2 = createSavedImageEntity(2L);
        ImageEntity image3 = createSavedImageEntity(3L);

        when(imageService.saveImage(any(InputStream.class), anyString(), anyString(), anyString()))
                .thenReturn(image1, image2, image3);
        when(imageService.generateApiUrl(1L)).thenReturn("/api/images/1");
        when(imageService.generateApiUrl(2L)).thenReturn("/api/images/2");
        when(imageService.generateApiUrl(3L)).thenReturn("/api/images/3");

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        verify(imageService, times(3)).saveImage(
                any(InputStream.class),
                anyString(),
                anyString(),
                anyString()
        );
        assertThat(result.processedMarkdown()).contains("/api/images/1");
        assertThat(result.processedMarkdown()).contains("/api/images/2");
        assertThat(result.processedMarkdown()).contains("/api/images/3");
    }

    @Test
    @DisplayName("이미지가 없는 문서 처리 시 ImageService가 호출되지 않아야 한다")
    void shouldNotCallImageServiceWhenNoImages() throws IOException {
        // given
        UpstageParseResponse response = createMockResponseWithoutImage();
        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        // when
        UpstageExampleBusiness.ParseResult result = business.parseAndSaveWithImages(file);

        // then
        verify(imageService, never()).saveImage(
                any(InputStream.class),
                anyString(),
                anyString(),
                anyString()
        );
        assertThat(result.processedMarkdown()).isNotNull();
    }

    @Test
    @DisplayName("description이 없는 Element는 빈 문자열로 저장되어야 한다")
    void shouldSaveWithEmptyDescriptionWhenContentIsNull() throws IOException {
        // given
        String testBase64 = createTestBase64Image();

        // content가 null인 Element
        Element elementWithNullContent = new Element(
                "figure",
                null,  // content가 null
                List.of(),
                1,
                1,
                testBase64
        );

        ContentData contentData = new ContentData(
                "# Test\n\n![image](/image/placeholder)\n\n텍스트 내용",
                null,
                null
        );

        UpstageParseResponse response = new UpstageParseResponse(
                "document-digitize",
                contentData,
                List.of(elementWithNullContent),
                "test-model",
                true,
                null
        );

        MockMultipartFile file = new MockMultipartFile(
                "file", "test.pptx", "application/vnd.ms-powerpoint", "test content".getBytes()
        );

        when(documentService.parseFile(file)).thenReturn(response);

        ImageEntity savedImage = createSavedImageEntity(1L);
        when(imageService.saveImage(any(InputStream.class), anyString(), anyString(), anyString()))
                .thenReturn(savedImage);
        when(imageService.generateApiUrl(1L)).thenReturn("/api/images/1");

        // when
        business.parseAndSaveWithImages(file);

        // then
        ArgumentCaptor<String> descriptionCaptor = ArgumentCaptor.forClass(String.class);
        verify(imageService).saveImage(
                any(InputStream.class),
                anyString(),
                descriptionCaptor.capture(),
                anyString()
        );
        assertThat(descriptionCaptor.getValue()).isEmpty();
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

    private UpstageParseResponse createMockResponseWithImage(String base64Image, String description) {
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

    private UpstageParseResponse createMockResponseWithoutImage() {
        Element textElement = new Element("paragraph", new ContentData("일반 텍스트", null, null), List.of(), 1, 1, null);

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

    private ImageEntity createSavedImageEntity(Long id) {
        return ImageEntity.builder()
                .id(id)
                .imagePath("test-path-" + id + ".png")
                .description("description-" + id)
                .storageType(StorageType.LOCAL)
                .sourceDocument("test.pptx")
                .originalFileName("test_" + id + "_figure.png")
                .build();
    }
}
