CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS document_chunk (
    id BIGSERIAL PRIMARY KEY,
    document_name VARCHAR(500) NOT NULL,
    page_number INT,
    chunk_index INT NOT NULL,
    content TEXT NOT NULL,
    -- 768 dims to match Ollama's nomic-embed-text model. If you switch embedding
    -- providers/models later, this must match that model's output dimensionality.
    embedding vector(768) NOT NULL,
    created_at TIMESTAMP DEFAULT now()
);

-- Approximate nearest neighbor index (cosine distance) for fast similarity search
CREATE INDEX IF NOT EXISTS document_chunk_embedding_idx
    ON document_chunk
    USING hnsw (embedding vector_cosine_ops);
