# RAG 시스템 구축 작업 로그

**날짜**: 2026-01-06
**프로젝트**: rag-practice
**목표**: Upstage + OpenAI 하이브리드 RAG 시스템 구축

---

## 📋 작업 요약

Upstage Document Parser로 문서를 파싱하고, OpenAI로 임베딩하여 PgVector에 저장하는 하이브리드 RAG 시스템을 구축했습니다.

---

## 🔧 주요 작업 내용

### 1. 초기 문제: Embedding API 404 에러

**증상**:
```
org.springframework.ai.retry.NonTransientAiException: HTTP 404 - 404 page not found
```

**원인**:
- Spring AI의 OpenAI 클라이언트 사용
- Upstage API 엔드포인트 불일치
- Spring AI는 Upstage를 공식 지원하지 않음

**해결**:
- **Document 파싱**: Upstage Document Parser (직접 구현)
- **Embedding & Chat**: OpenAI API 사용
- **Vector Store**: PgVector

---

### 2. API 키 혼용 문제

**증상**:
```
401 Unauthorized: invalid_api_key (Upstage)
```

**원인**:
- `UpstageDocumentService`가 `${spring.ai.openai.api-key}` 사용
- Upstage API 호출에 OpenAI 키 사용

**해결**:

**application.yaml**:
```yaml
spring:
  ai:
    openai:
      api-key: ${OPENAI_API_KEY}

upstage:
  api-key: ${UPSTAGE_API_KEY}
```

**UpstageDocumentService.java**:
```java
@Value("${upstage.api-key}")
private String apiKey;
```

---

### 3. PgVector 스키마 문제

**증상**:
```
ERROR: column "id" is of type bigint but expression is of type uuid
```

**원인**:
- Spring AI PgVectorStore는 UUID 타입 ID 사용
- 기존 테이블이 bigint로 생성됨

**해결**:
```sql
DROP TABLE IF EXISTS documents;

CREATE TABLE documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    content TEXT,
    metadata JSON,
    embedding vector(1536)
);

CREATE INDEX ON documents USING hnsw (embedding vector_cosine_ops);
```

---

### 4. 이미지 처리 문제

**증상**:
- 벡터 DB에 `/image/placeholder` 그대로 저장됨
- 이미지 파일 저장 안됨

**원인**:
- `/ingest` 엔드포인트에서 이미지 저장 로직 누락
- 마크다운 경로 수정 안됨

**해결**:

**UpstageExampleBusiness.java**:
```java
public record ParseResult(String filePath, String processedMarkdown) {}

public ParseResult parseAndSaveWithImages(MultipartFile file) {
    // 1. Upstage 파싱
    // 2. 이미지 base64 → 파일 저장
    // 3. /image/placeholder → ./images/xxx.png 교체
    // 4. 마크다운 파일 저장
    return new ParseResult(filePath, processedMarkdown);
}
```

**UpstageController.java**:
```java
@PostMapping("/ingest")
public ResponseEntity<String> ingest(@RequestParam("file") MultipartFile file) {
    var parseResult = upstageExampleBusiness.parseAndSaveWithImages(file);

    Document document = new Document(
        parseResult.processedMarkdown(),  // 경로 수정된 마크다운
        Map.of("source", file.getOriginalFilename())
    );

    vectorStore.add(List.of(document));
    return ResponseEntity.ok("저장 완료");
}
```

---

## 🎯 최종 아키텍처

```
PDF 업로드
  ↓
1. Upstage Document Parser
   - 텍스트 + 이미지(base64) 추출
  ↓
2. 이미지 파일 저장
   - output-markdown/images/*.png
  ↓
3. 마크다운 경로 수정
   - /image/placeholder → ./images/xxx.png
  ↓
4. OpenAI 텍스트 임베딩
   - text-embedding-3-small (1536차원)
  ↓
5. PgVector 저장
   - UUID ID, content, metadata, embedding
```

---

## 📝 핵심 학습 내용

### 벡터 임베딩과 이미지

**Q: 이미지도 임베딩되나요?**
- A: 아니요. `text-embedding-3-small`은 텍스트 전용 모델입니다.

**이미지 처리 방법**:
1. **멀티모달 임베딩** (CLIP 등) - 이미지+텍스트 동시 임베딩
2. **Vision API** - 이미지 → 텍스트 설명 → 임베딩
3. **파일 저장** (현재 방식) - 이미지 파일 저장 + 경로만 메타데이터

### Spring AI 제약사항

- **공식 지원**: OpenAI, Anthropic, Google, Amazon 등
- **미지원**: Upstage, 기타 커스텀 모델
- **해결**: 직접 RestClient 구현 또는 커스텀 EmbeddingModel

---

## 📂 파일 구조

```
rag-practice/
├── src/main/
│   ├── java/.../upstage/
│   │   ├── controller/UpstageController.java       # API 엔드포인트
│   │   ├── service/UpstageDocumentService.java     # Upstage API 호출
│   │   └── business/UpstageExampleBusiness.java    # 이미지 처리 로직
│   └── resources/
│       └── application.yaml                         # API 키 설정
├── output-markdown/                                 # 마크다운 저장
│   ├── *.md
│   └── images/                                      # 이미지 저장
└── .env                                             # 환경 변수
```

---

## 🚀 테스트 방법

```bash
# 문서 파싱 + 벡터 저장
curl -X POST http://localhost:8080/api/upstage/ingest \
  -F "file=@split_2.pdf"

# 데이터 확인
SELECT id, LEFT(content, 100), metadata
FROM documents
ORDER BY id DESC
LIMIT 5;
```

---

## 💡 향후 개선 사항

1. **이미지 임베딩**: Vision API로 이미지 설명 생성 후 임베딩
2. **청킹 전략**: 긴 문서를 적절한 크기로 분할
3. **메타데이터 강화**: 페이지 번호, 섹션 정보 등 추가
4. **이미지 서빙**: Static 리소스 서버 또는 S3 연동
5. **검색 API**: 유사도 검색 엔드포인트 구현

---

## 🔑 환경 변수

```bash
# .env
UPSTAGE_API_KEY=up_xxxxx
OPENAI_API_KEY=sk-proj-xxxxx
```

---

## ✅ 완료 체크리스트

- [x] Upstage Document Parser 구현
- [x] OpenAI Embedding 연동
- [x] PgVector 스키마 설정
- [x] 이미지 파일 저장
- [x] 마크다운 경로 수정
- [x] 벡터 DB 저장
- [x] 의미 기반 청킹 구현 ⭐ (2026-01-06)
- [x] 이미지 서빙 설정 ⭐ (2026-01-06)
- [ ] 검색 API 구현

---

## 📌 후속 작업

**2026-01-06 오후**: 의미 기반 청킹 시스템 구축 완료
- 상세 내용: [2026-01-06_semantic-chunking-implementation.md](./2026-01-06_semantic-chunking-implementation.md)
- 주요 성과:
  - Markdown 헤더 기반 청킹
  - 9개 필드 메타데이터 시스템
  - 문장 경계 보존
  - 이미지 HTTP 서빙

---

**작성자**: Claude Code
**작업 시간**: 약 2시간