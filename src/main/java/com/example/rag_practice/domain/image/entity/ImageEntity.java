package com.example.rag_practice.domain.image.entity;

import com.example.rag_practice.domain.image.enums.StorageType;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 이미지 메타데이터 엔티티
 * - 문서에서 추출된 이미지의 메타데이터를 저장
 * - 실제 이미지 파일은 Storage Service를 통해 관리
 */
@Entity
@Table(name = "images")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class ImageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 이미지 API URL 경로 (예: /api/images/1)
     */
    @Column(nullable = false)
    private String imagePath;

    /**
     * 이미지 설명 (Upstage Document Parser의 figure-description)
     * TEXT 타입으로 긴 설명 저장 가능
     */
    @Column(columnDefinition = "TEXT")
    private String description;

    /**
     * 스토리지 타입 (LOCAL, S3, AZURE_BLOB)
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StorageType storageType;

    /**
     * 원본 문서 파일명 (예: document.pptx)
     */
    @Column(nullable = false)
    private String sourceDocument;

    /**
     * 원본 이미지 파일명 (예: document_123456_1_figure.png)
     */
    @Column(nullable = false)
    private String originalFileName;

    /**
     * 생성 시간 (자동 설정)
     */
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = LocalDateTime.now();
        }
    }
}
