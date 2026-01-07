package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.enums.StorageType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ImageStorageService 인터페이스 계약 테스트
 * - 모든 구현체가 준수해야 하는 기본 동작 정의
 */
@DisplayName("ImageStorageService 인터페이스")
class ImageStorageServiceTest {

    @Nested
    @DisplayName("store 메서드")
    class StoreMethod {

        @Test
        @DisplayName("이미지 저장 시 고유한 저장 경로를 반환해야 한다")
        void shouldReturnUniqueStoragePath() throws IOException {
            // Given
            ImageStorageService storageService = createTestStorageService();
            byte[] imageData = "test-image-data".getBytes();
            InputStream inputStream = new ByteArrayInputStream(imageData);
            String originalFileName = "test_image.png";

            // When
            String storagePath = storageService.store(inputStream, originalFileName);

            // Then
            assertThat(storagePath).isNotNull();
            assertThat(storagePath).isNotEmpty();
        }

        @Test
        @DisplayName("다른 파일을 저장하면 다른 경로를 반환해야 한다")
        void shouldReturnDifferentPathsForDifferentFiles() throws IOException {
            // Given
            ImageStorageService storageService = createTestStorageService();
            InputStream stream1 = new ByteArrayInputStream("image1".getBytes());
            InputStream stream2 = new ByteArrayInputStream("image2".getBytes());

            // When
            String path1 = storageService.store(stream1, "image1.png");
            String path2 = storageService.store(stream2, "image2.png");

            // Then
            assertThat(path1).isNotEqualTo(path2);
        }
    }

    @Nested
    @DisplayName("load 메서드")
    class LoadMethod {

        @Test
        @DisplayName("저장된 이미지를 Resource로 로드할 수 있어야 한다")
        void shouldLoadStoredImageAsResource() throws IOException {
            // Given
            ImageStorageService storageService = createTestStorageService();
            byte[] imageData = "test-image-content".getBytes();
            InputStream inputStream = new ByteArrayInputStream(imageData);
            String storagePath = storageService.store(inputStream, "test.png");

            // When
            Resource resource = storageService.load(storagePath);

            // Then
            assertThat(resource).isNotNull();
            assertThat(resource.exists()).isTrue();
        }
    }

    @Nested
    @DisplayName("delete 메서드")
    class DeleteMethod {

        @Test
        @DisplayName("저장된 이미지를 삭제할 수 있어야 한다")
        void shouldDeleteStoredImage() throws IOException {
            // Given
            ImageStorageService storageService = createTestStorageService();
            InputStream inputStream = new ByteArrayInputStream("delete-test".getBytes());
            String storagePath = storageService.store(inputStream, "delete-test.png");

            // When
            boolean deleted = storageService.delete(storagePath);

            // Then
            assertThat(deleted).isTrue();
        }
    }

    @Nested
    @DisplayName("getStorageType 메서드")
    class GetStorageTypeMethod {

        @Test
        @DisplayName("구현체의 스토리지 타입을 반환해야 한다")
        void shouldReturnStorageType() {
            // Given
            ImageStorageService storageService = createTestStorageService();

            // When
            StorageType storageType = storageService.getStorageType();

            // Then
            assertThat(storageType).isNotNull();
        }
    }

    @Nested
    @DisplayName("exists 메서드")
    class ExistsMethod {

        @Test
        @DisplayName("존재하는 파일은 true를 반환해야 한다")
        void shouldReturnTrueForExistingFile() throws IOException {
            // Given
            ImageStorageService storageService = createTestStorageService();
            InputStream inputStream = new ByteArrayInputStream("exists-test".getBytes());
            String storagePath = storageService.store(inputStream, "exists-test.png");

            // When
            boolean exists = storageService.exists(storagePath);

            // Then
            assertThat(exists).isTrue();
        }

        @Test
        @DisplayName("존재하지 않는 파일은 false를 반환해야 한다")
        void shouldReturnFalseForNonExistingFile() {
            // Given
            ImageStorageService storageService = createTestStorageService();

            // When
            boolean exists = storageService.exists("non-existing-file.png");

            // Then
            assertThat(exists).isFalse();
        }
    }

    /**
     * 테스트용 간단한 인메모리 StorageService 구현
     */
    private ImageStorageService createTestStorageService() {
        return new InMemoryImageStorageService();
    }
}
