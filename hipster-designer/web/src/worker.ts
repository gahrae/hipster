/// <reference lib="webworker" />
import { runGraphSearch, runReplanning } from '@runtime';

// Runs the searches outside the page, so a long search can be cancelled (by terminating the worker).
// With "before", LPA*, D* Lite or AD* plan on that problem and then repair their path for "spec".
self.onmessage = (event: MessageEvent<{ id: number; spec: string; before?: string }>) => {
  const { id, spec, before } = event.data;
  let result: unknown;
  try {
    result = JSON.parse(before !== undefined ? runReplanning(before, spec) : runGraphSearch(spec));
  } catch (e) {
    const message = e instanceof RangeError
      ? 'The search ran out of stack space (the path is too deep for this algorithm).'
      : String(e);
    result = { ok: false, error: message };
  }
  self.postMessage({ id, result });
};
