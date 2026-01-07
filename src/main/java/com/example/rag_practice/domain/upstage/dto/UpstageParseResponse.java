package com.example.rag_practice.domain.upstage.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

public record UpstageParseResponse(
        String api,
        ContentData content,
        List<Element> elements,
        String model,
        Boolean ocr,
        Usage usage
) {
    public record ContentData(String markdown, String html, String text) {}

    public record Element(
            String category,
            ContentData content,
            List<Coordinate> coordinates,
            Integer id,
            Integer page,
            @JsonProperty("base64_encoding") String base64Encoding  // 이미지 base64 데이터
    ) {}

    public record Coordinate(
            @JsonProperty("x") Double x,
            @JsonProperty("y") Double y
    ) {}

    public record Usage(
            Integer pages,
            List<Integer> standard
    ) {}
}
