package com.example.rag_practice.domain.search.service;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * RAG 프롬프트 빌더
 * <p>
 * 검색된 문서와 사용자 쿼리를 기반으로 LLM 프롬프트를 생성합니다.
 */
@Component
public class PromptBuilder {

    private static final int MAX_CONTEXT_LENGTH = 12000;
    private static final String SYSTEM_PROMPT = """
        당신은 제공된 컨텍스트를 기반으로 질문에 답변하는 AI 어시스턴트입니다.

        ## 지침
        - 반드시 한국어로 답변하세요.
        - 제공된 컨텍스트 정보만을 기반으로 답변하세요.
        - 컨텍스트에 없는 정보는 추측하지 마세요.
        - 답변에 출처를 명시하면 좋습니다 (예: "[문서명]에 따르면...").
        - 컨텍스트에서 답을 찾을 수 없으면 "제공된 문서에서 해당 정보를 찾을 수 없습니다."라고 답하세요.

        """;

    /**
     * RAG 프롬프트 생성
     *
     * @param query     사용자 질문
     * @param documents 검색된 문서 목록
     * @return LLM에 전달할 프롬프트
     * @throws IllegalArgumentException query 또는 documents가 null인 경우
     */
    public String buildRAGPrompt(String query, List<Document> documents) {
        if (query == null) {
            throw new IllegalArgumentException("query는 null일 수 없습니다.");
        }
        if (documents == null) {
            throw new IllegalArgumentException("documents는 null일 수 없습니다.");
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append(SYSTEM_PROMPT);

        // 컨텍스트 섹션 추가
        prompt.append("## Context\n\n");

        if (documents.isEmpty()) {
            prompt.append("(검색된 문서가 없습니다.)\n\n");
        } else {
            String context = buildContext(documents);
            prompt.append(context);
            prompt.append("\n\n");
        }

        // 질문 섹션 추가
        prompt.append("## 질문\n");
        prompt.append(query);
        prompt.append("\n\n");
        prompt.append("## 답변\n");

        return prompt.toString();
    }

    /**
     * 문서 목록에서 컨텍스트 문자열 생성
     *
     * @param documents 문서 목록
     * @return 포맷된 컨텍스트 문자열 (토큰 제한 적용)
     */
    private String buildContext(List<Document> documents) {
        StringBuilder context = new StringBuilder();
        int currentLength = 0;

        for (int i = 0; i < documents.size(); i++) {
            Document doc = documents.get(i);
            String docEntry = formatDocumentEntry(doc, i + 1);

            // 토큰 제한 확인
            if (currentLength + docEntry.length() > MAX_CONTEXT_LENGTH) {
                // 남은 공간만큼만 추가
                int remaining = MAX_CONTEXT_LENGTH - currentLength;
                if (remaining > 100) { // 최소 100자는 추가
                    context.append(docEntry, 0, Math.min(remaining - 3, docEntry.length()));
                    context.append("...");
                }
                break;
            }

            context.append(docEntry);
            currentLength += docEntry.length();
        }

        return context.toString();
    }

    /**
     * 단일 문서를 포맷된 문자열로 변환
     *
     * @param document 문서
     * @param index    문서 번호 (1부터 시작)
     * @return 포맷된 문서 문자열
     */
    private String formatDocumentEntry(Document document, int index) {
        Map<String, Object> metadata = document.getMetadata();
        String source = getMetadataValue(metadata, "source", "알 수 없음");
        String sectionTitle = getMetadataValue(metadata, "section_title", "");

        StringBuilder entry = new StringBuilder();
        entry.append("### [").append(index).append("] ");
        entry.append(source);
        if (!sectionTitle.isEmpty()) {
            entry.append(" - ").append(sectionTitle);
        }
        entry.append("\n");
        entry.append(document.getText());
        entry.append("\n\n");

        return entry.toString();
    }

    /**
     * 메타데이터에서 값 추출
     */
    private String getMetadataValue(Map<String, Object> metadata, String key, String defaultValue) {
        if (metadata == null || !metadata.containsKey(key)) {
            return defaultValue;
        }
        Object value = metadata.get(key);
        return value != null ? value.toString() : defaultValue;
    }
}
