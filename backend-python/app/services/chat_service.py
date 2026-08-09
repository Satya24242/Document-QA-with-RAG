"""
Generation half of RAG: assemble a grounded prompt from retrieved chunks and
stream the model's answer back token-by-token (SSE) so the UI can render it as
it's produced. Equivalent of the Java ChatService.
"""
import json
from dataclasses import dataclass
from typing import AsyncIterator

import httpx

from app.config import settings
from app.dto import SourceChunk
from app.services import retrieval_service

SYSTEM_PROMPT = """You are a helpful assistant that answers questions using ONLY the provided context.
If the answer isn't in the context, say you don't have enough information.
Cite sources inline like [doc_name, chunk N] when you use them."""


@dataclass
class StreamResult:
    sources: list[SourceChunk]
    tokens: AsyncIterator[str]


async def answer_streaming(question: str) -> StreamResult:
    sources = await retrieval_service.retrieve(question)
    context = "\n\n".join(
        f"Source [{s.document_name}, chunk {s.chunk_index}]: {s.content}" for s in sources
    )
    user_prompt = f"Context:\n{context}\n\nQuestion: {question}"

    return StreamResult(sources=sources, tokens=_stream_tokens(user_prompt))


async def _stream_tokens(user_prompt: str) -> AsyncIterator[str]:
    body = {
        "model": settings.groq_chat_model,
        "stream": True,
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": user_prompt},
        ],
    }
    headers = {"Authorization": f"Bearer {settings.groq_api_key}"}

    async with httpx.AsyncClient(base_url=settings.groq_base_url, timeout=60.0) as client:
        async with client.stream(
            "POST", "/chat/completions", json=body, headers=headers
        ) as response:
            response.raise_for_status()
            async for line in response.aiter_lines():
                if not line.startswith("data: "):
                    continue
                data = line[len("data: "):].strip()
                if data == "[DONE]":
                    break
                delta = _extract_delta(data)
                if delta:
                    yield delta


def _extract_delta(raw_json: str) -> str | None:
    try:
        payload = json.loads(raw_json)
        return payload["choices"][0]["delta"].get("content")
    except (json.JSONDecodeError, KeyError, IndexError):
        return None
