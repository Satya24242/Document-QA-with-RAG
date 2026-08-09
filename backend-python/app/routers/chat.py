import json

from fastapi import APIRouter
from fastapi.responses import StreamingResponse

from app.dto import ChatRequest
from app.services import chat_service

router = APIRouter(prefix="/api/chat", tags=["chat"])


@router.post("/ask")
async def ask(request: ChatRequest) -> StreamingResponse:
    """Streams the answer as Server-Sent Events so a UI can render tokens as they
    arrive. Sources are sent first as a single event, then the answer text
    streams token-by-token, ending with [DONE]."""
    result = await chat_service.answer_streaming(request.question)

    async def event_stream():
        sources_json = json.dumps([s.model_dump() for s in result.sources])
        yield f"data: __SOURCES__{sources_json}\n\n"
        async for token in result.tokens:
            yield f"data: {token}\n\n"
        yield "data: [DONE]\n\n"

    return StreamingResponse(event_stream(), media_type="text/event-stream")
