-- Documents 테이블 DDL
CREATE TABLE IF NOT EXISTS documents (
   id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
   content TEXT,
   metadata JSON,
   embedding vector(1536)  -- text-embedding-3-small 차원
);

CREATE INDEX IF NOT EXISTS ON documents USING hnsw (embedding vector_cosine_ops);

-- Images 테이블 DDL
-- 문서에서 추출된 이미지 메타데이터 저장

CREATE TABLE IF NOT EXISTS images (
    id                BIGSERIAL PRIMARY KEY,
    image_path        VARCHAR(255) NOT NULL,
    description       TEXT,
    storage_type      VARCHAR(50) NOT NULL,
    source_document   VARCHAR(255) NOT NULL,
    original_file_name VARCHAR(255) NOT NULL,
    created_at        TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 인덱스: 원본 문서 기준 조회 최적화
CREATE INDEX IF NOT EXISTS idx_images_source_document ON images(source_document);

-- 인덱스: 생성일 기준 조회 최적화
CREATE INDEX IF NOT EXISTS idx_images_created_at ON images(created_at);
