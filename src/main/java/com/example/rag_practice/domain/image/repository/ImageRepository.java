package com.example.rag_practice.domain.image.repository;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.enums.StorageType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 이미지 메타데이터 Repository
 */
@Repository
public interface ImageRepository extends JpaRepository<ImageEntity, Long> {

    /**
     * 특정 문서의 모든 이미지 조회
     *
     * @param sourceDocument 원본 문서 파일명
     * @return 해당 문서의 이미지 목록
     */
    List<ImageEntity> findBySourceDocument(String sourceDocument);

    /**
     * 스토리지 타입별 이미지 조회
     *
     * @param storageType 스토리지 타입 (LOCAL, S3, AZURE_BLOB)
     * @return 해당 스토리지 타입의 이미지 목록
     */
    List<ImageEntity> findByStorageType(StorageType storageType);
}
