"""Request/response models - equivalent of the Java dto/ records, using Pydantic
for the free validation + JSON (de)serialization instead of hand-written records."""
from pydantic import BaseModel


class ChatRequest(BaseModel):
    question: str


class SourceChunk(BaseModel):
    document_name: str
    page_number: int | None
    chunk_index: int
    content: str
    similarity: float


class ChatResponse(BaseModel):
    answer: str
    sources: list[SourceChunk]


class UploadResponse(BaseModel):
    document_name: str
    chunks_indexed: int
