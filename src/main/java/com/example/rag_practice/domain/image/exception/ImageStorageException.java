package com.example.rag_practice.domain.image.exception;

/**
 * 이미지 스토리지 작업 중 발생하는 예외
 */
public class ImageStorageException extends RuntimeException {

    public ImageStorageException(String message) {
        super(message);
    }

    public ImageStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
