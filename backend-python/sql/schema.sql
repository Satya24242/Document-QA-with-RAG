-- Same shape as the Java version's document_chunk table. Requires the pgvector
-- extension (CREATE EXTENSION vector) to be available on the Postgres instance.
-- This file is also applied automatically on app startup (see app/db.py),
-- so running it by hand is optional.

CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS document_chunk (
    id            BIGSERIAL PRIMARY KEY,
    document_name TEXT NOT NULL,
    page_number   INTEGER,
    chunk_index   INTEGER NOT NULL,
    content       TEXT NOT NULL,
    embedding     VECTOR(768) NOT NULL
);
