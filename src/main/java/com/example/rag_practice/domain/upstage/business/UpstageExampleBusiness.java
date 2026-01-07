package com.example.rag_practice.domain.upstage.business;

import com.example.rag_practice.domain.image.entity.ImageEntity;
import com.example.rag_practice.domain.image.service.ImageService;
import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 문서 파싱 비즈니스 로직
 * - Upstage Document Parser를 통한 문서 파싱
 * - 이미지 추출 및 ImageService를 통한 저장
 * - 마크다운 파일 생성 및 이미지 경로 교체
 */
@Component
@Slf4j
public class UpstageExampleBusiness {

    private final UpstageDocumentService documentService;
    private final ImageService imageService;
    private final Path rootLocation;

    /**
     * 프로덕션용 생성자 (Spring 의존성 주입)
     */
    @org.springframework.beans.factory.annotation.Autowired
    public UpstageExampleBusiness(
            UpstageDocumentService documentService,
            ImageService imageService,
            @Value("${document.output.path:output-markdown}") String outputPath) throws IOException {
        this.documentService = documentService;
        this.imageService = imageService;
        this.rootLocation = Paths.get(outputPath);

        // 초기화: 저장할 폴더가 없으면 생성
        Files.createDirectories(rootLocation);
        log.info("문서 출력 경로 초기화: {}", rootLocation.toAbsolutePath());
    }

    /**
     * 테스트용 생성자 (Path 직접 주입)
     */
    public UpstageExampleBusiness(
            UpstageDocumentService documentService,
            ImageService imageService,
            Path outputPath) throws IOException {
        this.documentService = documentService;
        this.imageService = imageService;
        this.rootLocation = outputPath;

        Files.createDirectories(rootLocation);
    }

    /**
     * 파싱 결과 (파일 경로 + 처리된 마크다운)
     */
    public record ParseResult(String filePath, String processedMarkdown) {}

    /**
     * 문서를 파싱하고 이미지를 저장한 후 마크다운 파일 생성
     *
     * @param file 파싱할 문서 파일
     * @return 파싱 결과 (마크다운 파일 경로, 처리된 마크다운 내용)
     */
    public ParseResult parseAndSaveWithImages(MultipartFile file) throws IOException {
        log.info("Business Layer: 문서 파싱 및 저장 시작: {}", file.getOriginalFilename());

        // 1. DocumentService를 통해 파싱 수행
        UpstageParseResponse response = documentService.parseFile(file);

        if (response == null || response.content() == null) {
            throw new RuntimeException("파싱된 내용이 없습니다.");
        }

        // 페이지별 elements 개수 로깅
        if (response.elements() != null) {
            Map<Integer, Long> elementsByPage = response.elements().stream()
                .collect(java.util.stream.Collectors.groupingBy(
                    UpstageParseResponse.Element::page,
                    java.util.stream.Collectors.counting()
                ));
            log.debug("페이지별 element 수: {}", elementsByPage);
        }

        // 2. 마크다운 내용 추출
        String markdownContent = response.content().markdown();

        // 마크다운이 비어있으면 HTML 또는 텍스트 사용
        if (markdownContent == null || markdownContent.isEmpty()) {
            log.warn("마크다운이 비어있어 HTML을 사용합니다.");
            markdownContent = response.content().html();
        }

        // 3. Elements의 이미지 저장 및 API URL 매핑 수집
        String timestamp = String.valueOf(System.currentTimeMillis());
        String baseFileName = file.getOriginalFilename() + "_" + timestamp;
        String sourceDocument = file.getOriginalFilename();
        List<String> imageApiUrls = new ArrayList<>();

        if (response.elements() != null && !response.elements().isEmpty()) {
            imageApiUrls = saveElementImagesAndGetApiUrls(response, baseFileName, sourceDocument);
        }

        // 4. 마크다운의 placeholder를 실제 API URL로 교체
        String processedMarkdown = replaceImagePlaceholders(markdownContent, imageApiUrls);

        // 5. 마크다운 파일 저장
        String markdownFileName = baseFileName + ".md";
        Path markdownFilePath = rootLocation.resolve(markdownFileName);

        Files.writeString(markdownFilePath, processedMarkdown);
        log.info("마크다운 파일 저장 완료: {}", markdownFilePath.toAbsolutePath());

        return new ParseResult(markdownFilePath.toString(), processedMarkdown);
    }

