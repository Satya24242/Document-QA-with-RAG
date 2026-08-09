# RAG Document Q&A Demo

A full-stack Retrieval-Augmented Generation app: upload a PDF/text file, it gets
chunked and embedded, and you can ask questions answered from that content with
cited sources — streamed token-by-token to the UI.

There are **two interchangeable backend implementations** of the same API, so
you can compare a hand-rolled Java version against a hand-rolled Python
version (and, later, a LangChain-based Python version) side by side:

| | Backend | Port | Framework glue |
|---|---|---|---|
| `backend/` | Java 17, Spring Boot | `8080` | None — Spring + JDBC only |
| `backend-python/` | Python 3.11+, FastAPI | `8000` | None yet — plain FastAPI/httpx/psycopg2, LangChain to be layered in later |

Both point at the same Postgres/pgvector instance and implement the identical
endpoint contract, so the Angular frontend works against either one unchanged.

**Stack:** Spring Boot (Java 17) or FastAPI (Python) · Angular 18 (standalone components) · Postgres + pgvector · Groq (chat, free tier) · Ollama (local embeddings, free)

## Architecture

```
Upload file  ->  chunk text  ->  embed each chunk (Ollama, local)  ->  store in pgvector
Ask question ->  embed question ->  cosine similarity search (top-k) ->
                  assemble prompt with retrieved chunks ->  stream LLM answer via Groq (SSE)
```

This pipeline is implemented twice, once per backend:

### `backend/` — Spring Boot REST API (Java)
- `IngestionService` — PDF/text parsing (PDFBox) + chunking
- `EmbeddingService` — calls local Ollama's `/api/embeddings` (model: `nomic-embed-text`, 768-dim)
- `RetrievalService` — cosine similarity search via pgvector's `<=>` operator
- `ChatService` — assembles grounded prompt, streams Groq's `/chat/completions` (OpenAI-compatible) as SSE
- `DocumentChunkRepository` — native JDBC query for nearest-neighbor search

### `backend-python/` — FastAPI REST API (Python, no LangChain)
A line-for-line port of the Java services, built without any RAG framework so
the plumbing is fully visible before we introduce LangChain on top of it later:
- `app/services/ingestion_service.py` — PDF/text parsing (pypdf) + chunking
- `app/services/embedding_service.py` — calls local Ollama's `/api/embeddings`
- `app/services/retrieval_service.py` — cosine similarity search via pgvector's `<=>` operator
- `app/services/chat_service.py` — assembles grounded prompt, streams Groq's `/chat/completions` as SSE
- `app/db.py` — psycopg2 + `CAST(%s AS vector)` for nearest-neighbor search (same trick as the JDBC version)
- `app/routers/` — `documents.py` (`/api/documents/upload`) and `chat.py` (`/api/chat/ask`)

### Shared infrastructure
- `frontend/` — Angular chat UI with file upload and streaming responses (works against either backend — just change the API base URL/port)
- `docker-compose.yml` + `init.sql` — Postgres with the pgvector extension and an HNSW index, shared by both backends

This setup uses **no paid APIs**: Groq's free tier handles chat/generation, and
Ollama runs embeddings locally on your machine. If you'd rather use OpenAI
instead, swap the config keys in `EmbeddingService`/`ChatService` (Java) or
`app/config.py` + `.env` (Python) and update `init.sql`'s vector dimension to 1536.

## Prerequisites

