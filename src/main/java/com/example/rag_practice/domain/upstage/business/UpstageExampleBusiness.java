package com.example.rag_practice.domain.upstage.business;

import com.example.rag_practice.domain.upstage.dto.UpstageParseResponse;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Slf4j
public class UpstageExampleBusiness {

    private final UpstageDocumentService documentService;
    private final Path rootLocation = Paths.get("output-markdown");
    private final Path imagesLocation = Paths.get("output-markdown/images");

    public UpstageExampleBusiness(UpstageDocumentService documentService) throws IOException {
        this.documentService = documentService;
        // 초기화: 저장할 폴더가 없으면 생성
        Files.createDirectories(rootLocation);
        Files.createDirectories(imagesLocation);
    }

    /**
     * 파싱 결과 (파일 경로 + 처리된 마크다운)
     */
    public record ParseResult(String filePath, String processedMarkdown) {}

    public ParseResult parseAndSaveWithImages(MultipartFile file) throws IOException {
        log.info("Business Layer: 문서 파싱 및 저장 시작: {}", file.getOriginalFilename());

        // 1. DocumentService를 통해 파싱 수행
        UpstageParseResponse response = documentService.parseFile(file);

        if (response == null || response.content() == null) {
            throw new RuntimeException("파싱된 내용이 없습니다.");
        }

        // 페이지별 elements 개수 확인
        if (response.elements() != null) {
            Map<Integer, Long> elementsByPage = response.elements().stream()
                .collect(java.util.stream.Collectors.groupingBy(
                    UpstageParseResponse.Element::page,
                    java.util.stream.Collectors.counting()
                ));
        }

        // 2. 마크다운 내용 추출
        String markdownContent = response.content().markdown();

        // 마크다운이 비어있으면 HTML 또는 텍스트 사용
        if (markdownContent == null || markdownContent.isEmpty()) {
            log.warn("마크다운이 비어있어 HTML을 사용합니다.");
            markdownContent = response.content().html();
        }

        // 3. Elements의 이미지 저장 및 경로 매핑 수집
        String timestamp = String.valueOf(System.currentTimeMillis());
        String baseFileName = file.getOriginalFilename() + "_" + timestamp;
        Map<Integer, String> imagePathMap = new HashMap<>();

        if (response.elements() != null && !response.elements().isEmpty()) {
            imagePathMap = saveElementImagesAndGetPaths(response, baseFileName);
        }

        // 4. 마크다운의 placeholder를 실제 이미지 경로로 교체
        String processedMarkdown = replaceImagePlaceholders(markdownContent, imagePathMap);

        // 5. 마크다운 파일 저장
        String markdownFileName = baseFileName + ".md";
        Path markdownFilePath = rootLocation.resolve(markdownFileName);

        Files.writeString(markdownFilePath, processedMarkdown);
        log.info("마크다운 파일 저장 완료: {}", markdownFilePath.toAbsolutePath());

        return new ParseResult(markdownFilePath.toString(), processedMarkdown);
    }

    /**
     * Elements의 이미지를 저장하고 element id -> 이미지 경로 매핑을 반환
     */
    private Map<Integer, String> saveElementImagesAndGetPaths(UpstageParseResponse response, String baseFileName) throws IOException {
        Map<Integer, String> imagePathMap = new HashMap<>();
        int imageCount = 0;

        for (UpstageParseResponse.Element element : response.elements()) {
            // figure 또는 table 등 이미지가 포함된 element 처리
            if (("figure".equals(element.category()))
                && element.base64Encoding() != null && !element.base64Encoding().isEmpty()) {

                // 이미지 파일명 생성 (상대 경로)
                String imageName = String.format("%s_%d_%s.png", baseFileName, element.id(), element.category());
                Path imagePath = imagesLocation.resolve(imageName);

                // Base64 디코딩 및 파일 저장
                saveBase64Image(element.base64Encoding(), imagePath);
                imageCount++;

                // 마크다운에서 사용할 상대 경로 저장
                String relativeImagePath = "./images/" + imageName;
                imagePathMap.put(element.id(), relativeImagePath);

                log.info("이미지 저장: {} (id: {}, category: {})",
                    imageName, element.id(), element.category());
            }
        }

        if (imageCount > 0) {
            log.info("총 {} 개의 이미지를 저장했습니다.", imageCount);
        } else {
            log.debug("저장할 이미지가 없습니다.");
        }

        return imagePathMap;
    }

    /**
     * 마크다운의 이미지 placeholder를 실제 이미지 경로로 교체
     */
    private String replaceImagePlaceholders(String markdown, Map<Integer, String> imagePathMap) {
        if (imagePathMap.isEmpty()) {
            return markdown;
        }

        // HTML img 태그에서 id 추출하여 경로 교체
        // 예: <img alt="" data-coord="..." id="13" /> 같은 형태를 찾아서 처리
        String result = markdown;

        // 마크다운의 ![image](/image/placeholder) 형태를 찾아서 교체
        // 하지만 id 정보가 없으므로, HTML을 파싱하거나 순서대로 교체해야 함

        // 간단한 접근: /image/placeholder를 순차적으로 실제 경로로 교체
        List<String> imagePaths = new ArrayList<>(imagePathMap.values());
        log.info("경로 교체 values: {}", imagePaths);
        int[] index = {0};

        Pattern pattern = Pattern.compile("(!\\[.*?\\])\\(/image/placeholder\\)");
        Matcher matcher = pattern.matcher(result);
        StringBuffer sb = new StringBuffer();

        while (matcher.find() && index[0] < imagePaths.size()) {
            String altText = matcher.group(1);
            String imagePath = imagePaths.get(index[0]);
            matcher.appendReplacement(sb, altText + "(" + imagePath + ")");
            index[0]++;
        }
        matcher.appendTail(sb);

        result = sb.toString();

        log.info("마크다운 이미지 경로 교체 완료: {} 개의 placeholder를 실제 경로로 변경", index[0]);
        return result;
    }

    private void saveBase64Image(String base64Data, Path imagePath) throws IOException {
        try {
            // Base64 디코딩 (data URL 형식이면 접두사 제거)
            String base64Image = base64Data;
            if (base64Data.startsWith("data:")) {
                // "data:image/png;base64," 형태의 접두사 제거
                int commaIndex = base64Data.indexOf(",");
                if (commaIndex != -1) {
                    base64Image = base64Data.substring(commaIndex + 1);
                }
            }

            // Base64 디코딩
            byte[] imageBytes = Base64.getDecoder().decode(base64Image);

            // 파일로 저장
            Files.write(imagePath, imageBytes);
            log.debug("이미지 파일 저장 완료: {}", imagePath.toAbsolutePath());
        } catch (IllegalArgumentException e) {
            log.error("Base64 디코딩 실패: {}", imagePath.getFileName(), e);
            throw new IOException("이미지 디코딩 실패", e);
        }
    }
}
