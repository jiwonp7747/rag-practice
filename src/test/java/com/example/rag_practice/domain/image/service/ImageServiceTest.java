package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import com.example.rag_practice.domain.image.exception.ImageNotFoundException;
import com.example.rag_practice.domain.image.repository.ImageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * ImageService 단위 테스트
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ImageService")
class ImageServiceTest {

    @Mock
    private ImageRepository imageRepository;

    @Mock
    private ImageStorageService storageService;

    private ImageService imageService;

    @BeforeEach
    void setUp() {
        imageService = new ImageService(imageRepository, storageService);
    }

    @Nested
    @DisplayName("saveImage 메서드")
    class SaveImageMethod {

        @Test
        @DisplayName("이미지를 저장하고 엔티티를 반환한다")
        void shouldSaveImageAndReturnEntity() throws IOException {
            // Given
            byte[] imageData = "image-data".getBytes();
            InputStream inputStream = new ByteArrayInputStream(imageData);
            String originalFileName = "test_image.png";
            String description = "테스트 이미지 설명";
            String sourceDocument = "document.pptx";
            String storagePath = "uuid-generated-path.png";

            when(storageService.store(any(InputStream.class), eq(originalFileName)))
                    .thenReturn(storagePath);
            when(storageService.getStorageType()).thenReturn(StorageType.LOCAL);
            when(imageRepository.save(any(ImageEntity.class))).thenAnswer(invocation -> {
                ImageEntity entity = invocation.getArgument(0);
                return ImageEntity.builder()
                        .id(1L)
                        .imagePath(entity.getImagePath())
                        .description(entity.getDescription())
                        .storageType(entity.getStorageType())
                        .sourceDocument(entity.getSourceDocument())
                        .originalFileName(entity.getOriginalFileName())
                        .build();
            });

            // When
            ImageEntity result = imageService.saveImage(
                    inputStream, originalFileName, description, sourceDocument);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(1L);
            assertThat(result.getStorageType()).isEqualTo(StorageType.LOCAL);

            ArgumentCaptor<ImageEntity> captor = ArgumentCaptor.forClass(ImageEntity.class);
            verify(imageRepository).save(captor.capture());

            ImageEntity savedEntity = captor.getValue();
            assertThat(savedEntity.getImagePath()).isEqualTo(storagePath);
            assertThat(savedEntity.getDescription()).isEqualTo(description);
            assertThat(savedEntity.getSourceDocument()).isEqualTo(sourceDocument);
            assertThat(savedEntity.getOriginalFileName()).isEqualTo(originalFileName);
        }
    }

    @Nested
    @DisplayName("getImage 메서드")
    class GetImageMethod {

        @Test
        @DisplayName("ID로 이미지 엔티티를 조회한다")
        void shouldGetImageById() {
            // Given
            Long imageId = 1L;
            ImageEntity entity = ImageEntity.builder()
                    .id(imageId)
                    .imagePath("path.png")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("doc.pptx")
                    .originalFileName("original.png")
                    .build();

            when(imageRepository.findById(imageId)).thenReturn(Optional.of(entity));

            // When
            ImageEntity result = imageService.getImage(imageId);

            // Then
            assertThat(result).isNotNull();
            assertThat(result.getId()).isEqualTo(imageId);
        }

        @Test
        @DisplayName("존재하지 않는 ID 조회 시 예외를 발생시킨다")
        void shouldThrowExceptionForNonExistingId() {
            // Given
            Long imageId = 999L;
            when(imageRepository.findById(imageId)).thenReturn(Optional.empty());

            // When / Then
            assertThatThrownBy(() -> imageService.getImage(imageId))
                    .isInstanceOf(ImageNotFoundException.class)
                    .hasMessageContaining(String.valueOf(imageId));
        }
    }

    @Nested
    @DisplayName("loadImageResource 메서드")
    class LoadImageResourceMethod {

        @Test
        @DisplayName("ID로 이미지 리소스를 로드한다")
        void shouldLoadImageResourceById() {
            // Given
            Long imageId = 1L;
            String storagePath = "stored-path.png";
            ImageEntity entity = ImageEntity.builder()
                    .id(imageId)
                    .imagePath(storagePath)
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("doc.pptx")
                    .originalFileName("original.png")
                    .build();

            Resource mockResource = new ByteArrayResource("image-content".getBytes());

            when(imageRepository.findById(imageId)).thenReturn(Optional.of(entity));
            when(storageService.load(storagePath)).thenReturn(mockResource);

            // When
            Resource result = imageService.loadImageResource(imageId);

            // Then
            assertThat(result).isNotNull();
            verify(storageService).load(storagePath);
        }
    }

    @Nested
    @DisplayName("getImagesByDocument 메서드")
    class GetImagesByDocumentMethod {

        @Test
        @DisplayName("문서명으로 이미지 목록을 조회한다")
        void shouldGetImagesByDocument() {
            // Given
            String sourceDocument = "document.pptx";
            List<ImageEntity> entities = List.of(
                    ImageEntity.builder()
                            .id(1L)
                            .imagePath("path1.png")
                            .storageType(StorageType.LOCAL)
                            .sourceDocument(sourceDocument)
                            .originalFileName("img1.png")
                            .build(),
                    ImageEntity.builder()
                            .id(2L)
                            .imagePath("path2.png")
                            .storageType(StorageType.LOCAL)
                            .sourceDocument(sourceDocument)
                            .originalFileName("img2.png")
                            .build()
            );

            when(imageRepository.findBySourceDocument(sourceDocument)).thenReturn(entities);

            // When
            List<ImageEntity> result = imageService.getImagesByDocument(sourceDocument);

            // Then
            assertThat(result).hasSize(2);
            assertThat(result).allMatch(e -> e.getSourceDocument().equals(sourceDocument));
        }
    }

    @Nested
    @DisplayName("deleteImage 메서드")
    class DeleteImageMethod {

        @Test
        @DisplayName("이미지를 삭제한다")
        void shouldDeleteImage() {
            // Given
            Long imageId = 1L;
            String storagePath = "to-delete.png";
            ImageEntity entity = ImageEntity.builder()
                    .id(imageId)
                    .imagePath(storagePath)
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("doc.pptx")
                    .originalFileName("original.png")
                    .build();

            when(imageRepository.findById(imageId)).thenReturn(Optional.of(entity));
            when(storageService.delete(storagePath)).thenReturn(true);

            // When
            imageService.deleteImage(imageId);

            // Then
            verify(storageService).delete(storagePath);
            verify(imageRepository).delete(entity);
        }
    }

    @Nested
    @DisplayName("generateApiUrl 메서드")
    class GenerateApiUrlMethod {

        @Test
        @DisplayName("이미지 ID로 API URL을 생성한다")
        void shouldGenerateApiUrl() {
            // Given
            Long imageId = 123L;

            // When
            String apiUrl = imageService.generateApiUrl(imageId);

            // Then
            assertThat(apiUrl).isEqualTo("/api/images/123");
        }
    }
}
