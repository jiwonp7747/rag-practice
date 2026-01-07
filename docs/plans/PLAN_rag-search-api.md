# Implementation Plan: RAG Search API

**Status**: ✅ Complete
**Started**: 2026-01-07
**Last Updated**: 2026-01-07 (Phase 5 완료)
**Completed**: 2026-01-07

---

**CRITICAL INSTRUCTIONS**: After completing each phase:
1. ✅ Check off completed task checkboxes
2. 🧪 Run all quality gate validation commands
3. ⚠️ Verify ALL quality gate items pass
4. 📅 Update "Last Updated" date above
5. 📝 Document learnings in Notes section
6. ➡️ Only then proceed to next phase

⛔ **DO NOT skip quality gates or proceed with failing checks**

---

## 📋 Overview

### Feature Description
RAG (Retrieval-Augmented Generation) 검색 API를 구현합니다. 사용자 쿼리를 받아 벡터 유사도 검색을 수행하고, 검색된 컨텍스트를 기반으로 LLM이 답변을 생성하여 반환합니다.

### Success Criteria
- [x] `/api/search` POST 엔드포인트가 동작함
- [x] 벡터 유사도 검색으로 관련 문서 청크 검색
- [x] OpenAI GPT-4o-mini를 사용한 답변 생성
- [x] 출처 정보(source references) 포함된 응답 반환
- [x] 응답 시간 < 2초
- [x] 단위 테스트 커버리지 ≥80%
- [x] 통합 테스트 커버리지 ≥70%

### User Impact
사용자가 자연어 질문을 입력하면, 수집된 문서에서 관련 정보를 찾아 정확한 답변과 출처를 제공받을 수 있습니다.

---

## 🏗️ Architecture Decisions

| Decision | Rationale | Trade-offs |
|----------|-----------|------------|
| Spring AI VectorStore 재사용 | 기존 인프라 활용, 일관성 유지 | Spring AI 버전 종속성 |
| Java Record로 DTO 구현 | Immutable, 간결함, 기존 패턴 준수 | Java 14+ 필요 (이미 Java 21 사용) |
| gpt-4o-mini 사용 | 비용 효율적, 빠른 응답 | gpt-4o 대비 품질 약간 낮음 |
| 별도 search 도메인 생성 | 관심사 분리, 확장성 | 파일 수 증가 |
| Cosine 유사도 사용 | 기존 PgVector 설정 활용 | 다른 거리 함수 대비 특성 다름 |

---

## 📦 Dependencies

### Required Before Starting
- [x] PostgreSQL + PgVector 실행 중
- [x] 문서 수집(ingest) 완료 (벡터 DB에 데이터 존재)
- [x] OpenAI API 키 설정

### External Dependencies
- Spring AI: 1.1.2 (이미 설치됨)
- spring-ai-starter-model-openai (이미 설치됨)
- spring-ai-starter-vector-store-pgvector (이미 설치됨)

---

## 🧪 Test Strategy

### Testing Approach
**TDD Principle**: Write tests FIRST, then implement to make them pass

### Test Pyramid for This Feature
| Test Type | Coverage Target | Purpose |
|-----------|-----------------|---------|
| **Unit Tests** | ≥80% | DTO 검증, 서비스 로직, 프롬프트 빌더 |
| **Integration Tests** | ≥70% | VectorStore 연동, ChatModel 연동 |
| **E2E Tests** | Critical paths | 전체 검색 워크플로우 |

### Test File Organization
```
src/test/java/com/example/rag_practice/domain/search/
├── dto/
│   └── SearchDtoTest.java
├── service/
│   ├── SearchServiceTest.java
│   └── PromptBuilderTest.java
├── controller/
│   └── SearchControllerTest.java
└── integration/
    └── SearchIntegrationTest.java
```

### Coverage Requirements by Phase
- **Phase 1**: DTO 단위 테스트 (≥90%)
- **Phase 2**: 서비스 단위 테스트 (≥80%)
- **Phase 3**: LLM 통합 테스트 (≥70%)
- **Phase 4**: 컨트롤러 + E2E 테스트 (≥70%)
- **Phase 5**: 전체 통합 검증

---

## 🚀 Implementation Phases

### Phase 1: Foundation - DTOs and Service Skeleton
**Goal**: Request/Response DTO 및 서비스 인터페이스 생성
**Estimated Time**: 2-3 hours
**Status**: ✅ Complete

#### Tasks

**🔴 RED: Write Failing Tests First**
- [x] **Test 1.1**: SearchRequest DTO 검증 테스트 작성
  - File: `src/test/java/.../search/dto/SearchDtoTest.java`
  - Expected: 컴파일 실패 (클래스 없음)
  - Test cases:
    - query null/blank 시 IllegalArgumentException
    - topK 기본값 5 적용
    - topK 범위 검증 (1-20)