    /**
     * Elements의 이미지를 ImageService를 통해 저장하고 API URL 목록을 반환
     *
     * @param response 파싱 응답
     * @param baseFileName 기본 파일명 (타임스탬프 포함)
     * @param sourceDocument 원본 문서명
     * @return 이미지 API URL 목록 (순서대로)
     */
    private List<String> saveElementImagesAndGetApiUrls(
            UpstageParseResponse response,
            String baseFileName,
            String sourceDocument) throws IOException {

        List<String> apiUrls = new ArrayList<>();
        int imageCount = 0;

        for (UpstageParseResponse.Element element : response.elements()) {
            // figure 카테고리이고 base64 이미지가 있는 경우 처리
            if ("figure".equals(element.category())
                && element.base64Encoding() != null
                && !element.base64Encoding().isEmpty()) {

                // 이미지 파일명 생성
                String imageName = String.format("%s_%d_%s.png", baseFileName, element.id(), element.category());

                // Element content에서 description 추출
                String description = extractDescription(element);

                // Base64 디코딩하여 InputStream 생성
                byte[] imageBytes = decodeBase64Image(element.base64Encoding());

                try (InputStream inputStream = new ByteArrayInputStream(imageBytes)) {
                    // ImageService를 통해 저장
                    ImageEntity savedImage = imageService.saveImage(
                            inputStream,
                            imageName,
                            description,
                            sourceDocument
                    );

                    // API URL 생성 및 추가
                    String apiUrl = imageService.generateApiUrl(savedImage.getId());
                    apiUrls.add(apiUrl);
                    imageCount++;

                    log.info("이미지 저장: {} -> {} (id: {}, category: {})",
                            imageName, apiUrl, element.id(), element.category());
                }
            }
        }

        if (imageCount > 0) {
            log.info("총 {} 개의 이미지를 저장했습니다.", imageCount);
        } else {
            log.debug("저장할 이미지가 없습니다.");
        }

        return apiUrls;
    }

    /**
     * Element의 content에서 이미지 설명(description) 추출
     *
     * @param element 파싱된 Element
     * @return 이미지 설명 (없으면 빈 문자열)
     */
    private String extractDescription(UpstageParseResponse.Element element) {
        if (element.content() == null) {
            return "";
        }

        // markdown > text > html 순으로 description 추출 시도
        String description = element.content().markdown();
        if (description == null || description.isEmpty()) {
            description = element.content().text();
        }
        if (description == null || description.isEmpty()) {
            description = element.content().html();
        }

        return description != null ? description : "";
    }

    /**
     * 마크다운의 이미지 placeholder를 API URL로 교체
     *
     * @param markdown 원본 마크다운
     * @param apiUrls API URL 목록 (순서대로 교체)
     * @return 교체된 마크다운
     */
    private String replaceImagePlaceholders(String markdown, List<String> apiUrls) {
        if (apiUrls.isEmpty()) {
            return markdown;
        }

        String result = markdown;
        int[] index = {0};

        // ![...](/image/placeholder) 패턴을 찾아서 순차적으로 API URL로 교체
        Pattern pattern = Pattern.compile("(!\\[.*?\\])\\(/image/placeholder\\)");
        Matcher matcher = pattern.matcher(result);
        StringBuffer sb = new StringBuffer();

        while (matcher.find() && index[0] < apiUrls.size()) {
            String altText = matcher.group(1);
            String apiUrl = apiUrls.get(index[0]);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(altText + "(" + apiUrl + ")"));
            index[0]++;
        }
        matcher.appendTail(sb);

        result = sb.toString();

        log.info("마크다운 이미지 경로 교체 완료: {} 개의 placeholder를 API URL로 변경", index[0]);
        return result;
    }

    /**
     * Base64 인코딩된 이미지를 바이트 배열로 디코딩
     *
     * @param base64Data Base64 문자열 (data URL 형식 가능)
     * @return 디코딩된 바이트 배열
     * @throws IOException 디코딩 실패 시
     */
    private byte[] decodeBase64Image(String base64Data) throws IOException {
        try {
            // data URL 형식이면 접두사 제거 (예: "data:image/png;base64,...")
            String base64Image = base64Data;
            if (base64Data.startsWith("data:")) {
                int commaIndex = base64Data.indexOf(",");
                if (commaIndex != -1) {
                    base64Image = base64Data.substring(commaIndex + 1);
                }
            }

            return Base64.getDecoder().decode(base64Image);
        } catch (IllegalArgumentException e) {
            throw new IOException("Base64 이미지 디코딩 실패", e);
        }
    }
}
