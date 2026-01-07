package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.enums.StorageType;
import com.example.rag_practice.domain.image.exception.ImageStorageException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * LocalImageStorageService 단위 테스트
 * - 로컬 파일 시스템 기반 이미지 저장/조회/삭제 테스트
 */
@DisplayName("LocalImageStorageService")
class LocalImageStorageServiceTest {

    @TempDir
    Path tempDir;

    private LocalImageStorageService storageService;

    @BeforeEach
    void setUp() {
        storageService = new LocalImageStorageService(tempDir.toString());
        storageService.init(); // @PostConstruct 대신 수동 호출
    }

    @Nested
    @DisplayName("store 메서드")
    class StoreMethod {

        @Test
        @DisplayName("이미지를 로컬 파일 시스템에 저장한다")
        void shouldStoreImageToLocalFileSystem() throws IOException {
            // Given
            byte[] imageData = "test-image-data".getBytes();
            InputStream inputStream = new ByteArrayInputStream(imageData);
            String originalFileName = "test_image.png";

            // When
            String storagePath = storageService.store(inputStream, originalFileName);

            // Then
            assertThat(storagePath).isNotNull();
            assertThat(storagePath).endsWith(".png");

            Path savedFile = tempDir.resolve(storagePath);
            assertThat(Files.exists(savedFile)).isTrue();
            assertThat(Files.readAllBytes(savedFile)).isEqualTo(imageData);
        }

        @Test
        @DisplayName("UUID 기반의 고유한 파일명을 생성한다")
        void shouldGenerateUniqueFileName() throws IOException {
            // Given
            InputStream stream1 = new ByteArrayInputStream("image1".getBytes());
            InputStream stream2 = new ByteArrayInputStream("image2".getBytes());
            String originalFileName = "same_name.png";

            // When
            String path1 = storageService.store(stream1, originalFileName);
            String path2 = storageService.store(stream2, originalFileName);

            // Then
            assertThat(path1).isNotEqualTo(path2);
        }

        @Test
        @DisplayName("원본 파일 확장자를 유지한다")
        void shouldPreserveOriginalFileExtension() throws IOException {
            // Given
            InputStream inputStream = new ByteArrayInputStream("test".getBytes());
            String originalFileName = "image.jpg";

            // When
            String storagePath = storageService.store(inputStream, originalFileName);

            // Then
            assertThat(storagePath).endsWith(".jpg");
        }

        @Test
        @DisplayName("확장자가 없는 파일도 처리한다")
        void shouldHandleFileWithoutExtension() throws IOException {
            // Given
            InputStream inputStream = new ByteArrayInputStream("test".getBytes());
            String originalFileName = "no_extension";

            // When
            String storagePath = storageService.store(inputStream, originalFileName);

            // Then
            assertThat(storagePath).isNotNull();
            assertThat(storagePath).doesNotContain(".");
        }

        @Test
        @DisplayName("null InputStream은 예외를 발생시킨다")
        void shouldThrowExceptionForNullInputStream() {
            // Given / When / Then
            assertThatThrownBy(() -> storageService.store(null, "test.png"))
                    .isInstanceOf(ImageStorageException.class)
                    .hasMessageContaining("InputStream");
        }

        @Test
        @DisplayName("null 파일명은 예외를 발생시킨다")
        void shouldThrowExceptionForNullFileName() {
            // Given
            InputStream inputStream = new ByteArrayInputStream("test".getBytes());

            // When / Then
            assertThatThrownBy(() -> storageService.store(inputStream, null))
                    .isInstanceOf(ImageStorageException.class)
                    .hasMessageContaining("파일명");
        }
    }

    @Nested
    @DisplayName("load 메서드")
    class LoadMethod {

        @Test
        @DisplayName("저장된 이미지를 Resource로 반환한다")
        void shouldReturnResourceForStoredImage() throws IOException {
            // Given
            byte[] imageData = "stored-image".getBytes();
            InputStream inputStream = new ByteArrayInputStream(imageData);
            String storagePath = storageService.store(inputStream, "test.png");

            // When
            Resource resource = storageService.load(storagePath);

            // Then
            assertThat(resource).isNotNull();
            assertThat(resource.exists()).isTrue();
            assertThat(resource.isReadable()).isTrue();

            try (InputStream loadedStream = resource.getInputStream()) {
                byte[] loadedData = loadedStream.readAllBytes();
                assertThat(loadedData).isEqualTo(imageData);
            }
        }

