package com.example.rag_practice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web 설정 - 정적 리소스 서빙
 *
 * output-markdown/ 폴더의 이미지와 마크다운 파일을 HTTP로 제공
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 이미지 서빙: http://localhost:8080/images/**
        registry.addResourceHandler("/images/**")
                .addResourceLocations("file:output-markdown/images/");

        // (선택) 마크다운 파일 서빙: http://localhost:8080/markdown/**
        registry.addResourceHandler("/markdown/**")
                .addResourceLocations("file:output-markdown/");
    }
}
