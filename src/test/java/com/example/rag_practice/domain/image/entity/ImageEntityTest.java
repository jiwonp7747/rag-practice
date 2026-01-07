package com.example.rag_practice.domain.image.entity;

import com.example.rag_practice.domain.image.enums.StorageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("ImageEntity 단위 테스트")
class ImageEntityTest {

    @Nested
    @DisplayName("Entity 생성 테스트")
    class EntityCreationTest {

        @Test
        @DisplayName("모든 필드가 올바르게 설정된 ImageEntity를 생성할 수 있다")
        void shouldCreateImageEntityWithAllFields() {
            // given
            String imagePath = "/api/images/1";
            String description = "This is a test image description";
            StorageType storageType = StorageType.LOCAL;
            String sourceDocument = "test_document.pptx";
            String originalFileName = "test_document.pptx_123456_1_figure.png";

            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath(imagePath)
                    .description(description)
                    .storageType(storageType)
                    .sourceDocument(sourceDocument)
                    .originalFileName(originalFileName)
                    .build();

            // then
            assertThat(imageEntity.getImagePath()).isEqualTo(imagePath);
            assertThat(imageEntity.getDescription()).isEqualTo(description);
            assertThat(imageEntity.getStorageType()).isEqualTo(storageType);
            assertThat(imageEntity.getSourceDocument()).isEqualTo(sourceDocument);
            assertThat(imageEntity.getOriginalFileName()).isEqualTo(originalFileName);
        }

        @Test
        @DisplayName("createdAt은 엔티티 생성 시 자동으로 설정된다")
        void shouldSetCreatedAtAutomatically() {
            // given
            LocalDateTime beforeCreation = LocalDateTime.now();

            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description("test")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();
            imageEntity.prePersist();

            // then
            assertThat(imageEntity.getCreatedAt()).isNotNull();
            assertThat(imageEntity.getCreatedAt()).isAfterOrEqualTo(beforeCreation);
        }
    }

    @Nested
    @DisplayName("StorageType enum 테스트")
    class StorageTypeTest {

        @Test
        @DisplayName("LOCAL 스토리지 타입을 사용할 수 있다")
        void shouldSupportLocalStorageType() {
            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description("test")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getStorageType()).isEqualTo(StorageType.LOCAL);
            assertThat(imageEntity.getStorageType().name()).isEqualTo("LOCAL");
        }

        @Test
        @DisplayName("S3 스토리지 타입을 사용할 수 있다")
        void shouldSupportS3StorageType() {
            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description("test")
                    .storageType(StorageType.S3)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getStorageType()).isEqualTo(StorageType.S3);
        }

        @Test
        @DisplayName("AZURE_BLOB 스토리지 타입을 사용할 수 있다")
        void shouldSupportAzureBlobStorageType() {
            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description("test")
                    .storageType(StorageType.AZURE_BLOB)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getStorageType()).isEqualTo(StorageType.AZURE_BLOB);
        }
    }

    @Nested
    @DisplayName("필드 유효성 검증 테스트")
    class FieldValidationTest {

        @Test
        @DisplayName("description은 긴 텍스트를 저장할 수 있다")
        void shouldStoreLongDescription() {
            // given
            String longDescription = "A".repeat(5000); // 5000자 설명

            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description(longDescription)
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getDescription()).hasSize(5000);
        }

        @Test
        @DisplayName("null description도 허용된다")
        void shouldAllowNullDescription() {
            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath("/api/images/1")
                    .description(null)
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getDescription()).isNull();
        }
    }

    @Nested
    @DisplayName("API URL 경로 테스트")
    class ApiUrlPathTest {

        @Test
        @DisplayName("API URL 형식의 imagePath를 저장할 수 있다")
        void shouldStoreApiUrlPath() {
            // given
            String apiUrl = "/api/images/12345";

            // when
            ImageEntity imageEntity = ImageEntity.builder()
                    .imagePath(apiUrl)
                    .description("test")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // then
            assertThat(imageEntity.getImagePath()).isEqualTo(apiUrl);
            assertThat(imageEntity.getImagePath()).startsWith("/api/images/");
        }
    }
}
