package com.example.rag_practice.domain.upstage.service;

import com.example.rag_practice.domain.upstage.dto.ChunkMetadata;
import com.example.rag_practice.domain.upstage.dto.MarkdownChunk;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingRegistry;
import com.knuddels.jtokkit.api.EncodingType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 의미 기반 마크다운 청킹 서비스
 * - Markdown 헤더 기준으로 섹션 분리
 * - 500-1000 토큰 크기로 청크 생성
 * - 150 토큰 오버랩 유지
 * - 문장 경계 검증
 */
@Service
@Slf4j
public class SemanticChunkingService {

    // 청킹 설정 상수
    private static final int TARGET_CHUNK_TOKENS = 750;  // 목표 크기
    private static final int MIN_CHUNK_TOKENS = 500;
    private static final int MAX_CHUNK_TOKENS = 1000;
    private static final int OVERLAP_TOKENS = 150;

    // 정규식 패턴
    private static final Pattern HEADER_PATTERN = Pattern.compile("^(#{1,6})\\s+(.+)$", Pattern.MULTILINE);
    private static final Pattern IMAGE_PATTERN = Pattern.compile("!\\[.*?\\]\\(.*?\\)");
    private static final Pattern SENTENCE_END_PATTERN = Pattern.compile("[.!?。!?]");

    private final Encoding tokenizer;

    public SemanticChunkingService() {
        EncodingRegistry registry = Encodings.newDefaultEncodingRegistry();
        this.tokenizer = registry.getEncoding(EncodingType.CL100K_BASE);
    }

    /**
     * 메인 진입점: 마크다운을 의미 기반 청크로 분할
     */
    public List<Document> chunkMarkdown(String markdown, String sourceDocument, String savedPath) {
        log.info("마크다운 청킹 시작: {}", sourceDocument);

        // 1. 헤더 기준으로 섹션 파싱
        List<MarkdownSection> sections = parseMarkdownSections(markdown);
        log.info("섹션 파싱 완료: {} 개", sections.size());

        // 2. 섹션을 청크로 분할 (오버랩 포함)
        List<MarkdownChunk> chunks = createChunks(sections, sourceDocument, savedPath);
        log.info("청크 생성 완료: {} 개", chunks.size());

        // 3. 문장 경계 검증
        List<MarkdownChunk> validatedChunks = validateChunks(chunks);
        log.info("청크 검증 완료: {} 개", validatedChunks.size());

        // 4. Spring AI Document로 변환
        List<Document> documents = convertToDocuments(validatedChunks);
        log.info("Document 변환 완료: {} 개", documents.size());

        return documents;
    }

    /**
     * 1. Markdown을 헤더 기준으로 섹션 분리
     */
    private List<MarkdownSection> parseMarkdownSections(String markdown) {
        List<MarkdownSection> sections = new ArrayList<>();
        Matcher matcher = HEADER_PATTERN.matcher(markdown);

        List<HeaderPosition> headers = new ArrayList<>();
        while (matcher.find()) {
            int level = matcher.group(1).length(); // # 개수
            String title = matcher.group(2).trim();
            int start = matcher.start();
            headers.add(new HeaderPosition(level, title, start));
        }

        // 헤더가 없으면 전체를 하나의 섹션으로
        if (headers.isEmpty()) {
            sections.add(new MarkdownSection(0, "Document", markdown, 0));
            return sections;
        }

        // 헤더 사이의 내용을 섹션으로 분리
        for (int i = 0; i < headers.size(); i++) {
            HeaderPosition current = headers.get(i);
            int contentStart = current.position;
            int contentEnd = (i + 1 < headers.size()) ? headers.get(i + 1).position : markdown.length();

            String sectionContent = markdown.substring(contentStart, contentEnd).trim();
            sections.add(new MarkdownSection(current.level, current.title, sectionContent, i));
        }

        return sections;
    }

    /**
     * 2. 섹션을 적정 크기 청크로 분할 (오버랩 포함)
     */
    private List<MarkdownChunk> createChunks(List<MarkdownSection> sections, String sourceDocument, String savedPath) {
        List<MarkdownChunk> chunks = new ArrayList<>();
        int globalChunkIndex = 0;

        for (MarkdownSection section : sections) {
            int estimatedTokens = estimateTokens(section.content);

            // 섹션이 크기 내에 들어오면 그대로 사용
            if (estimatedTokens <= MAX_CHUNK_TOKENS) {
                chunks.add(createChunk(section.content, section, globalChunkIndex++, sourceDocument, savedPath));
            } else {
                // 큰 섹션은 오버랩과 함께 분할
                List<String> splitContent = splitWithOverlap(section.content);
                for (String content : splitContent) {
                    chunks.add(createChunk(content, section, globalChunkIndex++, sourceDocument, savedPath));
                }
            }
        }

        // total_chunks 업데이트
        int totalChunks = chunks.size();
        chunks = chunks.stream()
                .map(chunk -> new MarkdownChunk(
                        chunk.content(),
                        new ChunkMetadata(
                                chunk.metadata().sourceDocument(),
                                chunk.metadata().savedPath(),
                                chunk.metadata().chunkIndex(),
                                totalChunks,  // 업데이트
                                chunk.metadata().sectionTitle(),
                                chunk.metadata().sectionLevel(),
                                chunk.metadata().hasImages(),
                                chunk.metadata().tokenCount(),
                                chunk.metadata().language()
                        )
                ))
                .toList();

        return chunks;
    }

