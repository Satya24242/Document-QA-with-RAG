"""Plain data holder - equivalent of the Java DocumentChunk model. No ORM."""
from dataclasses import dataclass
from typing import Optional


@dataclass
class DocumentChunk:
    id: Optional[int]
    document_name: str
    page_number: Optional[int]
    chunk_index: int
    content: str
    embedding: list[float]
