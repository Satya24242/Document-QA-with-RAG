import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RagService, SourceChunk } from './services/rag.service';

interface ChatMessage {
  role: 'user' | 'assistant';
  text: string;
  sources?: SourceChunk[];
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css',
})
export class AppComponent {
  question = '';
  messages = signal<ChatMessage[]>([]);
  uploading = signal(false);
  uploadStatus = signal<string | null>(null);
  asking = signal(false);

  constructor(private rag: RagService) {}

  async onFileSelected(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;

    this.uploading.set(true);
    this.uploadStatus.set(null);
    try {
      const result = await this.rag.uploadDocument(file);
      this.uploadStatus.set(`Indexed "${result.documentName}" — ${result.chunksIndexed} chunks stored.`);
    } catch (err) {
      this.uploadStatus.set('Upload failed. Is the backend running?');
      console.error(err);
    } finally {
      this.uploading.set(false);
      input.value = '';
    }
  }

  async askQuestion() {
    const question = this.question.trim();
    if (!question || this.asking()) return;

    this.messages.update((msgs) => [...msgs, { role: 'user', text: question }]);
    this.messages.update((msgs) => [...msgs, { role: 'assistant', text: '', sources: [] }]);
    this.question = '';
    this.asking.set(true);

    try {
      await this.rag.askStreaming(
        question,
        (sources) => {
          this.messages.update((msgs) => {
            const copy = [...msgs];
            copy[copy.length - 1] = { ...copy[copy.length - 1], sources };
            return copy;
          });
        },
        (token) => {
          this.messages.update((msgs) => {
            const copy = [...msgs];
            const last = copy[copy.length - 1];
            copy[copy.length - 1] = { ...last, text: last.text + token };
            return copy;
          });
        },
        () => this.asking.set(false)
      );
    } catch (err) {
      console.error(err);
      this.asking.set(false);
    }
  }
}
