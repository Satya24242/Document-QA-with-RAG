from fastapi import FastAPI

from app import db
from app.routers import chat, documents

app = FastAPI(
    title="rag-demo (Python)",
    description="RAG document Q&A demo - FastAPI + pgvector + Ollama + Groq, no framework",
    version="0.1.0",
)

app.include_router(documents.router)
app.include_router(chat.router)


@app.on_event("startup")
def on_startup() -> None:
    db.init_pool()
    db.init_schema()


@app.get("/health")
def health() -> dict:
    return {"status": "ok"}
