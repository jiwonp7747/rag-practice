package com.example.rag_practice.domain.upstage.service;

import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class UpstageDocumentService {

    private final RestClient restClient;

    @Value("${upstage.api-key}")
    private String apiKey;

    public UpstageDocumentService(RestClient.Builder builder) {
        this.restClient = builder.baseUrl("https://api.upstage.ai/v1/document-ai").build();
    }

    /**
     * 테스트용: 파싱 전 원본 JSON 응답을 String으로 반환
     * @param file 파싱할 파일
     * @return 원본 JSON 문자열
     */
    public String parseFileRawJson(MultipartFile file) {
        log.info("Upstage 원본 JSON 응답 테스트 시작: {}", file.getOriginalFilename());

        // 1. Multipart 요청 구성
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("document", file.getResource());
        body.add("model", "document-parse-nightly");  // nightly 모델 사용
        body.add("mode", "enhanced");  // 복잡한 표/차트/이미지 처리 모드
        body.add("ocr", "auto");  // OCR 자동 설정
        body.add("output_formats", "[\"markdown\", \"html\", \"text\"]");
        body.add("base64_encoding", "[\"figure\"]");

        // 2. API 호출 - String으로 받기
        String rawResponse = restClient.post()
                .uri("/document-parse")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(String.class);

        log.info("=== 원본 JSON 응답 전체 ===");
        log.info("{}", rawResponse);
        log.info("=== 원본 JSON 응답 종료 ===");

        return rawResponse;
    }

    /**
     * PDF/문서 파일을 Upstage API로 파싱하여 원본 응답 반환
     * @param file 파싱할 파일
     * @return Upstage API 원본 응답
     */
    public UpstageParseResponse parseFile(MultipartFile file) {
        log.info("start upstage parse file: {}", file.getOriginalFilename());
        // 1. Multipart 요청 구성
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("document", file.getResource());
        body.add("model", "document-parse-nightly");  // nightly 모델 사용
        body.add("mode", "enhanced");  // 복잡한 표/차트/이미지 처리 모드
        body.add("ocr", "auto");  // OCR 자동 설정
        body.add("output_formats", "[\"markdown\", \"html\", \"text\"]");  // 모든 포맷 요청
        body.add("base64_encoding", "[\"figure\"]");  // 이미지를 base64로 인코딩하여 반환

        // 2. API 호출
        UpstageParseResponse response = restClient.post()
                .uri("/document-parse")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(body)
                .retrieve()
                .body(UpstageParseResponse.class);

        if (response == null || response.content() == null) {
            throw new RuntimeException("Upstage 파싱 결과가 비어 있습니다.");
        }
        log.info("end upstage parse file: {}", response.api());

        return response;
    }

    /**
     * PDF/문서 파일을 파싱하여 Spring AI Document 객체로 변환
     * @param file 파싱할 파일
     * @return Spring AI Document 리스트
     */
    public List<Document> parseFileToDocuments(MultipartFile file) {
        UpstageParseResponse response = parseFile(file);

        // 3. Spring AI Document 객체로 변환
        // 마크다운 원문을 메인 컨텍스트로 사용하고, 파일명을 메타데이터에 넣습니다.
        return List.of(new Document(
                response.content().markdown(),
                Map.of(
                        "source", file.getOriginalFilename(),
                        "type", "markdown_parsed"
                )
        ));
    }
}
