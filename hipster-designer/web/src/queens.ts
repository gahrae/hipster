import type { GraphModel } from './model.ts';
import type { Diagnostic } from './notation.ts';

/**
 * N-Queens, solved with local search: a board has one queen per row, and a move puts a queen in
 * another column of its row. The score to minimize is the number of pairs of queens that attack
 * each other. States are written as the column of each row's queen, separated by commas: "1,3,0,2".
 */
export interface QueensModel {
  size: number;
  /** Column of the queen of each row, from 0. */
  start: number[];
  /** Seed of the random numbers (stochastic algorithms, random restarts). */
  seed: number;
}

export const MIN_QUEENS = 4;
export const MAX_QUEENS = 20;

export function boardState(queens: number[]): string {
  return queens.join(',');
}

export function parseState(state: string): number[] {
  return state.split(',').map(Number);
}

/** Pairs of queens in the same column or diagonal (same computation as QueensBoards.java). */
export function conflicts(queens: number[]): number {
  let pairs = 0;
  for (let i = 0; i < queens.length; i++) {
    for (let j = i + 1; j < queens.length; j++) {
      if (queens[i] === queens[j] || Math.abs(queens[i] - queens[j]) === j - i) pairs++;
    }
  }
  return pairs;
}

/** Rows whose queen is attacked by another one. */
export function attackedRows(queens: number[]): Set<number> {
  const rows = new Set<number>();
  for (let i = 0; i < queens.length; i++) {
    for (let j = i + 1; j < queens.length; j++) {
      if (queens[i] === queens[j] || Math.abs(queens[i] - queens[j]) === j - i) {
        rows.add(i);
        rows.add(j);
      }
    }
  }
  return rows;
}

export function randomQueens(size: number, random: () => number = Math.random): number[] {
  return Array.from({ length: size }, () => Math.floor(random() * size));
}

export function emptyQueens(size = 8): QueensModel {
  return { size, start: randomQueens(size), seed: 1 };
}

/** Same number of queens, keeping the columns that still fit. */
export function resizeQueens(q: QueensModel, size: number): QueensModel {
  const start = Array.from({ length: size }, (_, i) => Math.min(q.start[i] ?? 0, size - 1));
  return { ...q, size, start };
}

export function queensToModel(queens: QueensModel): GraphModel {
  return { directed: true, nodes: [], edges: [], heuristic: 'none', table: {}, queens, start: boardState(queens.start) };
}

export function formatQueens(q: QueensModel): string {
  return `queens ${q.size}\nstart ${q.start.join(' ')}\nseed ${q.seed}\n`;
}

/** Reads the lines after "queens N": start (a column for each row) and seed. */
export function parseQueens(lines: string[], from: number, sizeText: string): { queens?: QueensModel; diagnostics: Diagnostic[] } {
  const diagnostics: Diagnostic[] = [];
  const error = (line: number, message: string) => diagnostics.push({ line, severity: 'error', message });
  const size = Number(sizeText);
  if (!Number.isInteger(size) || size < MIN_QUEENS || size > MAX_QUEENS) {
    error(from, `Write "queens 8": the number of queens, from ${MIN_QUEENS} to ${MAX_QUEENS}`);
    return { diagnostics };
  }
  const q: QueensModel = { size, start: [], seed: 1 };
  for (let i = from; i < lines.length; i++) {
    const line = i + 1;
    const t = lines[i].replace(/#.*/, '').trim().split(/\s+/).filter(Boolean);
    if (!t.length) continue;
    if (t[0] === 'start') {
      const cols = t.slice(1).map(Number);
      if (cols.length !== size || cols.some((c) => !Number.isInteger(c) || c < 0 || c >= size)) {
        error(line, `Write "start" and the column of the queen of each row: ${size} numbers from 0 to ${size - 1}`);
      } else {
        q.start = cols;
      }
    } else if (t[0] === 'seed') {
      const seed = Number(t[1]);
      if (t.length !== 2 || !Number.isSafeInteger(seed)) error(line, 'Write "seed 1": a whole number for the random numbers');
      else q.seed = seed;
    } else {
      error(line, 'Unknown line: N-Queens has "start" and "seed" lines');
    }
  }
  if (!q.start.length && !diagnostics.length) error(from, `Write the start board, like "start ${Array(size).fill(0).join(' ')}"`);
  return { queens: diagnostics.length ? undefined : q, diagnostics };
}
