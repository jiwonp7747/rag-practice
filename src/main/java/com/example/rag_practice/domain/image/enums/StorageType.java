package com.example.rag_practice.domain.image.enums;

/**
 * 이미지 저장소 타입
 * - LOCAL: 로컬 파일 시스템
 * - S3: AWS S3
 * - AZURE_BLOB: Azure Blob Storage (확장용)
 */
public enum StorageType {
    LOCAL,
    S3,
    AZURE_BLOB
}
