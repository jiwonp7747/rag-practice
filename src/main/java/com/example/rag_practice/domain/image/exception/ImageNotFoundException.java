package com.example.rag_practice.domain.image.exception;

/**
 * 이미지를 찾을 수 없을 때 발생하는 예외
 */
public class ImageNotFoundException extends RuntimeException {

    public ImageNotFoundException(Long imageId) {
        super("이미지를 찾을 수 없습니다: ID=" + imageId);
    }

    public ImageNotFoundException(String message) {
        super(message);
    }
}