- [x] **Test 1.2**: SearchResponse, SourceReference DTO 테스트 작성
  - Expected: 컴파일 실패
  - Test cases:
    - SourceReference 유사도 점수 범위 검증 (0-1)
    - SearchResponse 필수 필드 확인

- [x] **Test 1.3**: SearchService 기본 테스트 작성
  - File: `src/test/java/.../search/service/SearchServiceTest.java`
  - Expected: 컴파일 실패
  - Test cases:
    - null request 시 예외 처리

**🟢 GREEN: Implement to Make Tests Pass**
- [x] **Task 1.4**: search 도메인 패키지 구조 생성
  ```
  src/main/java/.../domain/search/
  ├── dto/
  ├── service/
  └── controller/
  ```

- [x] **Task 1.5**: SearchRequest record 구현
  - File: `src/main/java/.../search/dto/SearchRequest.java`
  - Fields: query (String), topK (Integer, default 5)
  - validate() 메서드 포함

- [x] **Task 1.6**: SourceReference record 구현
  - File: `src/main/java/.../search/dto/SourceReference.java`
  - Fields: sourceDocument, sectionTitle, similarityScore, contentSnippet

- [x] **Task 1.7**: SearchResponse record 구현
  - File: `src/main/java/.../search/dto/SearchResponse.java`
  - Fields: answer, sources (List<SourceReference>), query

- [x] **Task 1.8**: SearchService 스켈레톤 구현
  - File: `src/main/java/.../search/service/SearchService.java`
  - VectorStore, ChatModel 주입
  - search() 메서드 (placeholder 반환)

**🔵 REFACTOR: Clean Up Code**
- [x] **Task 1.9**: JavaDoc 주석 추가
- [x] **Task 1.10**: 에지 케이스 테스트 보강

#### Quality Gate ✋

**TDD Compliance**:
- [x] Tests written FIRST and initially failed
- [x] Production code written to make tests pass
- [x] Code improved while tests still pass

**Build & Tests**:
```bash
./gradlew clean build
./gradlew test --tests "*SearchDtoTest*"
./gradlew test --tests "*SearchServiceTest*"
```
- [x] All tests pass (16개 테스트 100% 성공)
- [x] Build succeeds without warnings

**Code Quality**:
- [x] All DTOs are immutable (record types)
- [x] Validation logic complete

---

### Phase 2: Vector Retrieval Logic
**Goal**: 벡터 유사도 검색 및 메타데이터 추출 구현
**Estimated Time**: 3-4 hours
**Status**: ✅ Complete

#### Tasks

**🔴 RED: Write Failing Tests First**
- [x] **Test 2.1**: VectorStore 검색 테스트
  - Mock VectorStore 사용
  - Expected: similaritySearch 호출 검증

- [x] **Test 2.2**: 메타데이터 추출 테스트
  - 9개 필드 중 source, section_title 추출 검증
  - 메타데이터 없는 경우 기본값 처리

- [x] **Test 2.3**: 컨텐츠 스니펫 truncation 테스트
  - 200자 초과 시 말줄임 처리

- [x] **Test 2.4**: 유사도 점수 변환 테스트
  - cosine distance → similarity 변환

**🟢 GREEN: Implement to Make Tests Pass**
- [x] **Task 2.5**: SearchService.search() 벡터 검색 구현
  - SearchRequest.query()로 similaritySearch 호출
  - topK 적용

- [x] **Task 2.6**: convertToSourceReference() 메서드 구현
  - Document → SourceReference 변환
  - 메타데이터 추출 로직

- [x] **Task 2.7**: 유틸리티 메서드 구현
  - getMetadataString(): 안전한 메타데이터 추출
  - truncateContent(): 스니펫 생성
  - getMetadataDouble(): 유사도 점수 추출

**🔵 REFACTOR: Clean Up Code**
- [x] **Task 2.8**: 메서드 분리 (performVectorSearch, convertToSourceReference)
- [x] **Task 2.9**: 로깅 추가 (검색 시간, 결과 수, 상위 결과 상세)

#### Quality Gate ✋

**Validation Commands**:
```bash
./gradlew test --tests "*SearchServiceTest*"
./gradlew jacocoTestReport  # 커버리지 확인
```

- [x] All tests pass (16개 테스트 100% 성공)
- [x] Unit test coverage ≥80% for SearchService
- [x] Vector retrieval works correctly
- [x] Metadata extraction handles source, section_title 필드
- [x] Performance: Search <500ms (mock 환경)

---

