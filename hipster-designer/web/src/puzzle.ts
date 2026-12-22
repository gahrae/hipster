import type { GraphModel } from './model.ts';
import type { Diagnostic } from './notation.ts';

/**
 * Sliding puzzle (the 8-puzzle on a 3 x 3 board, the 15-puzzle on 4 x 4). A state is a board
 * written row by row, rows separated by '/', with '_' for the blank: "123/4_6/758". A move slides
 * a tile next to the blank into it and costs 1. The state space is too big to draw, so the page
 * shows boards instead of a graph.
 */
export type PuzzleHeuristic = 'none' | 'misplaced' | 'manhattan';

export interface PuzzleModel {
  size: number;
  start: string;
  goal: string;
  heuristic: PuzzleHeuristic;
}

export const PUZZLE_SIZES = [2, 3, 4];
export const TILES = '123456789ABCDEF';
export const BLANK = '_';

/** Tiles in order with the blank last. */
export function solvedBoard(size: number): string {
  const cells = TILES.slice(0, size * size - 1) + BLANK;
  return toBoard(cells.split(''), size);
}

export function cellsOf(board: string): string[] {
  return board.replace(/\//g, '').split('');
}

export function toBoard(cells: string[], size: number): string {
  const rows: string[] = [];
  for (let r = 0; r < size; r++) rows.push(cells.slice(r * size, (r + 1) * size).join(''));
  return rows.join('/');
}

/** Problem with a board, if any (undefined when the board is valid). */
export function checkBoard(board: string, size: number): string | undefined {
  const rows = board.split('/');
  if (rows.length !== size || rows.some((r) => r.length !== size)) {
    return `A board has ${size} rows of ${size} cells separated by '/', like ${solvedBoard(size)}`;
  }
  const expected = (TILES.slice(0, size * size - 1) + BLANK).split('').sort().join('');
  if (cellsOf(board).sort().join('') !== expected) {
    return `A board has the tiles ${TILES.slice(0, size * size - 1).split('').join(' ')} once each, and one blank (_)`;
  }
  return undefined;
}

const DIRECTIONS = [[-1, 0], [1, 0], [0, -1], [0, 1]];

/** Boards reached in one move, in the order of the Java code: the blank moves up, down, left, right. */
export function moves(board: string): string[] {
  const n = board.indexOf('/');
  const cells = cellsOf(board);
  const blank = cells.indexOf(BLANK);
  const row = Math.floor(blank / n);
  const col = blank % n;
  const result: string[] = [];
  for (const [dr, dc] of DIRECTIONS) {
    const r = row + dr;
    const c = col + dc;
    if (r < 0 || c < 0 || r >= n || c >= n) continue;
    const next = [...cells];
    next[blank] = next[r * n + c];
    next[r * n + c] = BLANK;
    result.push(toBoard(next, n));
  }
  return result;
}

/** Slides the tile of a cell into the blank, if it is next to it. */
export function slide(board: string, cell: number): string | undefined {
  const n = board.indexOf('/');
  const cells = cellsOf(board);
  const blank = cells.indexOf(BLANK);
  const near = Math.abs(Math.floor(blank / n) - Math.floor(cell / n)) + Math.abs((blank % n) - (cell % n)) === 1;
  if (!near) return undefined;
  [cells[blank], cells[cell]] = [cells[cell], cells[blank]];
  return toBoard(cells, n);
}

/** Same computation as PuzzleBoards.distance in Java (and the generated code). */
export function distance(a: string, b: string, heuristic: PuzzleHeuristic): number {
  if (heuristic === 'none') return 0;
  const x = cellsOf(a);
  const y = cellsOf(b);
  const n = a.indexOf('/');
  let d = 0;
  x.forEach((tile, i) => {
    if (tile === BLANK) return;
    const j = y.indexOf(tile);
    if (heuristic === 'misplaced') {
      if (i !== j) d++;
    } else {
      d += Math.abs(Math.floor(i / n) - Math.floor(j / n)) + Math.abs((i % n) - (j % n));
    }
  });
  return d;
}

/**
 * Whether the goal can be reached: every move swaps the blank with a tile, so the parity of the
 * permutation between the boards must equal the parity of the distance the blank travels.
 */
export function solvable(start: string, goal: string): boolean {
  const a = cellsOf(start);
  const b = cellsOf(goal);
  const n = start.indexOf('/');
  const perm = a.map((tile) => b.indexOf(tile));
  let swaps = 0;
  const seen = new Array(perm.length).fill(false);
  for (let i = 0; i < perm.length; i++) {
    if (seen[i]) continue;
    let len = 0;
    for (let j = i; !seen[j]; j = perm[j]) {
      seen[j] = true;
      len++;
    }
    swaps += len - 1;
  }
  const i = a.indexOf(BLANK);
  const j = b.indexOf(BLANK);
  const blankMoves = Math.abs(Math.floor(i / n) - Math.floor(j / n)) + Math.abs((i % n) - (j % n));
  return swaps % 2 === blankMoves % 2;
}

/** A board some random moves away from the goal (so it can always be solved). */
export function shuffled(goal: string, count: number, random: () => number = Math.random): string {
  let board = goal;
  let previous: string | undefined;
  for (let i = 0; i < count; i++) {
    const options = moves(board).filter((m) => m !== previous);
    previous = board;
    board = options[Math.floor(random() * options.length)];
  }
  return board;
}

/** The problem searched: no nodes or edges, the boards are the states. */
export function puzzleToModel(puzzle: PuzzleModel): GraphModel {
  return { directed: true, nodes: [], edges: [], heuristic: 'none', table: {}, puzzle, start: puzzle.start, goal: puzzle.goal };
}

export function emptyPuzzle(size = 3): PuzzleModel {
  return { size, start: shuffled(solvedBoard(size), 20), goal: solvedBoard(size), heuristic: 'manhattan' };
}

export function formatPuzzle(p: PuzzleModel): string {
  return `puzzle ${p.size}\nheuristic ${p.heuristic}\nstart ${p.start}\ngoal ${p.goal}\n`;
}

/** Reads the lines after "puzzle N": heuristic, start and goal. */
export function parsePuzzle(lines: string[], from: number, sizeText: string): { puzzle?: PuzzleModel; diagnostics: Diagnostic[] } {
  const diagnostics: Diagnostic[] = [];
  const error = (line: number, message: string) => diagnostics.push({ line, severity: 'error', message });
  const size = Number(sizeText);
  if (!PUZZLE_SIZES.includes(size)) {
    error(from, 'Write "puzzle 3" (the 8-puzzle), "puzzle 4" (the 15-puzzle) or "puzzle 2"');
    return { diagnostics };
  }
  const puzzle: PuzzleModel = { size, start: '', goal: solvedBoard(size), heuristic: 'none' };
  for (let i = from; i < lines.length; i++) {
    const line = i + 1;
    const t = lines[i].replace(/#.*/, '').trim().split(/\s+/).filter(Boolean);
    if (!t.length) continue;
    if (t[0] === 'heuristic') {
      if (t.length !== 2 || !['none', 'misplaced', 'manhattan'].includes(t[1])) {
        error(line, 'Write "heuristic none", "heuristic misplaced" or "heuristic manhattan"');
      } else {
        puzzle.heuristic = t[1] as PuzzleHeuristic;
      }
    } else if (t[0] === 'start' || t[0] === 'goal') {
      if (t.length !== 2) {
        error(line, `Write "${t[0]} ${solvedBoard(size)}": the rows of the board separated by '/', _ for the blank`);
        continue;
      }
      const problem = checkBoard(t[1], size);
      if (problem) error(line, problem);
      else puzzle[t[0] as 'start' | 'goal'] = t[1];
    } else {
      error(line, 'Unknown line: a puzzle has "heuristic", "start" and "goal" lines');
    }
  }
  if (!puzzle.start && !diagnostics.length) error(from, `The puzzle needs a start board, like "start ${shuffled(solvedBoard(size), 10, () => 0.3)}"`);
  return { puzzle: diagnostics.length ? undefined : puzzle, diagnostics };
}
