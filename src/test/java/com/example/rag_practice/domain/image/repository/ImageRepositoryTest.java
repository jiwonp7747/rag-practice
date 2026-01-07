package com.example.rag_practice.domain.image.repository;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@DisplayName("ImageRepository 테스트")
class ImageRepositoryTest {

    @Autowired
    private ImageRepository imageRepository;

    @Autowired
    private TestEntityManager entityManager;

    private ImageEntity savedImage1;
    private ImageEntity savedImage2;
    private ImageEntity savedImage3;

    @BeforeEach
    void setUp() {
        // 테스트 데이터 준비
        savedImage1 = createAndSaveImage(
                "/api/images/1",
                "First image description",
                StorageType.LOCAL,
                "document1.pptx",
                "document1_1_figure.png"
        );

        savedImage2 = createAndSaveImage(
                "/api/images/2",
                "Second image description",
                StorageType.LOCAL,
                "document1.pptx",
                "document1_2_figure.png"
        );

        savedImage3 = createAndSaveImage(
                "/api/images/3",
                "Third image description",
                StorageType.S3,
                "document2.pptx",
                "document2_1_figure.png"
        );

        entityManager.flush();
        entityManager.clear();
    }

    private ImageEntity createAndSaveImage(String imagePath, String description,
                                           StorageType storageType, String sourceDocument, String originalFileName) {
        ImageEntity image = ImageEntity.builder()
                .imagePath(imagePath)
                .description(description)
                .storageType(storageType)
                .sourceDocument(sourceDocument)
                .originalFileName(originalFileName)
                .build();
        return entityManager.persist(image);
    }

    @Nested
    @DisplayName("기본 CRUD 테스트")
    class BasicCrudTest {

        @Test
        @DisplayName("이미지를 저장하고 ID로 조회할 수 있다")
        void shouldSaveAndFindById() {
            // given
            ImageEntity newImage = ImageEntity.builder()
                    .imagePath("/api/images/99")
                    .description("New image")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("new_doc.pptx")
                    .originalFileName("new_image.png")
                    .build();

            // when
            ImageEntity saved = imageRepository.save(newImage);
            Optional<ImageEntity> found = imageRepository.findById(saved.getId());

            // then
            assertThat(found).isPresent();
            assertThat(found.get().getImagePath()).isEqualTo("/api/images/99");
            assertThat(found.get().getDescription()).isEqualTo("New image");
        }

        @Test
        @DisplayName("이미지를 삭제할 수 있다")
        void shouldDeleteImage() {
            // given
            Long imageId = savedImage1.getId();
            assertThat(imageRepository.findById(imageId)).isPresent();

            // when
            imageRepository.deleteById(imageId);
            entityManager.flush();

            // then
            assertThat(imageRepository.findById(imageId)).isEmpty();
        }

        @Test
        @DisplayName("모든 이미지를 조회할 수 있다")
        void shouldFindAllImages() {
            // when
            List<ImageEntity> allImages = imageRepository.findAll();

            // then
            assertThat(allImages).hasSize(3);
        }
    }

    @Nested
    @DisplayName("문서명으로 조회 테스트")
    class FindBySourceDocumentTest {

        @Test
        @DisplayName("특정 문서의 모든 이미지를 조회할 수 있다")
        void shouldFindBySourceDocument() {
            // when
            List<ImageEntity> images = imageRepository.findBySourceDocument("document1.pptx");

            // then
            assertThat(images).hasSize(2);
            assertThat(images).extracting(ImageEntity::getSourceDocument)
                    .containsOnly("document1.pptx");
        }

        @Test
        @DisplayName("존재하지 않는 문서명으로 조회하면 빈 리스트를 반환한다")
        void shouldReturnEmptyListForNonExistentDocument() {
            // when
            List<ImageEntity> images = imageRepository.findBySourceDocument("nonexistent.pptx");

            // then
            assertThat(images).isEmpty();
        }
    }

    @Nested
    @DisplayName("스토리지 타입으로 조회 테스트")
    class FindByStorageTypeTest {

        @Test
        @DisplayName("LOCAL 스토리지 타입의 이미지를 조회할 수 있다")
        void shouldFindByLocalStorageType() {
            // when
            List<ImageEntity> images = imageRepository.findByStorageType(StorageType.LOCAL);

            // then
            assertThat(images).hasSize(2);
            assertThat(images).extracting(ImageEntity::getStorageType)
                    .containsOnly(StorageType.LOCAL);
        }

        @Test
        @DisplayName("S3 스토리지 타입의 이미지를 조회할 수 있다")
        void shouldFindByS3StorageType() {
            // when
            List<ImageEntity> images = imageRepository.findByStorageType(StorageType.S3);

            // then
            assertThat(images).hasSize(1);
            assertThat(images.get(0).getStorageType()).isEqualTo(StorageType.S3);
        }

        @Test
        @DisplayName("AZURE_BLOB 타입은 아직 데이터가 없으므로 빈 리스트를 반환한다")
        void shouldReturnEmptyListForAzureBlobType() {
            // when
            List<ImageEntity> images = imageRepository.findByStorageType(StorageType.AZURE_BLOB);

            // then
            assertThat(images).isEmpty();
        }
    }

    @Nested
    @DisplayName("createdAt 자동 설정 테스트")
    class CreatedAtTest {

        @Test
        @DisplayName("저장 시 createdAt이 자동으로 설정된다")
        void shouldSetCreatedAtOnSave() {
            // given
            ImageEntity newImage = ImageEntity.builder()
                    .imagePath("/api/images/100")
                    .description("Test")
                    .storageType(StorageType.LOCAL)
                    .sourceDocument("test.pptx")
                    .originalFileName("test.png")
                    .build();

            // when
            ImageEntity saved = imageRepository.save(newImage);
            entityManager.flush();
            entityManager.clear();

            // then
            ImageEntity found = imageRepository.findById(saved.getId()).orElseThrow();
            assertThat(found.getCreatedAt()).isNotNull();
        }
    }
}
