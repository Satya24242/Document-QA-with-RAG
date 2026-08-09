"""
All the tunables in one place, loaded from environment variables (with a .env
file for local dev). Mirrors the Java project's application.yml one-for-one so
the two backends behave the same for a given .env / application.yml.
"""
import os
from dataclasses import dataclass

from dotenv import load_dotenv

load_dotenv()


@dataclass(frozen=True)
class Settings:
    # --- Postgres / pgvector ---
    db_host: str = os.getenv("DB_HOST", "localhost")
    db_port: int = int(os.getenv("DB_PORT", "5433"))
    db_name: str = os.getenv("DB_NAME", "ragdemo")
    db_user: str = os.getenv("DB_USER", "ragdemo")
    db_password: str = os.getenv("DB_PASSWORD", "ragdemo")

    # --- Embeddings via local Ollama ---
    ollama_base_url: str = os.getenv("OLLAMA_BASE_URL", "http://localhost:11434")
    ollama_embedding_model: str = os.getenv("OLLAMA_EMBEDDING_MODEL", "nomic-embed-text")
    embedding_dimensions: int = int(os.getenv("EMBEDDING_DIMENSIONS", "768"))

    # --- Chat/generation via Groq (OpenAI-compatible API) ---
    groq_api_key: str = os.getenv("GROQ_API_KEY", "")
    groq_base_url: str = os.getenv("GROQ_BASE_URL", "https://api.groq.com/openai/v1")
    groq_chat_model: str = os.getenv("GROQ_CHAT_MODEL", "llama-3.3-70b-versatile")

    # --- RAG tuning ---
    chunk_size: int = int(os.getenv("RAG_CHUNK_SIZE", "800"))
    chunk_overlap: int = int(os.getenv("RAG_CHUNK_OVERLAP", "150"))
    top_k: int = int(os.getenv("RAG_TOP_K", "5"))

    # --- Server ---
    port: int = int(os.getenv("PORT", "8000"))


settings = Settings()
