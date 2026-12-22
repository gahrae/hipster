import { ALGORITHMS } from './algorithms.ts';
import { type Analysis, availability } from './analysis.ts';
import type { RunState } from './components/RunPanel.tsx';
import type { GraphModel } from './model.ts';

/** Several algorithms run on the same problem. */
export interface Comparison {
  /** Problem text when it ran: the comparison is out of date when the text changes. */
  text: string;
  rows: RunState[];
}

/** Algorithms checked at first: the classic ones whose differences are easy to see. */
const DEFAULT_IDS = ['bfs', 'dijkstra', 'astar', 'gbfs', 'bidirectional', 'idastar'];
const DEFAULT_LOCAL_IDS = ['hillclimbing', 'enforcedhc', 'randomrestart', 'tabu', 'annealing'];

export function defaultCompareIds(model: GraphModel, analysis: Analysis): string[] {
  const ids = model.objectives ? ['multiobjective'] : model.queens ? DEFAULT_LOCAL_IDS : DEFAULT_IDS;
  return ALGORITHMS.filter((a) => ids.includes(a.id) && availability(a, model, analysis).enabled).map((a) => a.id);
}

export interface RowSummary {
  status: 'found' | 'none' | 'limit' | 'error';
  cost?: number;
  edges?: number;
  steps?: number;
  states?: number;
  timeMs?: number;
  error?: string;
}

export function summarize(run: RunState): RowSummary {
  const r = run.result;
  if (!r.ok) return { status: 'error', error: r.error };
  const trace = run.trace!;
  const base = { steps: r.iterations, states: new Set(r.steps.map((s) => trace.state(s))).size, timeMs: r.timeMs };
  if (r.found) return { ...base, status: 'found', cost: trace.solutionCost, edges: trace.solutionPath!.length - 1 };
  return { ...base, status: r.limitReached ? 'limit' : 'none' };
}

/** Lowest cost found, to compare the others with. */
export function bestCost(rows: RunState[]): number | undefined {
  const costs = rows.map((r) => summarize(r).cost).filter((c): c is number => c !== undefined);
  return costs.length ? Math.min(...costs) : undefined;
}

/** How much more a cost is than the best one, as text ("+12%"), or undefined when it is the best. */
export function extraCost(cost: number, best: number): string | undefined {
  if (cost - best <= 1e-9 * Math.max(1, Math.abs(best))) return undefined;
  if (best <= 0) return `+${+(cost - best).toFixed(2)}`;
  const pct = ((cost - best) / best) * 100;
  return `+${pct < 1 ? pct.toFixed(1) : Math.round(pct)}%`;
}

/** Colours of the paths drawn together on a grid. */
export const PATH_COLORS = ['#2b6cb0', '#2f855a', '#c05621', '#6b46c1', '#b83280', '#2c7a7b', '#975a16', '#4a5568'];
