import type { RunResult } from './trace.ts';

/** Runs searches in a Web Worker. Cancelling terminates the worker; a new one is created for the next run. */
export class SearchRunner {
  private worker?: Worker;
  private nextId = 0;
  private pending?: { id: number; resolve: (r: RunResult | undefined) => void };

  /** Runs a search, or with "before", the replanning of LPA*, D* Lite or AD* from that problem to "spec". */
  run(spec: string, before?: string): Promise<RunResult | undefined> {
    this.cancel();
    if (!this.worker) {
      this.worker = new Worker(new URL('./worker.ts', import.meta.url), { type: 'module' });
      this.worker.onmessage = (e: MessageEvent<{ id: number; result: RunResult }>) => {
        if (this.pending && this.pending.id === e.data.id) {
          const { resolve } = this.pending;
          this.pending = undefined;
          resolve(e.data.result);
        }
      };
      this.worker.onerror = (e) => {
        if (this.pending) {
          const { resolve } = this.pending;
          this.pending = undefined;
          resolve({ ok: false, error: e.message || 'The search runtime failed to load.' });
        }
        this.worker?.terminate();
        this.worker = undefined;
      };
    }
    const id = ++this.nextId;
    return new Promise((resolve) => {
      this.pending = { id, resolve };
      this.worker!.postMessage({ id, spec, before });
    });
  }

  /** Stops the current search; its promise resolves to undefined. */
  cancel(): void {
    if (this.pending) {
      this.pending.resolve(undefined);
      this.pending = undefined;
      this.worker?.terminate();
      this.worker = undefined;
    }
  }

  get running(): boolean {
    return this.pending !== undefined;
  }
}
