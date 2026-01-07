# Upstage Document Parsing API 사용 가이드

## 개요

Upstage Document Parsing API는 PDF 및 이미지 문서를 마크다운, HTML, 텍스트 형식으로 변환하는 AI 기반 문서 파싱 서비스입니다.

**API 레퍼런스**: https://console.upstage.ai/api/document-digitization/document-parsing

---

## 현재 프로젝트 설정

### API 엔드포인트
```
POST https://api.upstage.ai/v1/document-ai/document-parse
```

### 사용 중인 파라미터

| 파라미터 | 값 | 설명 |
|---------|-----|------|
| `model` | `document-parse-nightly` | 최신 기능이 포함된 nightly 모델 사용 |
| `mode` | `enhanced` | 복잡한 표, 차트, 이미지 처리에 최적화된 모드 |
| `ocr` | `auto` | 스캔된 문서나 이미지 PDF 자동 감지 및 OCR 적용 |
| `output_formats` | `["markdown", "html", "text"]` | 세 가지 형식으로 모두 출력 |
| `base64_encoding` | `["figure"]` | 이미지를 base64로 인코딩하여 반환 |

---

## 주요 파라미터 상세 설명

### 1. Model

- **`document-parse`**: 안정화된 기본 모델
- **`document-parse-nightly`**: 최신 기능 및 개선사항이 포함된 모델 (현재 사용 중)

### 2. Mode

- **`standard`**: 기본 모드, 일반적인 문서 처리
- **`enhanced`**: 복잡한 표, 차트, 이미지가 포함된 문서에 최적화 (현재 사용 중)

### 3. OCR

- **`force`**: 모든 문서에 OCR 강제 적용
- **`auto`**: 필요 시 자동으로 OCR 적용 (현재 사용 중)

### 4. Output Formats

- **`markdown`**: 마크다운 형식 (.md)
- **`html`**: HTML 형식
- **`text`**: 순수 텍스트 형식

### 5. Base64 Encoding

- **`["figure"]`**: 이미지(figure)를 base64로 인코딩하여 반환
- **`["table"]`**: 표를 이미지로 변환하여 base64 인코딩
- **`["figure", "table"]`**: 이미지와 표 모두 base64 인코딩

---

## 구현 내용

### 1. DTO 구조 (`UpstageParseResponse.java`)

```java
public record UpstageParseResponse(
    String api,           // API 버전
    ContentData content,  // 파싱된 콘텐츠 (markdown, html, text)
    List<Element> elements, // 페이지별 요소 (이미지, 표 등)
    String model,         // 사용된 모델명
    Boolean ocr,          // OCR 사용 여부
    Usage usage          // 사용량 정보 (페이지 수 등)
) {
    public record ContentData(String markdown, String html, String text) {}

    public record Element(
        String category,           // 요소 타입 (figure, table 등)
        ContentData content,       // 요소의 콘텐츠
        List<Coordinate> coordinates, // 좌표 정보
        Integer id,                // 요소 ID
        Integer page,              // 페이지 번호
        String base64Encoding      // base64로 인코딩된 이미지
    ) {}

    public record Coordinate(Double x, Double y) {}

    public record Usage(
        Integer pages,           // 전체 페이지 수
        List<Integer> standard   // 처리된 페이지 번호 리스트
    ) {}
}
```

### 2. API 호출 코드 (`UpstageDocumentService.java`)

```java
public UpstageParseResponse parseFile(MultipartFile file) {
    // Multipart 요청 구성
    MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
    body.add("document", file.getResource());
    body.add("model", "document-parse-nightly");
    body.add("mode", "enhanced");
    body.add("ocr", "auto");
    body.add("output_formats", "[\"markdown\", \"html\", \"text\"]");
    body.add("base64_encoding", "[\"figure\"]");

    // API 호출
    UpstageParseResponse response = restClient.post()
        .uri("/document-parse")
        .header("Authorization", "Bearer " + apiKey)
        .contentType(MediaType.MULTIPART_FORM_DATA)
        .body(body)
        .retrieve()
        .body(UpstageParseResponse.class);

    return response;
}
```

### 3. 이미지 추출 및 경로 치환 (`UpstageExampleBusiness.java`)

**처리 흐름**:
1. API 응답에서 `elements` 리스트 순회
2. `category == "figure"`이고 `base64Encoding`이 있는 요소 추출
3. Base64 디코딩 후 `output-markdown/images/` 폴더에 PNG 파일로 저장
4. 마크다운의 `![image](/image/placeholder)` 패턴을 실제 경로로 치환

