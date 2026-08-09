"""
Handles the "ingestion" half of RAG: extract text -> chunk it -> embed each
chunk -> persist to the vector store. Equivalent of the Java IngestionService.
"""
import io
import re

from pypdf import PdfReader

from app import db
from app.config import settings
from app.services import embedding_service


async def ingest(filename: str, content: bytes) -> int:
    text = _extract_text(filename, content)
    chunks = _split_into_chunks(text, settings.chunk_size, settings.chunk_overlap)

    index = 0
    for chunk in chunks:
        if not chunk.strip():
            continue
        embedding = await embedding_service.embed(chunk)
        db.save_chunk(filename, None, index, chunk, embedding)
        index += 1
    return index


def _extract_text(filename: str, content: bytes) -> str:
    name = (filename or "").lower()
    if name.endswith(".pdf"):
        reader = PdfReader(io.BytesIO(content))
        raw = "\n".join(page.extract_text() or "" for page in reader.pages)
    else:
        # Fall back to treating it as plain text (.txt, .md, etc.)
        raw = content.decode("utf-8", errors="replace")
    return _sanitize(raw)


def _sanitize(text: str) -> str:
    """PDF extraction (and some odd text files) can emit null bytes / other control
    characters that Postgres's UTF8 text columns reject outright. Strip them so
    the insert doesn't blow up with "invalid byte sequence for encoding UTF8"."""
    return "".join(c for c in text if c in ("\t", "\n", "\r") or ord(c) >= 0x20)


def _split_into_chunks(text: str, size: int, overlap: int) -> list[str]:
    """Simple fixed-size character chunking with overlap. Good enough for a demo;
    a production system would chunk on sentence/paragraph boundaries and use a
    real tokenizer instead of raw character counts."""
    normalized = re.sub(r"\s+", " ", text).strip()
    chunks = []
    start = 0
    while start < len(normalized):
        end = min(start + size, len(normalized))
        chunks.append(normalized[start:end])
        if end == len(normalized):
            break
        start = end - overlap
    return chunks
