package com.example.rag_practice.domain.image.controller;

import com.example.rag_practice.domain.image.dto.ImageResponse;
import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.service.ImageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 이미지 API 컨트롤러
 * - 이미지 메타데이터 조회
 * - 이미지 파일 다운로드
 * - 문서별 이미지 목록 조회
 */
@Slf4j
@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageController {

    private final ImageService imageService;

    /**
     * 이미지 메타데이터 조회
     * GET /api/images/{id}
     */
    @GetMapping("/{id}")
    public ResponseEntity<ImageResponse> getImage(@PathVariable Long id) {
        log.debug("이미지 메타데이터 조회 요청: id={}", id);
        ImageEntity entity = imageService.getImage(id);
        return ResponseEntity.ok(ImageResponse.from(entity));
    }

    /**
     * 이미지 파일 다운로드
     * GET /api/images/{id}/download
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<Resource> downloadImage(@PathVariable Long id) {
        log.debug("이미지 다운로드 요청: id={}", id);

        ImageEntity entity = imageService.getImage(id);
        Resource resource = imageService.loadImageResource(id);

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + entity.getOriginalFileName() + "\"")
                .body(resource);
    }

    /**
     * 문서별 이미지 목록 조회
     * GET /api/images/document/{documentName}
     */
    @GetMapping("/document/{documentName}")
    public ResponseEntity<List<ImageResponse>> getImagesByDocument(
            @PathVariable String documentName) {
        log.debug("문서별 이미지 목록 조회 요청: document={}", documentName);

        List<ImageEntity> entities = imageService.getImagesByDocument(documentName);
        List<ImageResponse> responses = entities.stream()
                .map(ImageResponse::from)
                .collect(Collectors.toList());

        return ResponseEntity.ok(responses);
    }
}
