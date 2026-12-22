/// <reference lib="webworker" />
import { runGraphSearch } from '@runtime';

// Runs the searches outside the page, so a long search can be cancelled (by terminating the worker)
self.onmessage = (event: MessageEvent<{ id: number; spec: string }>) => {
  const { id, spec } = event.data;
  let result: unknown;
  try {
    result = JSON.parse(runGraphSearch(spec));
  } catch (e) {
    const message = e instanceof RangeError
      ? 'The search ran out of stack space (the path is too deep for this algorithm).'
      : String(e);
    result = { ok: false, error: message };
  }
  self.postMessage({ id, result });
};
