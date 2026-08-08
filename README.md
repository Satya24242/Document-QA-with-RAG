# RAG Document Q&A Demo

A full-stack Retrieval-Augmented Generation app: upload a PDF/text file, it gets
chunked and embedded, and you can ask questions answered from that content with
cited sources — streamed token-by-token to the UI.

**Stack:** Spring Boot (Java 17) · Angular 18 (standalone components) · Postgres + pgvector · Groq (chat, free tier) · Ollama (local embeddings, free)

## Architecture

```
Upload file  ->  chunk text  ->  embed each chunk (Ollama, local)  ->  store in pgvector
Ask question ->  embed question ->  cosine similarity search (top-k) ->
                  assemble prompt with retrieved chunks ->  stream LLM answer via Groq (SSE)
```

- `backend/` — Spring Boot REST API
  - `IngestionService` — PDF/text parsing (PDFBox) + chunking
  - `EmbeddingService` — calls local Ollama's `/api/embeddings` (model: `nomic-embed-text`, 768-dim)
  - `RetrievalService` — cosine similarity search via pgvector's `<=>` operator
  - `ChatService` — assembles grounded prompt, streams Groq's `/chat/completions` (OpenAI-compatible) as SSE
  - `DocumentChunkRepository` — native JDBC query for nearest-neighbor search
- `frontend/` — Angular chat UI with file upload and streaming responses
- `docker-compose.yml` + `init.sql` — Postgres with the pgvector extension and an HNSW index

This setup uses **no paid APIs**: Groq's free tier handles chat/generation, and
Ollama runs embeddings locally on your machine. If you'd rather use OpenAI
instead, swap the config keys in `EmbeddingService`/`ChatService` back and
update `init.sql`'s vector dimension to 1536.

## Prerequisites

- Java 17+, Maven
- Node 18+, npm
- Docker (for Postgres)
- [Ollama](https://ollama.com) installed locally, with the embedding model pulled:
  ```bash
  ollama pull nomic-embed-text
  ```
- A free Groq API key from [console.groq.com/keys](https://console.groq.com/keys)

## Setup

1. **Start Postgres:**
   ```bash
   cd rag-project
   docker compose up -d
   ```
   If you previously ran this with the old OpenAI (1536-dim) setup, wipe the volume first so the table gets recreated with the new 768-dim column:
   ```bash
   docker compose down -v && docker compose up -d
   ```

2. **Make sure Ollama is running** (it usually runs as a background service after install; if not, run `ollama serve` in a terminal).

3. **Run the backend**, with your Groq key set in `backend/src/main/resources/application-local.yml`:
   ```bash
   cd backend
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=local
   ```
   (If you don't have the Maven wrapper, use `mvn spring-boot:run` with Maven installed.)
   API runs on `http://localhost:8080`.

4. **Run the frontend:**
   ```bash
   cd frontend
   npm install
   npm start
   ```
   UI runs on `http://localhost:4200`.

5. Open the UI, upload a PDF or text file, then ask a question about it.

## Accessing the API directly

There is no root ("/") route on the backend, so opening `http://localhost:8080` in
a browser gives Spring's default 404 page — that's expected. Use the actual
endpoints or Swagger UI instead:

- **Swagger UI**: `http://localhost:8080/swagger-ui.html` — interactive docs, try requests from the browser.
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
