"""
Talks to Postgres/pgvector directly via psycopg2 - equivalent of the Java
DocumentChunkRepository (which uses plain JdbcTemplate for the same reason:
the `vector` column type isn't natively understood by an ORM without extra
type-mapping config, so a text literal cast, `CAST(%s AS vector)`, is the
simplest reliable way to read/write it).
"""
from contextlib import contextmanager

import psycopg2
from psycopg2 import pool

from app.config import settings
from app.models import DocumentChunk

_pool: pool.SimpleConnectionPool | None = None


def init_pool() -> None:
    global _pool
    if _pool is not None:
        return
    _pool = pool.SimpleConnectionPool(
        1,
        10,
        host=settings.db_host,
        port=settings.db_port,
        dbname=settings.db_name,
        user=settings.db_user,
        password=settings.db_password,
    )


@contextmanager
def get_conn():
    if _pool is None:
        init_pool()
    conn = _pool.getconn()
    try:
        yield conn
        conn.commit()
    except Exception:
        conn.rollback()
        raise
    finally:
        _pool.putconn(conn)


def init_schema() -> None:
    """Idempotent bootstrap - creates the pgvector extension and table if they
    don't exist yet. Safe to run on every startup."""
    with get_conn() as conn, conn.cursor() as cur:
        cur.execute("CREATE EXTENSION IF NOT EXISTS vector")
        cur.execute(
            f"""
            CREATE TABLE IF NOT EXISTS document_chunk (
                id            BIGSERIAL PRIMARY KEY,
                document_name TEXT NOT NULL,
                page_number   INTEGER,
                chunk_index   INTEGER NOT NULL,
                content       TEXT NOT NULL,
                embedding     VECTOR({settings.embedding_dimensions}) NOT NULL
            )
            """
        )


def to_vector_literal(vector: list[float]) -> str:
    """Formats a list[float] as pgvector's expected text literal: "[0.01,0.02,...]" """
    return "[" + ",".join(f"{v:.8f}" for v in vector) + "]"


def save_chunk(document_name: str, page_number: int | None, chunk_index: int,
               content: str, embedding: list[float]) -> None:
    with get_conn() as conn, conn.cursor() as cur:
        cur.execute(
            """
            INSERT INTO document_chunk (document_name, page_number, chunk_index, content, embedding)
            VALUES (%s, %s, %s, %s, CAST(%s AS vector))
            """,
            (document_name, page_number, chunk_index, content, to_vector_literal(embedding)),
        )


def find_nearest(query_embedding: list[float], top_k: int) -> list[DocumentChunk]:
    literal = to_vector_literal(query_embedding)
    with get_conn() as conn, conn.cursor() as cur:
        cur.execute(
            """
            SELECT id, document_name, page_number, chunk_index, content, embedding::text
            FROM document_chunk
            ORDER BY embedding <=> CAST(%s AS vector)
            LIMIT %s
            """,
            (literal, top_k),
        )
        rows = cur.fetchall()

    results = []
    for row in rows:
        id_, doc_name, page_number, chunk_index, content, embedding_text = row
        results.append(
            DocumentChunk(
                id=id_,
                document_name=doc_name,
                page_number=page_number,
                chunk_index=chunk_index,
                content=content,
                embedding=_parse_vector_literal(embedding_text),
            )
        )
    return results


def _parse_vector_literal(literal: str) -> list[float]:
    trimmed = literal.strip()[1:-1]  # strip [ ]
    if not trimmed:
        return []
    return [float(x) for x in trimmed.split(",")]
