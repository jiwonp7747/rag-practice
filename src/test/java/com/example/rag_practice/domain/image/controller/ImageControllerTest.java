package com.example.rag_practice.domain.image.controller;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import com.example.rag_practice.domain.image.exception.ImageNotFoundException;
import com.example.rag_practice.domain.image.service.ImageService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ImageController.class)
@DisplayName("ImageController 단위 테스트")
class ImageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ImageService imageService;

    @Nested
    @DisplayName("GET /api/images/{id}")
    class GetImageById {

        @Test
        @DisplayName("이미지 메타데이터 조회 성공")
        void getImageMetadata_Success() throws Exception {
            // given
            Long imageId = 1L;
            ImageEntity entity = createTestEntity(imageId);
            given(imageService.getImage(imageId)).willReturn(entity);

            // when & then
            mockMvc.perform(get("/api/images/{id}", imageId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(imageId))
                    .andExpect(jsonPath("$.description").value("테스트 이미지 설명"))
                    .andExpect(jsonPath("$.sourceDocument").value("test.pptx"))
                    .andExpect(jsonPath("$.apiUrl").value("/api/images/1"));
        }

        @Test
        @DisplayName("존재하지 않는 이미지 조회 시 404 반환")
        void getImageMetadata_NotFound() throws Exception {
            // given
            Long imageId = 999L;
            given(imageService.getImage(imageId))
                    .willThrow(new ImageNotFoundException(imageId));

            // when & then
            mockMvc.perform(get("/api/images/{id}", imageId))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /api/images/{id}/download")
    class DownloadImage {

        @Test
        @DisplayName("이미지 파일 다운로드 성공")
        void downloadImage_Success() throws Exception {
            // given
            Long imageId = 1L;
            byte[] imageData = "fake-image-data".getBytes();
            Resource resource = new ByteArrayResource(imageData);

            ImageEntity entity = createTestEntity(imageId);
            given(imageService.getImage(imageId)).willReturn(entity);
            given(imageService.loadImageResource(imageId)).willReturn(resource);

            // when & then
            mockMvc.perform(get("/api/images/{id}/download", imageId))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                    .andExpect(header().string("Content-Disposition",
                            "attachment; filename=\"test_image.png\""));
        }

        @Test
        @DisplayName("존재하지 않는 이미지 다운로드 시 404 반환")
        void downloadImage_NotFound() throws Exception {
            // given
            Long imageId = 999L;
            given(imageService.loadImageResource(imageId))
                    .willThrow(new ImageNotFoundException(imageId));

            // when & then
            mockMvc.perform(get("/api/images/{id}/download", imageId))
                    .andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("GET /api/images/document/{documentName}")
    class GetImagesByDocument {

        @Test
        @DisplayName("문서별 이미지 목록 조회 성공")
        void getImagesByDocument_Success() throws Exception {
            // given
            String documentName = "test.pptx";
            List<ImageEntity> entities = Arrays.asList(
                    createTestEntity(1L),
                    createTestEntity(2L)
            );
            given(imageService.getImagesByDocument(documentName)).willReturn(entities);

            // when & then
            mockMvc.perform(get("/api/images/document/{documentName}", documentName))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].id").value(1))
                    .andExpect(jsonPath("$[1].id").value(2));
        }

        @Test
        @DisplayName("이미지가 없는 문서 조회 시 빈 배열 반환")
        void getImagesByDocument_Empty() throws Exception {
            // given
            String documentName = "empty.pptx";
            given(imageService.getImagesByDocument(documentName))
                    .willReturn(Collections.emptyList());

            // when & then
            mockMvc.perform(get("/api/images/document/{documentName}", documentName))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(0));
        }
    }

    private ImageEntity createTestEntity(Long id) {
        return ImageEntity.builder()
                .id(id)
                .imagePath("/storage/images/test_image.png")
                .description("테스트 이미지 설명")
                .storageType(StorageType.LOCAL)
                .sourceDocument("test.pptx")
                .originalFileName("test_image.png")
                .createdAt(LocalDateTime.now())
                .build();
    }
}
