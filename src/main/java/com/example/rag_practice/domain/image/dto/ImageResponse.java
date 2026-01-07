package com.example.rag_practice.domain.image.dto;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * 이미지 조회 응답 DTO
 */
@Getter
@Builder
public class ImageResponse {

    private Long id;
    private String imagePath;
    private String description;
    private StorageType storageType;
    private String sourceDocument;
    private String originalFileName;
    private LocalDateTime createdAt;
    private String apiUrl;

    /**
     * Entity를 Response DTO로 변환
     */
    public static ImageResponse from(ImageEntity entity) {
        return ImageResponse.builder()
                .id(entity.getId())
                .imagePath(entity.getImagePath())
                .description(entity.getDescription())
                .storageType(entity.getStorageType())
                .sourceDocument(entity.getSourceDocument())
                .originalFileName(entity.getOriginalFileName())
                .createdAt(entity.getCreatedAt())
                .apiUrl("/api/images/" + entity.getId())
                .build();
    }
}
