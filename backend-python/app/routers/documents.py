from fastapi import APIRouter, UploadFile, File

from app.dto import UploadResponse
from app.services import ingestion_service

router = APIRouter(prefix="/api/documents", tags=["documents"])


@router.post("/upload", response_model=UploadResponse)
async def upload(file: UploadFile = File(...)) -> UploadResponse:
    """Upload a PDF or text file: it gets chunked, embedded, and stored in pgvector."""
    content = await file.read()
    chunks = await ingestion_service.ingest(file.filename, content)
    return UploadResponse(document_name=file.filename, chunks_indexed=chunks)