**Shared (needed regardless of which backend you run):**
- Docker (for Postgres)
- [Ollama](https://ollama.com) installed locally, with the embedding model pulled:
  ```bash
  ollama pull nomic-embed-text
  ```
- A free Groq API key from [console.groq.com/keys](https://console.groq.com/keys)
- Node 18+, npm (for the frontend)

**For the Java backend:** Java 17+, Maven

**For the Python backend:** Python 3.11+

## Setup

1. **Start Postgres** (shared by both backends):
   ```bash
   cd rag-project
   docker compose up -d
   ```
   If you previously ran this with the old OpenAI (1536-dim) setup, wipe the volume first so the table gets recreated with the new 768-dim column:
   ```bash
   docker compose down -v && docker compose up -d
   ```

2. **Make sure Ollama is running** (it usually runs as a background service after install; if not, run `ollama serve` in a terminal).

3. **Run a backend** — pick one:

   **Option A: Java backend**, with your Groq key set in `backend/src/main/resources/application-local.yml`:
   ```bash
   cd backend
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```
   (If you don't have the Maven wrapper, use `mvn spring-boot:run` with Maven installed.)
   API runs on `http://localhost:8080`.

   **Option B: Python backend**, with your Groq key set in `backend-python/.env`:
   ```bash
   cd backend-python
   cp .env.example .env        # then edit .env and set GROQ_API_KEY
   python3 -m venv venv && source venv/bin/activate
   pip install -r requirements.txt
   uvicorn app.main:app --reload --port 8000
   ```
   API runs on `http://localhost:8000`. The Postgres table is created automatically on
   startup if it doesn't already exist (it will, since `docker compose` already applied `init.sql`).

4. **Run the frontend:**
   ```bash
   cd frontend
   npm install
   npm start
   ```
   UI runs on `http://localhost:4200`. By default it points at the Java backend
   (`:8080`) — update its API base URL if you want it to talk to the Python
   backend (`:8000`) instead.

5. Open the UI, upload a PDF or text file, then ask a question about it.

## Accessing the API directly

There is no root ("/") route on either backend, so opening `http://localhost:8080`
or `http://localhost:8000` in a browser gives a 404 page — that's expected. Use
the actual endpoints or the interactive docs instead.

### Java backend (`:8080`)
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI spec (JSON)**: `http://localhost:8080/v3/api-docs`
- **Upload a document**:
  ```bash
  curl -F "file=@/path/to/file.pdf" http://localhost:8080/api/documents/upload
  ```
- **Ask a question** (streams Server-Sent Events):
  ```bash
  curl -N -X POST http://localhost:8080/api/chat/ask \
    -H "Content-Type: application/json" \
    -d '{"question": "What is this document about?"}'
  ```

### Python backend (`:8000`)
- **Swagger UI**: `http://localhost:8000/docs`
- **OpenAPI spec (JSON)**: `http://localhost:8000/openapi.json`
- **Health check**: `http://localhost:8000/health`
- **Upload a document**:
  ```bash
  curl -F "file=@/path/to/file.pdf" http://localhost:8000/api/documents/upload
  ```
- **Ask a question** (streams Server-Sent Events):
  ```bash
  curl -N -X POST http://localhost:8000/api/chat/ask \
    -H "Content-Type: application/json" \
    -d '{"question": "What is this document about?"}'
  ```

Both endpoints return the same JSON shapes (`chunksIndexed`/`chunks_indexed`,
`sources`, streamed tokens then `[DONE]`), so any client written against one
backend needs only a base-URL change to work against the other.

## Notes / things to extend

- **Chunking** is fixed-size with overlap for simplicity — a stronger version would
  split on sentence/paragraph boundaries and use a real tokenizer.
- **Hybrid search**: add keyword (BM25/Postgres full-text) search alongside vector
  similarity and merge results for better recall on exact terms.
- **Reranking**: add a second-pass reranker model over the top-k candidates before
  they go into the prompt.
- **Evaluation**: add a small set of Q&A pairs with expected answers to sanity-check
  retrieval/generation quality after changes.
- **Auth & multi-tenancy**: currently single-tenant; a real product would scope
  documents per user/org.
- **LangChain (planned next)**: `backend-python/` is intentionally framework-free
  for now. The next step is swapping pieces of it for LangChain equivalents one
  at a time — e.g. `ingestion_service`'s chunking for a `TextSplitter`, `db.py`
  for a `PGVector` vector store, and `chat_service`'s manual prompt/streaming
  code for a `Runnable`/retrieval chain — so the before/after is easy to compare.
