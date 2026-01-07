package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.enums.StorageType;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;

/**
 * 이미지 스토리지 서비스 인터페이스
 * - 로컬/S3/Azure Blob 등 다양한 스토리지 지원을 위한 추상화
 */
public interface ImageStorageService {

    /**
     * 이미지를 스토리지에 저장
     *
     * @param inputStream 이미지 데이터 스트림
     * @param originalFileName 원본 파일명 (확장자 추출용)
     * @return 저장된 파일의 스토리지 경로
     * @throws IOException 저장 실패 시
     */
    String store(InputStream inputStream, String originalFileName) throws IOException;

    /**
     * 스토리지에서 이미지를 로드
     *
     * @param storagePath 저장된 파일의 경로
     * @return 이미지 리소스
     */
    Resource load(String storagePath);

    /**
     * 스토리지에서 이미지를 삭제
     *
     * @param storagePath 삭제할 파일의 경로
     * @return 삭제 성공 여부
     */
    boolean delete(String storagePath);

    /**
     * 스토리지에 이미지 존재 여부 확인
     *
     * @param storagePath 확인할 파일의 경로
     * @return 존재 여부
     */
    boolean exists(String storagePath);

    /**
     * 스토리지 타입 반환
     *
     * @return 스토리지 타입 (LOCAL, S3, AZURE_BLOB)
     */
    StorageType getStorageType();
}
