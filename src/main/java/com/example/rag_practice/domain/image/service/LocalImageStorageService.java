package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.enums.StorageType;
import com.example.rag_practice.domain.image.exception.ImageStorageException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

/**
 * 로컬 파일 시스템 기반 이미지 스토리지 서비스
 * - 파일을 로컬 디렉토리에 저장/조회/삭제
 * - 경로 탐색 공격 방지 포함
 */
@Slf4j
@Service
public class LocalImageStorageService implements ImageStorageService {

    private final Path rootLocation;

    public LocalImageStorageService(@Value("${image.storage.local.path:output-markdown/images}") String storagePath) {
        this.rootLocation = Paths.get(storagePath).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation);
            log.info("이미지 저장 디렉토리 초기화: {}", rootLocation);
        } catch (IOException e) {
            throw new ImageStorageException("이미지 저장 디렉토리 생성 실패: " + rootLocation, e);
        }
    }

    @Override
    public String store(InputStream inputStream, String originalFileName) throws IOException {
        validateStoreParams(inputStream, originalFileName);
        validateFileName(originalFileName);

        String storagePath = generateStoragePath(originalFileName);
        Path destinationFile = rootLocation.resolve(storagePath).normalize();

        // 경로 탐색 공격 방지
        if (!destinationFile.startsWith(rootLocation)) {
            throw new ImageStorageException("잘못된 저장 경로: " + storagePath);
        }

        Files.copy(inputStream, destinationFile, StandardCopyOption.REPLACE_EXISTING);
        log.debug("이미지 저장 완료: {}", storagePath);

        return storagePath;
    }

    @Override
    public Resource load(String storagePath) {
        if (storagePath == null) {
            throw new ImageStorageException("저장 경로가 null입니다");
        }

        // 절대 경로 차단
        if (storagePath.startsWith("/") || storagePath.startsWith("\\") ||
            (storagePath.length() > 1 && storagePath.charAt(1) == ':')) {
            throw new ImageStorageException("절대 경로는 허용되지 않습니다: " + storagePath);
        }

        try {
            Path file = rootLocation.resolve(storagePath).normalize();

            // 경로 탐색 공격 방지
            if (!file.startsWith(rootLocation)) {
                throw new ImageStorageException("잘못된 경로: " + storagePath);
            }

            Resource resource = new UrlResource(file.toUri());

            if (resource.exists() && resource.isReadable()) {
                return resource;
            } else {
                throw new ImageStorageException("파일이 존재하지 않거나 읽을 수 없습니다: " + storagePath);
            }
        } catch (MalformedURLException e) {
            throw new ImageStorageException("잘못된 파일 경로: " + storagePath, e);
        }
    }

    @Override
    public boolean delete(String storagePath) {
        if (storagePath == null) {
            return false;
        }

        try {
            Path file = rootLocation.resolve(storagePath).normalize();

            // 경로 탐색 공격 방지
            if (!file.startsWith(rootLocation)) {
                log.warn("잘못된 삭제 경로 시도: {}", storagePath);
                return false;
            }

            boolean deleted = Files.deleteIfExists(file);
            if (deleted) {
                log.debug("이미지 삭제 완료: {}", storagePath);
            }
            return deleted;
        } catch (IOException e) {
            log.error("이미지 삭제 실패: {}", storagePath, e);
            return false;
        }
    }

    @Override
    public boolean exists(String storagePath) {
        if (storagePath == null) {
            return false;
        }

        Path file = rootLocation.resolve(storagePath).normalize();

        // 경로 탐색 공격 방지
        if (!file.startsWith(rootLocation)) {
            return false;
        }

        return Files.exists(file);
    }

    @Override
    public StorageType getStorageType() {
        return StorageType.LOCAL;
    }

    private void validateStoreParams(InputStream inputStream, String originalFileName) {
        if (inputStream == null) {
            throw new ImageStorageException("InputStream이 null입니다");
        }
        if (originalFileName == null || originalFileName.isBlank()) {
            throw new ImageStorageException("파일명이 null이거나 비어있습니다");
        }
    }

    private void validateFileName(String fileName) {
        if (fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            throw new ImageStorageException("잘못된 파일명: " + fileName);
        }
    }

    private String generateStoragePath(String originalFileName) {
        String extension = getExtension(originalFileName);
        return UUID.randomUUID().toString() + extension;
    }

    private String getExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf("."));
    }
}
