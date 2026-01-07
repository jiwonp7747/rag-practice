package com.example.rag_practice.domain.search.controller;

import com.example.rag_practice.domain.search.dto.SearchRequest;
import com.example.rag_practice.domain.search.dto.SearchResponse;
import com.example.rag_practice.domain.search.dto.SourceReference;
import com.example.rag_practice.domain.search.service.SearchService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * SearchController 단위 테스트
 */
@WebMvcTest(SearchController.class)
class SearchControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private SearchService searchService;

    @Nested
    @DisplayName("POST /api/search - 검색 API")
    class SearchEndpointTest {

        @Test
        @DisplayName("유효한 요청 시 200 OK 반환")
        void shouldReturn200WithValidRequest() throws Exception {
            // Given
            SearchRequest request = new SearchRequest("Spring AI 사용법", 5);
            SearchResponse response = new SearchResponse(
                    "Spring AI는 AI 애플리케이션 프레임워크입니다.",
                    List.of(new SourceReference("doc.pdf", "개요", 0.95, "Spring AI...")),
                    "Spring AI 사용법"
            );
            when(searchService.search(any(SearchRequest.class))).thenReturn(response);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.answer").value("Spring AI는 AI 애플리케이션 프레임워크입니다."))
                    .andExpect(jsonPath("$.query").value("Spring AI 사용법"))
                    .andExpect(jsonPath("$.sources").isArray())
                    .andExpect(jsonPath("$.sources[0].sourceDocument").value("doc.pdf"));
        }

        @Test
        @DisplayName("빈 query 시 400 Bad Request 반환")
        void shouldReturn400WhenQueryIsEmpty() throws Exception {
            // Given
            String requestBody = """
                    {"query": "", "topK": 5}
                    """;

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("query 누락 시 400 Bad Request 반환")
        void shouldReturn400WhenQueryIsMissing() throws Exception {
            // Given
            String requestBody = """
                    {"topK": 5}
                    """;

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("topK 범위 초과 시 400 Bad Request 반환")
        void shouldReturn400WhenTopKOutOfRange() throws Exception {
            // Given
            String requestBody = """
                    {"query": "테스트", "topK": 25}
                    """;

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("topK 생략 시 기본값 5 적용")
        void shouldUseDefaultTopKWhenOmitted() throws Exception {
            // Given
            String requestBody = """
                    {"query": "테스트 질문"}
                    """;
            SearchResponse response = new SearchResponse("답변", List.of(), "테스트 질문");
            when(searchService.search(any(SearchRequest.class))).thenReturn(response);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isOk());

            verify(searchService).search(argThat(req -> req.topK() == 5));
        }

        @Test
        @DisplayName("검색 서비스 예외 시 500 Internal Server Error 반환")
        void shouldReturn500WhenServiceThrowsException() throws Exception {
            // Given
            String requestBody = """
                    {"query": "테스트 질문", "topK": 5}
                    """;
            when(searchService.search(any(SearchRequest.class)))
                    .thenThrow(new RuntimeException("서비스 오류"));

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(requestBody))
                    .andExpect(status().isInternalServerError());
        }
    }

    @Nested
    @DisplayName("GET /api/search/health - 헬스체크 API")
    class HealthEndpointTest {

        @Test
        @DisplayName("헬스체크 시 200 OK 반환")
        void shouldReturn200ForHealthCheck() throws Exception {
            mockMvc.perform(get("/api/search/health"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"));
        }
    }

    @Nested
    @DisplayName("요청/응답 형식 테스트")
    class RequestResponseFormatTest {

        @Test
        @DisplayName("Content-Type이 application/json이 아니면 415 반환")
        void shouldReturn415WhenContentTypeIsNotJson() throws Exception {
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.TEXT_PLAIN)
                            .content("query=test"))
                    .andExpect(status().isUnsupportedMediaType());
        }

        @Test
        @DisplayName("응답 Content-Type이 application/json")
        void shouldReturnJsonContentType() throws Exception {
            // Given
            SearchResponse response = new SearchResponse("답변", List.of(), "질문");
            when(searchService.search(any(SearchRequest.class))).thenReturn(response);

            // When & Then
            mockMvc.perform(post("/api/search")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"query\": \"테스트\"}"))
                    .andExpect(content().contentType(MediaType.APPLICATION_JSON));
        }
    }
}