    /**
     * 3. 큰 섹션을 오버랩과 함께 분할
     */
    private List<String> splitWithOverlap(String content) {
        List<String> chunks = new ArrayList<>();

        // 단락 단위로 분할 (double newline)
        String[] paragraphs = content.split("\n\n+");

        StringBuilder currentChunk = new StringBuilder();
        List<String> overlapBuffer = new ArrayList<>();

        for (String paragraph : paragraphs) {
            String trimmedPara = paragraph.trim();
            if (trimmedPara.isEmpty()) continue;

            int currentTokens = estimateTokens(currentChunk.toString());
            int paraTokens = estimateTokens(trimmedPara);

            // 현재 청크가 최대 크기 초과 시 저장
            if (currentTokens + paraTokens > MAX_CHUNK_TOKENS && currentTokens > MIN_CHUNK_TOKENS) {
                chunks.add(currentChunk.toString().trim());

                // 오버랩으로 새 청크 시작
                currentChunk = new StringBuilder();
                for (String overlapPara : overlapBuffer) {
                    currentChunk.append(overlapPara).append("\n\n");
                }
                overlapBuffer.clear();
            }

            currentChunk.append(trimmedPara).append("\n\n");

            // 오버랩 버퍼 관리
            overlapBuffer.add(trimmedPara);
            if (estimateTokens(String.join("\n\n", overlapBuffer)) > OVERLAP_TOKENS) {
                overlapBuffer.remove(0);  // 가장 오래된 단락 제거
            }
        }

        // 마지막 청크 추가
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }

        return chunks;
    }

    /**
     * 4. 문장 경계 검증 (문장 중간에서 잘리지 않도록)
     */
    private List<MarkdownChunk> validateChunks(List<MarkdownChunk> chunks) {
        List<MarkdownChunk> validated = new ArrayList<>();

        for (MarkdownChunk chunk : chunks) {
            String content = chunk.content().trim();

            // 문장 경계로 끝나는지 확인
            if (content.length() > 0 && !endsWithSentenceBoundary(content)) {
                // 마지막 문장 경계 찾기
                int lastBoundary = findLastSentenceBoundary(content);
                if (lastBoundary > content.length() / 2) {
                    // 경계가 후반부에 있으면 그곳에서 자름
                    content = content.substring(0, lastBoundary + 1).trim();
                    log.debug("청크 {} 문장 경계로 조정됨", chunk.metadata().chunkIndex());
                }
            }

            validated.add(new MarkdownChunk(content, chunk.metadata()));
        }

        return validated;
    }

    /**
     * 청크 생성 헬퍼
     */
    private MarkdownChunk createChunk(String content, MarkdownSection section, int chunkIndex, String sourceDocument, String savedPath) {
        boolean hasImages = IMAGE_PATTERN.matcher(content).find();
        int tokenCount = estimateTokens(content);
        String language = detectLanguage(content);

        ChunkMetadata metadata = new ChunkMetadata(
                sourceDocument,
                savedPath,
                chunkIndex,
                0,  // total_chunks는 나중에 업데이트
                section.title,
                section.level,
                hasImages,
                tokenCount,
                language
        );

        return new MarkdownChunk(content, metadata);
    }

    /**
     * 문장 종결 문자로 끝나는지 확인
     */
    private boolean endsWithSentenceBoundary(String text) {
        if (text.isEmpty()) return true;
        char lastChar = text.charAt(text.length() - 1);
        return lastChar == '.' || lastChar == '!' || lastChar == '?' ||
                lastChar == '。' || lastChar == '!' || lastChar == '?';
    }

    /**
     * 마지막 문장 경계 위치 찾기
     */
    private int findLastSentenceBoundary(String text) {
        Matcher matcher = SENTENCE_END_PATTERN.matcher(text);

        int lastBoundary = -1;
        while (matcher.find()) {
            lastBoundary = matcher.end() - 1;
        }

        return lastBoundary;
    }

    /**
     * Spring AI Document로 변환
     */
    private List<Document> convertToDocuments(List<MarkdownChunk> chunks) {
        return chunks.stream()
                .map(chunk -> new Document(
                        chunk.content(),
                        chunk.metadata().toMetadataMap()
                ))
                .toList();
    }

    /**
     * jtokkit으로 정확한 토큰 수 계산
     */
    private int estimateTokens(String text) {
        if (text == null || text.isEmpty()) return 0;
        return tokenizer.countTokens(text);
    }

    /**
     * 언어 감지 (한글/영어)
     */
    private String detectLanguage(String content) {
        if (content == null || content.isEmpty()) return "unknown";

        long koreanChars = content.chars()
                .filter(ch -> ch >= 0xAC00 && ch <= 0xD7AF)  // 한글 음절 범위
                .count();

        long totalChars = content.length();
        return (koreanChars > totalChars * 0.3) ? "ko" : "en";
    }

    // 내부 헬퍼 레코드
    private record MarkdownSection(int level, String title, String content, int index) {}
    private record HeaderPosition(int level, String title, int position) {}
}
