package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.exception.ImageNotFoundException;
import com.example.rag_practice.domain.image.repository.ImageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * 이미지 비즈니스 로직 서비스
 * - 이미지 저장/조회/삭제 기능
 * - Storage Service와 Repository 통합
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageService {

    private final ImageRepository imageRepository;
    private final ImageStorageService storageService;

    /**
     * 이미지를 저장하고 엔티티 생성
     *
     * @param inputStream    이미지 데이터
     * @param originalFileName 원본 파일명
     * @param description    이미지 설명
     * @param sourceDocument 원본 문서명
     * @return 저장된 이미지 엔티티
     */
    @Transactional
    public ImageEntity saveImage(InputStream inputStream, String originalFileName,
                                  String description, String sourceDocument) throws IOException {
        // 스토리지에 파일 저장
        String storagePath = storageService.store(inputStream, originalFileName);

        // 엔티티 생성 및 저장
        ImageEntity entity = ImageEntity.builder()
                .imagePath(storagePath)
                .description(description)
                .storageType(storageService.getStorageType())
                .sourceDocument(sourceDocument)
                .originalFileName(originalFileName)
                .build();

        ImageEntity savedEntity = imageRepository.save(entity);
        log.info("이미지 저장 완료: id={}, path={}", savedEntity.getId(), storagePath);

        return savedEntity;
    }

    /**
     * ID로 이미지 엔티티 조회
     *
     * @param imageId 이미지 ID
     * @return 이미지 엔티티
     * @throws ImageNotFoundException 이미지가 존재하지 않을 때
     */
    @Transactional(readOnly = true)
    public ImageEntity getImage(Long imageId) {
        return imageRepository.findById(imageId)
                .orElseThrow(() -> new ImageNotFoundException(imageId));
    }

    /**
     * ID로 이미지 리소스 로드
     *
     * @param imageId 이미지 ID
     * @return 이미지 리소스
     */
    @Transactional(readOnly = true)
    public Resource loadImageResource(Long imageId) {
        ImageEntity entity = getImage(imageId);
        return storageService.load(entity.getImagePath());
    }

    /**
     * 문서명으로 이미지 목록 조회
     *
     * @param sourceDocument 원본 문서명
     * @return 이미지 엔티티 목록
     */
    @Transactional(readOnly = true)
    public List<ImageEntity> getImagesByDocument(String sourceDocument) {
        return imageRepository.findBySourceDocument(sourceDocument);
    }

    /**
     * 이미지 삭제
     *
     * @param imageId 삭제할 이미지 ID
     */
    @Transactional
    public void deleteImage(Long imageId) {
        ImageEntity entity = getImage(imageId);

        // 스토리지에서 파일 삭제
        boolean deleted = storageService.delete(entity.getImagePath());
        if (!deleted) {
            log.warn("스토리지에서 파일 삭제 실패: {}", entity.getImagePath());
        }

        // DB에서 엔티티 삭제
        imageRepository.delete(entity);
        log.info("이미지 삭제 완료: id={}", imageId);
    }

    /**
     * 이미지 ID로 API URL 생성
     *
     * @param imageId 이미지 ID
     * @return API URL (예: /api/images/123)
     */
    public String generateApiUrl(Long imageId) {
        return "/api/images/" + imageId;
    }
}
