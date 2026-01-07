package com.example.rag_practice.domain.upstage.controller;

import com.example.rag_practice.domain.upstage.business.UpstageExampleBusiness;
import com.example.rag_practice.domain.upstage.service.SemanticChunkingService;
import com.example.rag_practice.domain.upstage.service.UpstageDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/upstage")
@RequiredArgsConstructor
@Slf4j
public class UpstageController {
    private final UpstageDocumentService upstageService;
    private final UpstageExampleBusiness upstageExampleBusiness;
    private final SemanticChunkingService chunkingService; // [NEW] 청킹 서비스
    private final VectorStore vectorStore; // pgvector 자동 주입

    @Autowired
    private JdbcTemplate jdbcTemplate; // DB 클리어용

    @PostMapping("/ingest")
    public ResponseEntity<String> ingest(@RequestParam("file") MultipartFile file) throws IOException {
        // 1. Upstage 파싱 (변경 없음)
        var parseResult = upstageExampleBusiness.parseAndSaveWithImages(file);

        // 2. [NEW] 의미 기반 청킹
        List<Document> chunks = chunkingService.chunkMarkdown(
                parseResult.processedMarkdown(),
                file.getOriginalFilename(),
                parseResult.filePath()
        );

        // 3. 모든 청크를 벡터 DB에 저장
        vectorStore.add(chunks);

        return ResponseEntity.ok(String.format(
                "문서 파싱 및 청킹 완료\n" +
                "파일: %s\n" +
                "마크다운: %s\n" +
                "청크 수: %d\n" +
                "이미지: ./images/ 폴더에 저장됨",
                file.getOriginalFilename(),
                parseResult.filePath(),
                chunks.size()
        ));
    }

    @PostMapping("/test")
    public ResponseEntity<String> parseToFile(@RequestParam("file") MultipartFile file) {
        try {
            var parseResult = upstageExampleBusiness.parseAndSaveWithImages(file);
            return ResponseEntity.ok("마크다운 및 이미지 파일 저장 성공!\n" +
                                     "경로: " + parseResult.filePath() + "\n" +
                                     "이미지: ./images/ 폴더");
        } catch (IOException e) {
            return ResponseEntity.internalServerError().body("파일 저장 중 에러 발생: " + e.getMessage());
        }
    }

    @PostMapping("/test-raw")
    public ResponseEntity<String> testRawResponse(@RequestParam("file") MultipartFile file) {
        String rawJson = upstageService.parseFileRawJson(file);
        return ResponseEntity.ok("원본 JSON 응답을 로그에서 확인하세요. 응답 길이: " + rawJson.length() + " chars");
    }

    /**
     * [NEW] 벡터 DB 초기화
     */
    @PostMapping("/clear-vector-store")
    public ResponseEntity<String> clearVectorStore() {
        int deleted = jdbcTemplate.update("DELETE FROM documents");
        log.info("벡터 DB 초기화: {} 개 레코드 삭제", deleted);
        return ResponseEntity.ok("벡터 DB 초기화 완료: " + deleted + "개 삭제");
    }

    /**
     * [NEW] 기존 마크다운 문서 재처리 (청킹 적용)
     */
    @PostMapping("/reingest-all")
    public ResponseEntity<String> reingestAll() throws IOException {
        log.info("기존 문서 재처리 시작");

        Path markdownDir = Paths.get("output-markdown");
        if (!Files.exists(markdownDir)) {
            return ResponseEntity.badRequest().body("output-markdown 디렉토리를 찾을 수 없습니다");
        }

        // .md 파일만 필터링
        List<Path> markdownFiles = Files.list(markdownDir)
                .filter(path -> path.toString().endsWith(".md"))
                .toList();

        if (markdownFiles.isEmpty()) {
            return ResponseEntity.ok("재처리할 파일이 없습니다");
        }

        int totalChunks = 0;
        for (Path mdPath : markdownFiles) {
            String markdown = Files.readString(mdPath);
            String filename = mdPath.getFileName().toString();

            // 청킹 수행
            List<Document> chunks = chunkingService.chunkMarkdown(
                    markdown,
                    filename,
                    mdPath.toString()
            );

            // 벡터 DB 저장
            vectorStore.add(chunks);
            totalChunks += chunks.size();

            log.info("재처리 완료: {} ({} 청크)", filename, chunks.size());
        }

        return ResponseEntity.ok(String.format(
                "재처리 완료\n파일 수: %d\n총 청크 수: %d",
                markdownFiles.size(),
                totalChunks
        ));
    }

    /**
     * [NEW] 최신 마크다운 문서 1개만 재처리
     */
    @PostMapping("/reingest-latest")
    public ResponseEntity<String> reingestLatest() throws IOException {
        log.info("최신 문서 재처리 시작");

        Path markdownDir = Paths.get("output-markdown");
        if (!Files.exists(markdownDir)) {
            return ResponseEntity.badRequest().body("output-markdown 디렉토리를 찾을 수 없습니다");
        }

        // .md 파일 중 가장 최근 파일 찾기
        Path latestFile = Files.list(markdownDir)
                .filter(path -> path.toString().endsWith(".md"))
                .max((p1, p2) -> {
                    try {
                        return Files.getLastModifiedTime(p1).compareTo(Files.getLastModifiedTime(p2));
                    } catch (IOException e) {
                        return 0;
                    }
                })
                .orElse(null);

        if (latestFile == null) {
            return ResponseEntity.ok("재처리할 파일이 없습니다");
        }

        String markdown = Files.readString(latestFile);
        String filename = latestFile.getFileName().toString();

        // 청킹 수행
        List<Document> chunks = chunkingService.chunkMarkdown(
                markdown,
                filename,
                latestFile.toString()
        );

        // 벡터 DB 저장
        vectorStore.add(chunks);

        log.info("재처리 완료: {} ({} 청크)", filename, chunks.size());

        return ResponseEntity.ok(String.format(
                "최신 문서 재처리 완료\n파일: %s\n청크 수: %d",
                filename,
                chunks.size()
        ));
    }

    /**
     * [NEW] DB 청크 검증
     */
    @PostMapping("/verify-chunks")
    public ResponseEntity<String> verifyChunks() {
        // 총 청크 수 확인
        Integer totalCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM documents", Integer.class);

        // 샘플 메타데이터 확인 (처음 3개)
        List<Map<String, Object>> samples = jdbcTemplate.queryForList(
                "SELECT id, metadata FROM documents LIMIT 3"
        );

        StringBuilder result = new StringBuilder();
        result.append("=== 벡터 DB 검증 결과 ===\n\n");
        result.append(String.format("총 청크 수: %d\n\n", totalCount));
        result.append("샘플 메타데이터 (처음 3개):\n");

        for (int i = 0; i < samples.size(); i++) {
            Map<String, Object> row = samples.get(i);
            result.append(String.format("\n[청크 %d]\n", i + 1));
            result.append(String.format("ID: %s\n", row.get("id")));
            result.append(String.format("메타데이터: %s\n", row.get("metadata")));
        }

        log.info("DB 검증 완료: {} 개 청크", totalCount);
        return ResponseEntity.ok(result.toString());
    }
}
