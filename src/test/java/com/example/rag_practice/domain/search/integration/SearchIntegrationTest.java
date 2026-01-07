package com.example.rag_practice.domain.search.integration;

import com.example.rag_practice.domain.search.dto.SearchRequest;
import com.example.rag_practice.domain.search.dto.SearchResponse;
import com.example.rag_practice.domain.search.service.SearchService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * RAG Search API E2E 및 통합 테스트
 *
 * 실제 Spring Context와 VectorStore를 사용하여 전체 워크플로우를 검증합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SearchIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SearchService searchService;

    @Nested
    @DisplayName("E2E 테스트 - 전체 워크플로우")
    class E2EWorkflowTest {

        @Test
        @DisplayName("검색 API 전체 워크플로우 - 성공 케이스")
        void shouldCompleteFullSearchWorkflow() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("Spring AI 사용법", 5);

            // When
            MvcResult result = mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                    .andReturn();

            // Then
            SearchResponse response = objectMapper.readValue(
                    result.getResponse().getContentAsString(),
                    SearchResponse.class
            );

            assertThat(response).isNotNull();
            assertThat(response.query()).isEqualTo("Spring AI 사용법");
            assertThat(response.answer()).isNotNull();
            assertThat(response.answer()).isNotBlank();
            assertThat(response.sources()).isNotNull();
        }

        @Test
        @DisplayName("검색 응답에 출처 정보 포함 확인")
        void shouldIncludeSourceReferences() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("문서 파싱 방법", 3);

            // When
            MvcResult result = mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            // Then
            SearchResponse response = objectMapper.readValue(
                    result.getResponse().getContentAsString(),
                    SearchResponse.class
            );

            // 소스가 있으면 필수 필드 검증
            if (!response.sources().isEmpty()) {
                response.sources().forEach(source -> {
                    assertThat(source.sourceDocument()).isNotNull();
                    assertThat(source.contentSnippet()).isNotNull();
                });
            }
        }

        @Test
        @DisplayName("헬스체크 엔드포인트 검증")
        void shouldReturnHealthStatus() throws Exception {
            mockMvc.perform(get("/api/search/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"));
        }
    }

    @Nested
    @DisplayName("성능 테스트")
    class PerformanceTest {

        @Test
        @DisplayName("응답 시간 2초 이내 검증")
        void shouldRespondWithin2Seconds() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("테스트 질문", 5);

            // When
            long startTime = System.currentTimeMillis();

            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());

            long endTime = System.currentTimeMillis();
            long responseTime = endTime - startTime;

            // Then
            assertThat(responseTime).isLessThan(2000L);
            System.out.println("응답 시간: " + responseTime + "ms");
        }
    }

    @Nested
    @DisplayName("동시성 테스트")
    class ConcurrencyTest {

        @Test
        @DisplayName("10개 동시 요청 처리 성공")
        void shouldHandle10ConcurrentRequests() throws Exception {
            // Given
            int concurrentRequests = 10;
            ExecutorService executor = Executors.newFixedThreadPool(concurrentRequests);
            CountDownLatch latch = new CountDownLatch(concurrentRequests);
            List<Future<Boolean>> futures = new ArrayList<>();

            // When
            for (int i = 0; i < concurrentRequests; i++) {
                final int requestId = i;
                Future<Boolean> future = executor.submit(() -> {
                    try {
                        SearchRequest request = new SearchRequest("동시성 테스트 질문 " + requestId, 3);

                        MvcResult result = mockMvc.perform(post("/api/search")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk())
                                .andReturn();

                        SearchResponse response = objectMapper.readValue(
                                result.getResponse().getContentAsString(),
                                SearchResponse.class
                        );

                        return response != null && response.answer() != null;
                    } catch (Exception e) {
                        System.err.println("Request " + requestId + " failed: " + e.getMessage());
                        return false;
                    } finally {
                        latch.countDown();
                    }
                });
                futures.add(future);
            }

            // Wait for all requests to complete
            boolean allCompleted = latch.await(30, TimeUnit.SECONDS);

            // Then
            assertThat(allCompleted).isTrue();

            long successCount = futures.stream()
                    .map(f -> {
                        try {
                            return f.get();
                        } catch (Exception e) {
                            return false;
                        }
                    })
                    .filter(Boolean::booleanValue)
                    .count();

            assertThat(successCount).isEqualTo(concurrentRequests);
            System.out.println("동시 요청 성공: " + successCount + "/" + concurrentRequests);

            executor.shutdown();
        }

        @Test
        @DisplayName("다양한 쿼리로 동시 요청 처리")
        void shouldHandleDiverseConcurrentQueries() throws Exception {
            // Given
            String[] queries = {
                    "Spring AI란 무엇인가?",
                    "벡터 데이터베이스 사용법",
                    "RAG 시스템 구축 방법",
                    "LLM 프롬프트 작성법",
                    "문서 청킹 전략"
            };

            ExecutorService executor = Executors.newFixedThreadPool(queries.length);
            CountDownLatch latch = new CountDownLatch(queries.length);
            List<Future<Long>> responseTimes = new ArrayList<>();

            // When
            for (String query : queries) {
                Future<Long> future = executor.submit(() -> {
                    try {
                        long start = System.currentTimeMillis();
                        SearchRequest request = new SearchRequest(query, 5);

                        mockMvc.perform(post("/api/search")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(objectMapper.writeValueAsString(request)))
                                .andExpect(status().isOk());

                        return System.currentTimeMillis() - start;
                    } finally {
                        latch.countDown();
                    }
                });
                responseTimes.add(future);
            }

            latch.await(60, TimeUnit.SECONDS);

            // Then
            long totalTime = 0;
            for (Future<Long> future : responseTimes) {
                long time = future.get();
                totalTime += time;
                assertThat(time).isLessThan(5000L); // 각 요청 5초 이내
            }

            double avgTime = totalTime / (double) queries.length;
            System.out.println("평균 응답 시간: " + avgTime + "ms");

            executor.shutdown();
        }
    }

    @Nested
    @DisplayName("에지 케이스 테스트")
    class EdgeCaseTest {

        @Test
        @DisplayName("긴 쿼리 처리")
        void shouldHandleLongQuery() throws Exception {
            // Given
            String longQuery = "이것은 매우 긴 검색 쿼리입니다. ".repeat(50);
            SearchRequest request = new SearchRequest(longQuery, 5);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("특수 문자가 포함된 쿼리 처리")
        void shouldHandleSpecialCharacterQuery() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("@#$%^&*() 특수문자 테스트!", 5);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("유니코드 쿼리 처리")
        void shouldHandleUnicodeQuery() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("한글 쿼리 테스트 🚀", 5);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("최소 topK 값 처리")
        void shouldHandleMinTopK() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("테스트", 1);

            // When & Then
            MvcResult result = mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andReturn();

            SearchResponse response = objectMapper.readValue(
                    result.getResponse().getContentAsString(),
                    SearchResponse.class
            );

            assertThat(response.sources().size()).isLessThanOrEqualTo(1);
        }

        @Test
        @DisplayName("최대 topK 값 처리")
        void shouldHandleMaxTopK() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("테스트", 20);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    @DisplayName("서비스 레이어 직접 테스트")
    class ServiceLayerTest {

        @Test
        @DisplayName("SearchService 직접 호출 테스트")
        void shouldCallSearchServiceDirectly() {
            // Given
            SearchRequest request = new SearchRequest("직접 호출 테스트", 5);

            // When
            SearchResponse response = searchService.search(request);

            // Then
            assertThat(response).isNotNull();
            assertThat(response.query()).isEqualTo("직접 호출 테스트");
            assertThat(response.answer()).isNotNull();
        }
    }
}