        @Test
        @DisplayName("존재하지 않는 파일은 예외를 발생시킨다")
        void shouldThrowExceptionForNonExistingFile() {
            // Given / When / Then
            assertThatThrownBy(() -> storageService.load("non-existing.png"))
                    .isInstanceOf(ImageStorageException.class)
                    .hasMessageContaining("존재하지 않");
        }

        @Test
        @DisplayName("null 경로는 예외를 발생시킨다")
        void shouldThrowExceptionForNullPath() {
            // Given / When / Then
            assertThatThrownBy(() -> storageService.load(null))
                    .isInstanceOf(ImageStorageException.class);
        }
    }

    @Nested
    @DisplayName("delete 메서드")
    class DeleteMethod {

        @Test
        @DisplayName("저장된 이미지를 삭제한다")
        void shouldDeleteStoredImage() throws IOException {
            // Given
            InputStream inputStream = new ByteArrayInputStream("to-delete".getBytes());
            String storagePath = storageService.store(inputStream, "delete.png");
            Path filePath = tempDir.resolve(storagePath);
            assertThat(Files.exists(filePath)).isTrue();

            // When
            boolean deleted = storageService.delete(storagePath);

            // Then
            assertThat(deleted).isTrue();
            assertThat(Files.exists(filePath)).isFalse();
        }

        @Test
        @DisplayName("존재하지 않는 파일 삭제 시 false를 반환한다")
        void shouldReturnFalseForNonExistingFile() {
            // Given / When
            boolean deleted = storageService.delete("non-existing.png");

            // Then
            assertThat(deleted).isFalse();
        }

        @Test
        @DisplayName("null 경로는 false를 반환한다")
        void shouldReturnFalseForNullPath() {
            // Given / When
            boolean deleted = storageService.delete(null);

            // Then
            assertThat(deleted).isFalse();
        }
    }

    @Nested
    @DisplayName("exists 메서드")
    class ExistsMethod {

        @Test
        @DisplayName("존재하는 파일은 true를 반환한다")
        void shouldReturnTrueForExistingFile() throws IOException {
            // Given
            InputStream inputStream = new ByteArrayInputStream("exists".getBytes());
            String storagePath = storageService.store(inputStream, "exists.png");

            // When
            boolean exists = storageService.exists(storagePath);

            // Then
            assertThat(exists).isTrue();
        }

        @Test
        @DisplayName("존재하지 않는 파일은 false를 반환한다")
        void shouldReturnFalseForNonExistingFile() {
            // Given / When
            boolean exists = storageService.exists("non-existing.png");

            // Then
            assertThat(exists).isFalse();
        }

        @Test
        @DisplayName("null 경로는 false를 반환한다")
        void shouldReturnFalseForNullPath() {
            // Given / When
            boolean exists = storageService.exists(null);

            // Then
            assertThat(exists).isFalse();
        }
    }

    @Nested
    @DisplayName("getStorageType 메서드")
    class GetStorageTypeMethod {

        @Test
        @DisplayName("LOCAL 스토리지 타입을 반환한다")
        void shouldReturnLocalStorageType() {
            // Given / When
            StorageType storageType = storageService.getStorageType();

            // Then
            assertThat(storageType).isEqualTo(StorageType.LOCAL);
        }
    }

    @Nested
    @DisplayName("경로 탐색 공격 방지")
    class PathTraversalPrevention {

        @Test
        @DisplayName("상위 디렉토리 접근 시도를 차단한다")
        void shouldPreventParentDirectoryAccess() {
            // Given
            InputStream inputStream = new ByteArrayInputStream("test".getBytes());
            String maliciousFileName = "../../../etc/passwd";

            // When / Then
            assertThatThrownBy(() -> storageService.store(inputStream, maliciousFileName))
                    .isInstanceOf(ImageStorageException.class)
                    .hasMessageContaining("잘못된 파일명");
        }

        @Test
        @DisplayName("절대 경로 로드 시도를 차단한다")
        void shouldPreventAbsolutePathLoad() {
            // Given
            String absolutePath = "/etc/passwd";

            // When / Then
            assertThatThrownBy(() -> storageService.load(absolutePath))
                    .isInstanceOf(ImageStorageException.class);
        }
    }
}
