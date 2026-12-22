import { ALGORITHMS, type ParamValues } from './algorithms.ts';
import type { CodeOptions } from './codegen.ts';
import { EXAMPLES } from './examples.ts';
import { readFragment } from './share.ts';

export interface SavedState {
  text: string;
  algorithm: string;
  params: Record<string, ParamValues>;
  options: CodeOptions;
  limit: number;
}

const KEY = 'hipster-designer:v1';
export const DEFAULT_LIMIT = 100000;

export function defaultState(): SavedState {
  return {
    text: EXAMPLES[0].text,
    algorithm: EXAMPLES[0].algorithm,
    params: {},
    options: { packageName: 'example', className: 'GraphProblem' },
    limit: DEFAULT_LIMIT,
  };
}

function sanitize(value: unknown): SavedState | undefined {
  if (!value || typeof value !== 'object') return undefined;
  const v = value as Partial<SavedState>;
  if (typeof v.text !== 'string') return undefined;
  const d = defaultState();
  return {
    text: v.text,
    algorithm: typeof v.algorithm === 'string' && ALGORITHMS.some((a) => a.id === v.algorithm) ? v.algorithm : d.algorithm,
    params: v.params && typeof v.params === 'object' ? v.params : {},
    options: v.options && typeof v.options.className === 'string' && typeof v.options.packageName === 'string' ? v.options : d.options,
    limit: typeof v.limit === 'number' && v.limit > 0 ? v.limit : d.limit,
  };
}

/** State at startup: the shared link if there is one, else the autosave, else the first example. */
export function initialState(): SavedState {
  const shared = readFragment(location.hash);
  let saved: SavedState | undefined;
  try {
    saved = sanitize(JSON.parse(localStorage.getItem(KEY) ?? 'null'));
  } catch {
    saved = undefined;
  }
  const base = saved ?? defaultState();
  if (shared.text !== undefined) {
    return {
      ...base,
      text: shared.text,
      algorithm: shared.algorithm && ALGORITHMS.some((a) => a.id === shared.algorithm) ? shared.algorithm : base.algorithm,
    };
  }
  // A link with only an algorithm (from the algorithm guide) keeps the problem
  if (shared.algorithm && ALGORITHMS.some((a) => a.id === shared.algorithm)) return { ...base, algorithm: shared.algorithm };
  return base;
}

export function autosave(state: SavedState): void {
  try {
    localStorage.setItem(KEY, JSON.stringify(state));
  } catch {
    // Storage full or disabled: nothing to do
  }
}

/** File saved by "Export". */
export function exportJson(state: SavedState): string {
  return JSON.stringify({ format: 'hipster-designer', version: 1, ...state }, null, 2) + '\n';
}

/**
 * Reads an imported file: a designer export (.json), an edge list (.csv: from,to[,weight]),
 * or the text notation.
 */
export function importFile(name: string, content: string, directed: boolean): { state?: Partial<SavedState>; text?: string; error?: string } {
  if (/\.json$/i.test(name) || content.trimStart().startsWith('{')) {
    try {
      const data = JSON.parse(content);
      if (Array.isArray(data.edges)) return { text: edgesToText(data.edges, directed, data) };
      const state = sanitize(data);
      return state ? { state } : { error: 'This JSON file is not a designer export.' };
    } catch (e) {
      return { error: `Invalid JSON: ${(e as Error).message}` };
    }
  }
  if (/\.csv$/i.test(name)) {
    const edges: { from: string; to: string; weight?: number }[] = [];
    const lines = content.split(/\r?\n/).map((l) => l.trim()).filter((l) => l && !l.startsWith('#'));
    for (const [i, line] of lines.entries()) {
      const cells = line.split(/[,;\t]/).map((c) => c.trim().replace(/^"|"$/g, ''));
      if (i === 0 && cells[0].toLowerCase() === 'from') continue;
      if (cells.length < 2) return { error: `Line ${i + 1}: expected "from,to,weight"` };
      const weight = cells[2] !== undefined && cells[2] !== '' ? Number(cells[2]) : undefined;
      if (weight !== undefined && !Number.isFinite(weight)) return { error: `Line ${i + 1}: invalid weight '${cells[2]}'` };
      edges.push({ from: cells[0], to: cells[1], weight });
    }
    return { text: edgesToText(edges, directed) };
  }
  return { text: content };
}

/** Edge list ({from, to, weight}) as notation. Names with other characters are changed to valid ones. */
function edgesToText(edges: { from: unknown; to: unknown; weight?: unknown }[], directed: boolean,
                     extra?: { start?: unknown; goal?: unknown; directed?: unknown }): string {
  const clean = (s: unknown) => String(s).replace(/[^A-Za-z0-9_.]/g, '_').replace(/^\./, '_') || '_';
  const dir = typeof extra?.directed === 'boolean' ? extra.directed : directed;
  const lines = [dir ? 'directed' : 'undirected'];
  if (extra?.start !== undefined) lines.push(`start ${clean(extra.start)}`);
  if (extra?.goal !== undefined) lines.push(`goal ${clean(extra.goal)}`);
  lines.push('');
  for (const e of edges) {
    const w = e.weight === undefined || e.weight === null ? '' : ` ${Number(e.weight)}`;
    lines.push(`${clean(e.from)} ${dir ? '->' : '--'} ${clean(e.to)}${w}`);
  }
  return lines.join('\n') + '\n';
}