```java
private String replaceImagePlaceholders(String markdown, Map<Integer, String> imagePathMap) {
    Pattern pattern = Pattern.compile("(!\\[.*?\\])\\(/image/placeholder\\)");
    Matcher matcher = pattern.matcher(markdown);

    // 순차적으로 placeholder를 실제 이미지 경로로 교체
    // 예: ![image](/image/placeholder) → ![image](./images/split_1.pdf_1234567890_13_figure.png)
}
```

---

## API 호출 예시

### 요청 (cURL)

```bash
curl -X POST https://api.upstage.ai/v1/document-ai/document-parse \
  -H "Authorization: Bearer YOUR_API_KEY" \
  -F "document=@sample.pdf" \
  -F "model=document-parse-nightly" \
  -F "mode=enhanced" \
  -F "ocr=auto" \
  -F "output_formats=[\"markdown\", \"html\", \"text\"]" \
  -F "base64_encoding=[\"figure\"]"
```

### 응답 구조

```json
{
  "api": "/v1/document-ai/document-parse",
  "model": "document-parse-nightly",
  "ocr": true,
  "content": {
    "markdown": "# 제목\n\n본문 내용...",
    "html": "<h1>제목</h1><p>본문 내용...</p>",
    "text": "제목\n본문 내용..."
  },
  "elements": [
    {
      "id": 13,
      "page": 1,
      "category": "figure",
      "content": {
        "markdown": "![image](/image/placeholder)",
        "html": "<img alt=\"\" id=\"13\" />",
        "text": ""
      },
      "coordinates": [...],
      "base64_encoding": "data:image/png;base64,iVBORw0KGgoAAAANS..."
    }
  ],
  "usage": {
    "pages": 4,
    "standard": [0, 1, 2, 3]
  }
}
```

---

## REST API 엔드포인트

### 1. 문서 파싱 및 벡터 DB 저장
```
POST /api/upstage/ingest
```
- PDF 파싱 후 Spring AI Document로 변환하여 pgvector에 저장
- 마크다운 원문을 컨텍스트로 사용

### 2. 테스트용 마크다운 파일 생성
```
POST /api/upstage/test
```
- 마크다운 파일과 이미지 파일을 로컬에 저장
- 경로: `output-markdown/` 폴더

### 3. 원본 JSON 응답 확인 (디버깅용)
```
POST /api/upstage/test-raw
```
- API 원본 JSON 응답을 로그로 출력
- 응답 길이만 반환

---

## 설정 방법

### application.yml

```yaml
spring:
  ai:
    openai:
      api-key: ${UPSTAGE_API_KEY}  # Upstage API 키
```

---

## 주요 발견 사항 및 이슈

### ✅ 해결된 이슈

1. **빈 마크다운 파일 문제**
   - 원인: `output_formats` 파라미터 누락
   - 해결: `["markdown", "html", "text"]` 명시적으로 전달

2. **Jackson 역직렬화 오류**
   - 원인: DTO 구조가 실제 API 응답과 불일치
   - 해결: `UpstageParseResponse` 구조 수정 (api, model, ocr, usage, elements 필드 추가)

3. **이미지 경로 placeholder 문제**
   - 원인: 기본 설정에서는 실제 이미지를 반환하지 않음
   - 해결: `base64_encoding: ["figure"]` 파라미터 추가 및 로컬 저장 로직 구현

4. **복잡한 표 파싱 품질 문제**
   - 원인: 기본 모델(`document-parse-251217`)과 `standard` 모드 사용
   - 해결: `document-parse-nightly` + `enhanced` 모드 사용

### 📊 성능 정보

- **처리 속도**: 페이지당 약 2-3초 (문서 복잡도에 따라 다름)
- **페이지 제한**: API 제한 확인 필요
- **파일 크기 제한**: 확인 필요

---

## 참고 자료

- **공식 API 문서**: https://console.upstage.ai/api/document-digitization/document-parsing
- **Upstage Console**: https://console.upstage.ai/
- **Spring AI 문서**: https://docs.spring.io/spring-ai/reference/

---

## 향후 개선 사항

1. **표 처리 최적화**
   - `base64_encoding: ["figure", "table"]` 옵션 테스트
   - HTML 출력 형식 사용 시 표 품질 비교

2. **에러 핸들링**
   - API 호출 실패 시 재시도 로직
   - 타임아웃 설정 추가

3. **성능 개선**
   - 대용량 문서 처리 시 페이지 단위 분할 처리
   - 비동기 처리 고려

4. **모니터링**
   - API 사용량 추적
   - 파싱 성공률 및 실패 원인 로깅