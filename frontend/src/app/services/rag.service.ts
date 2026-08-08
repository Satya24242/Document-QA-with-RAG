import { Injectable } from '@angular/core';

export interface SourceChunk {
  documentName: string;
  pageNumber: number | null;
  chunkIndex: number;
  content: string;
  similarity: number;
}

const API_BASE = 'http://localhost:8080/api';

@Injectable({ providedIn: 'root' })
export class RagService {
  /** Upload a file for ingestion (parsing, chunking, embedding, storing in pgvector). */
  async uploadDocument(file: File): Promise<{ documentName: string; chunksIndexed: number }> {
    const formData = new FormData();
    formData.append('file', file);
    const res = await fetch(`${API_BASE}/documents/upload`, { method: 'POST', body: formData });
    if (!res.ok) throw new Error(`Upload failed: ${res.status}`);
    return res.json();
  }

  /**
   * Streams an answer via Server-Sent Events. Calls onSources once with the
   * retrieved chunks, then onToken repeatedly as answer text arrives, then onDone.
   */
  async askStreaming(
    question: string,
    onSources: (sources: SourceChunk[]) => void,
    onToken: (token: string) => void,
    onDone: () => void
  ): Promise<void> {
    const res = await fetch(`${API_BASE}/chat/ask`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question }),
    });
    if (!res.ok || !res.body) throw new Error(`Chat request failed: ${res.status}`);

    const reader = res.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });

      // The backend Flux emits one string per SSE "data:" line; the fetch
      // stream just gives us raw bytes, so split on newlines defensively.
      const parts = buffer.split('\n');
      buffer = parts.pop() ?? '';

      for (const raw of parts) {
        if (!raw.startsWith('data:')) continue;
        // Strip only the "data:" prefix - do NOT trim the rest, since a leading
        // space is often part of the token itself (e.g. "data: on" -> " on"),
        // and trimming it collapses word boundaries when tokens are concatenated.
        const content = raw.slice('data:'.length).replace(/\r$/, '');
        const trimmedForControlCheck = content.trim();
        if (!trimmedForControlCheck) continue;

        if (trimmedForControlCheck === '[DONE]') {
          onDone();
          return;
        }
        if (trimmedForControlCheck.startsWith('__SOURCES__')) {
          try {
            onSources(JSON.parse(trimmedForControlCheck.replace('__SOURCES__', '')));
          } catch {
            onSources([]);
          }
        } else {
          onToken(content);
        }
      }
    }
    onDone();
  }
}
