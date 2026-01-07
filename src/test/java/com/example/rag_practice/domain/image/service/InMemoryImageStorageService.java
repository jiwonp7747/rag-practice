package com.example.rag_practice.domain.image.service;

import com.example.rag_practice.domain.image.enums.StorageType;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 테스트용 인메모리 이미지 스토리지 서비스
 * - 메모리에 이미지 데이터를 저장하여 빠른 테스트 지원
 */
public class InMemoryImageStorageService implements ImageStorageService {

    private final Map<String, byte[]> storage = new ConcurrentHashMap<>();

    @Override
    public String store(InputStream inputStream, String originalFileName) throws IOException {
        String storagePath = UUID.randomUUID().toString() + getExtension(originalFileName);
        byte[] data = inputStream.readAllBytes();
        storage.put(storagePath, data);
        return storagePath;
    }

    @Override
    public Resource load(String storagePath) {
        byte[] data = storage.get(storagePath);
        if (data == null) {
            throw new RuntimeException("File not found: " + storagePath);
        }
        return new ByteArrayResource(data) {
            @Override
            public boolean exists() {
                return true;
            }
        };
    }

    @Override
    public boolean delete(String storagePath) {
        return storage.remove(storagePath) != null;
    }

    @Override
    public boolean exists(String storagePath) {
        return storage.containsKey(storagePath);
    }

    @Override
    public StorageType getStorageType() {
        return StorageType.LOCAL;
    }

    private String getExtension(String fileName) {
        if (fileName == null || !fileName.contains(".")) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf("."));
    }
}