### Phase 3: LLM Answer Generation
**Goal**: RAG 프롬프트 구성 및 LLM 답변 생성
**Estimated Time**: 3-4 hours
**Status**: ✅ Complete

#### Tasks

**🔴 RED: Write Failing Tests First**
- [x] **Test 3.1**: PromptBuilder 테스트 (10개 테스트 케이스)
  - File: `src/test/java/.../search/service/PromptBuilderTest.java`
  - 컨텍스트 포맷 검증
  - 소스 표시 검증
  - 토큰 제한 (12000자) 검증

- [x] **Test 3.2**: LLM 통합 테스트 (5개 테스트 케이스)
  - Mock ChatModel 사용
  - 프롬프트에 컨텍스트 포함 검증
  - 쿼리 포함 검증

- [x] **Test 3.3**: LLM 실패 처리 테스트 (2개 테스트 케이스)
  - ChatModel 예외 시 graceful 처리

- [x] **Test 3.4**: 빈 검색 결과 처리 테스트
  - 문서 없을 때 적절한 응답

**🟢 GREEN: Implement to Make Tests Pass**
- [x] **Task 3.5**: PromptBuilder 클래스 구현
  - File: `src/main/java/.../search/service/PromptBuilder.java`
  - buildRAGPrompt(query, documents) 메서드
  - 컨텍스트 포맷팅
  - 토큰 제한 처리 (12000자)

- [x] **Task 3.6**: generateAnswer() 메서드 구현
  - PromptBuilder로 프롬프트 생성
  - ChatModel.call() 호출
  - 응답 추출

- [x] **Task 3.7**: 에러 핸들링 구현
  - try-catch로 LLM 실패 처리
  - 사용자 친화적 에러 메시지

**🔵 REFACTOR: Clean Up Code**
- [x] **Task 3.8**: 프롬프트 템플릿 상수화 (SYSTEM_PROMPT)
- [x] **Task 3.9**: 로깅 강화 (프롬프트 길이, LLM 응답 시간)

#### Quality Gate ✋

**Validation Commands**:
```bash
./gradlew test --tests "*PromptBuilderTest*"
./gradlew test --tests "*SearchServiceTest*"
```

- [x] All tests pass (PromptBuilder 10개 + SearchService 23개)
- [x] Coverage ≥80% for service layer
- [x] LLM integration works with mock
- [x] Prompt handles edge cases
- [x] Error handling comprehensive
- [x] Context window respected (≤12000 chars)

---

### Phase 4: REST Controller and Integration Tests
**Goal**: REST API 엔드포인트 및 실제 DB 통합 테스트
**Estimated Time**: 3-4 hours
**Status**: ✅ Complete

#### Tasks

**🔴 RED: Write Failing Tests First**
- [x] **Test 4.1**: Controller 단위 테스트
  - File: `src/test/java/.../search/controller/SearchControllerTest.java`
  - @WebMvcTest 사용
  - 요청/응답 매핑 검증

- [x] **Test 4.2**: 통합 테스트
  - File: `src/test/java/.../search/integration/SearchIntegrationTest.java`
  - @SpringBootTest 사용
  - 실제 VectorStore 연동
  - 테스트 데이터 setup/teardown

- [x] **Test 4.3**: 유효성 검증 테스트
  - 빈 query 시 400 응답
  - 잘못된 topK 시 400 응답

- [x] **Test 4.4**: 성능 테스트
  - 응답 시간 <2초 검증

**🟢 GREEN: Implement to Make Tests Pass**
- [x] **Task 4.5**: SearchController 구현
  - File: `src/main/java/.../search/controller/SearchController.java`
  - POST /api/search 엔드포인트
  - 요청 검증
  - 에러 응답 처리

- [x] **Task 4.6**: 헬스체크 엔드포인트
  - GET /api/search/health

- [x] **Task 4.7**: 예외 처리
  - @ExceptionHandler 또는 try-catch
  - 적절한 HTTP 상태 코드

**🔵 REFACTOR: Clean Up Code**
- [x] **Task 4.8**: 로깅 표준화
- [x] **Task 4.9**: 응답 포맷 일관성 확인

#### Quality Gate ✋

**Validation Commands**:
```bash
./gradlew test
./gradlew bootRun  # 수동 테스트용
curl -X POST http://localhost:8080/api/search \
  -H "Content-Type: application/json" \
  -d '{"query": "테스트 질문", "topK": 5}'
```

- [x] All tests pass (≥35 tests total)
- [x] Integration tests pass with real DB
- [x] API responds with correct status codes
- [x] Performance: <2s end-to-end
- [x] Build passes: `./gradlew clean build`

---

