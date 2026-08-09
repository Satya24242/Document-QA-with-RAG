"""Equivalent of the Java RetrievalService: embed the question and pull the
top-k most similar chunks from Postgres/pgvector."""
from app import db
from app.config import settings
from app.dto import SourceChunk
from app.services import embedding_service


async def retrieve(question: str) -> list[SourceChunk]:
    query_embedding = await embedding_service.embed(question)
    nearest = db.find_nearest(query_embedding, settings.top_k)

    return [
        SourceChunk(
            document_name=chunk.document_name,
            page_number=chunk.page_number,
            chunk_index=chunk.chunk_index,
            content=chunk.content,
            similarity=embedding_service.cosine_similarity(query_embedding, chunk.embedding),
        )
        for chunk in nearest
    ]
