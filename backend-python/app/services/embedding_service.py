"""
Calls a local Ollama server for embeddings (no API key, no cost, runs on your
machine). Requires Ollama installed and `ollama pull nomic-embed-text` run once.
Swap this out for a hosted provider later without touching any other module -
everything downstream just expects a list[float] of the configured dimensionality.
"""
import math

import httpx

from app.config import settings


async def embed(text: str) -> list[float]:
    async with httpx.AsyncClient(base_url=settings.ollama_base_url, timeout=60.0) as client:
        response = await client.post(
            "/api/embeddings",
            json={"model": settings.ollama_embedding_model, "prompt": text},
        )
        try:
            response.raise_for_status()
            data = response.json()
            vector = data.get("embedding")
            if vector is None:
                raise RuntimeError(f"No 'embedding' field in Ollama response: {data}")
            return vector
        except httpx.HTTPError as e:
            raise RuntimeError(
                "Failed to get embedding from Ollama. Is it running (`ollama serve`) with the "
                f"model pulled (`ollama pull {settings.ollama_embedding_model}`)? Error: {e}"
            ) from e


def cosine_similarity(a: list[float], b: list[float]) -> float:
    dot = sum(x * y for x, y in zip(a, b))
    norm_a = math.sqrt(sum(x * x for x in a))
    norm_b = math.sqrt(sum(x * x for x in b))
    if norm_a == 0 or norm_b == 0:
        return 0.0
    return dot / (norm_a * norm_b)