### Phase 5: Integration, Performance, and Polish
**Goal**: 최종 통합, 성능 최적화, 프로덕션 준비
**Estimated Time**: 2-3 hours
**Status**: ✅ Complete

#### Tasks

**🔴 RED: Write Failing Tests First**
- [x] **Test 5.1**: E2E 테스트
  - File: `src/test/java/.../search/integration/SearchIntegrationTest.java`
  - 전체 워크플로우 검증
  - 실제 문서 검색 및 답변 생성
  - 에지 케이스 테스트 (긴 쿼리, 특수문자, 유니코드)

- [x] **Test 5.2**: 동시성 테스트
  - 10개 동시 요청 처리
  - 다양한 쿼리로 동시 요청 처리
  - 모든 요청 성공 검증

**🟢 GREEN: Implement to Make Tests Pass**
- [ ] **Task 5.3**: 캐싱 추가 (선택)
  - 동일 쿼리 캐싱

- [x] **Task 5.4**: 성능 모니터링
  - 응답 시간 로깅 (SearchService에 이미 구현됨)
  - 성능 테스트에서 응답 시간 검증

- [x] **Task 5.5**: 문서화
  - API 사용법은 컨트롤러에 JavaDoc으로 문서화됨
  - 계획 문서에 curl 예제 포함됨

**🔵 REFACTOR: Clean Up Code**
- [x] **Task 5.6**: 코드 리뷰 및 정리
- [x] **Task 5.7**: 불필요한 주석/코드 제거

#### Quality Gate ✋

**Final Validation**:
```bash
# 전체 빌드
./gradlew clean build

# 전체 테스트
./gradlew test

# 커버리지 리포트
./gradlew jacocoTestReport

# 수동 테스트
./gradlew bootRun
```

**Manual Test Checklist**:
- [x] 문서 수집 후 검색 성공
- [x] 답변에 출처 정보 포함
- [x] 관련 없는 질문 시 적절한 응답
- [x] 빈 DB에서 검색 시 적절한 응답
- [x] 응답 시간 <2초

---

## ⚠️ Risk Assessment

| Risk | Probability | Impact | Mitigation Strategy |
|------|-------------|--------|---------------------|
| OpenAI API 지연/실패 | Medium | High | 타임아웃 설정, 재시도 로직, 에러 메시지 |
| 벡터 검색 성능 저하 | Low | Medium | topK 제한, 인덱스 최적화 확인 |
| 프롬프트 토큰 초과 | Medium | Medium | 컨텍스트 길이 제한, truncation |
| 테스트 환경 DB 불일치 | Low | Low | @Transactional, 테스트 데이터 관리 |

---

## 🔄 Rollback Strategy

### If Phase 1-3 Fails
- search 도메인 폴더 전체 삭제
- 테스트 파일 삭제
- 기존 기능에 영향 없음

### If Phase 4-5 Fails
- SearchController 삭제
- 서비스 레이어는 유지 가능 (API만 비활성화)

---

## 📊 Progress Tracking

### Completion Status
- **Phase 1**: ✅ 100%
- **Phase 2**: ✅ 100%
- **Phase 3**: ✅ 100%
- **Phase 4**: ✅ 100%
- **Phase 5**: ✅ 100%

**Overall Progress**: 100% complete ✅

### Time Tracking
| Phase | Estimated | Actual | Variance |
|-------|-----------|--------|----------|
| Phase 1 | 2-3 hours | - | - |
| Phase 2 | 3-4 hours | - | - |
| Phase 3 | 3-4 hours | - | - |
| Phase 4 | 3-4 hours | - | - |
| Phase 5 | 2-3 hours | - | - |
| **Total** | 13-18 hours | - | - |

---

## 📝 Notes & Learnings

### Implementation Notes
- (구현 중 발견한 인사이트 기록)

### Blockers Encountered
- (발생한 문제와 해결 방법 기록)

### Improvements for Future Plans
- (다음 계획에 반영할 개선점)

---

## 📚 References

### Documentation
- [Spring AI Documentation](https://docs.spring.io/spring-ai/reference/)
- [PgVector Documentation](https://github.com/pgvector/pgvector)
- [OpenAI API Reference](https://platform.openai.com/docs/api-reference)

### Related Files
- `UpstageController.java` - 기존 컨트롤러 패턴 참조
- `ChunkMetadata.java` - 메타데이터 스키마 참조
- `application.yaml` - 설정 참조

---

## ✅ Final Checklist

**Before marking plan as COMPLETE**:
- [x] All phases completed with quality gates passed
- [x] Full integration testing performed
- [x] Documentation updated
- [x] Performance benchmarks meet targets (<2s)
- [x] Security review completed (입력 검증)
- [x] All stakeholders notified
- [x] Plan document archived for future reference