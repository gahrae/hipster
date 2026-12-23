import { formatGrid, gridToGraph, parseGrid } from './grid.ts';
import { type GraphModel, NAME_PATTERN, emptyModel } from './model.ts';
import { formatPuzzle, parsePuzzle, puzzleToModel } from './puzzle.ts';
import { formatQueens, parseQueens, queensToModel } from './queens.ts';
import { formatTextProblem, isTextKind, parseTextProblem, textToModel } from './textproblem.ts';

/**
 * Text notation of a graph problem, one item per line:
 *
 *   undirected            (or: directed)
 *   A -- B 4              (undirected edge with weight 4; the weight is optional, 1 by default)
 *   B -> C 2              (directed edge)
 *   node D                (a node without edges)
 *   start A
 *   goal C
 *   heuristic distance    (none, distance or table)
 *   h A 5                 (heuristic table value)
 *   pos A 120 40          (position on the canvas)
 *   objectives time toll  (multiobjective: each edge has two costs, "A -- B 7 1")
 *   # comment
 *
 * or a grid (see grid.ts):
 *
 *   grid 8                (moves: 4 or 8)
 *   heuristic distance
 *   S..X....
 *   .2.X..G.
 *
 * or a sliding puzzle (see puzzle.ts):
 *
 *   puzzle 3              (size: 3 for the 8-puzzle, 4 for the 15-puzzle)
 *   heuristic manhattan   (none, misplaced or manhattan)
 *   start 867/254/3_1
 *   goal 123/456/78_
 *
 * or N-Queens (see queens.ts), for local search:
 *
 *   queens 8
 *   start 0 0 0 0 0 0 0 0 (column of the queen of each row)
 *   seed 1                (random numbers of the stochastic algorithms)
 *
 * or a problem written as text (see textproblem.ts): a line with its kind (machine, planning, sokoban,
 * sudoku, tsp, alignment or mapf), "option name value" lines, and the problem.
 */

export interface Diagnostic {
  /** 1-based line number. */
  line: number;
  severity: 'error' | 'warning';
  message: string;
}

export interface ParseResult {
  model: GraphModel;
  diagnostics: Diagnostic[];
}

const KEYWORDS = ['directed', 'undirected', 'node', 'start', 'goal', 'heuristic', 'h', 'pos', 'objectives'];

/** Names of the two costs of a multiobjective graph: they become Java fields in the generated code. */
export const OBJECTIVE_NAME = /^[a-z][A-Za-z0-9]*$/;

export function parseNotation(text: string): ParseResult {
  const lines = text.split(/\r?\n/);
  // A grid starts with "grid 4" or "grid 8" (after comments and blank lines)
  const header = lines.findIndex((l) => l.replace(/#.*/, '').trim() !== '');
  if (header >= 0 && /^\s*grid\b/.test(lines[header])) {
    const words = lines[header].replace(/#.*/, '').trim().split(/\s+/);
    const r = parseGrid(lines, header + 1, words.length === 2 ? words[1] : '');
    return { model: r.grid ? gridToGraph(r.grid) : emptyModel(), diagnostics: r.diagnostics };
  }
  const headerWord = header >= 0 ? lines[header].replace(/#.*/, '').trim() : '';
  if (isTextKind(headerWord)) {
    const r = parseTextProblem(lines, header, headerWord);
    return { model: r.problem ? textToModel(r.problem) : emptyModel(), diagnostics: r.diagnostics };
  }
  if (header >= 0 && /^\s*queens\b/.test(lines[header])) {
    const words = lines[header].replace(/#.*/, '').trim().split(/\s+/);
    const r = parseQueens(lines, header + 1, words.length === 2 ? words[1] : '');
    return { model: r.queens ? queensToModel(r.queens) : emptyModel(), diagnostics: r.diagnostics };
  }
  if (header >= 0 && /^\s*puzzle\b/.test(lines[header])) {
    const words = lines[header].replace(/#.*/, '').trim().split(/\s+/);
    const r = parsePuzzle(lines, header + 1, words.length === 2 ? words[1] : '');
    return { model: r.puzzle ? puzzleToModel(r.puzzle) : emptyModel(), diagnostics: r.diagnostics };
  }
  const model = emptyModel();
  const diagnostics: Diagnostic[] = [];
  const nodeIndex = new Map<string, number>();
  let directedLine = 0;
  let heuristicSet = false;
  let objectivesLine = 0;
  const edgeOps: { op: string; line: number }[] = [];

  const error = (line: number, message: string) => diagnostics.push({ line, severity: 'error', message });

  const addNode = (name: string, line: number): boolean => {
    if (!NAME_PATTERN.test(name)) {
      error(line, `Invalid name '${name}': use letters, digits, '_' and '.'`);
      return false;
    }
    if (!nodeIndex.has(name)) {
      nodeIndex.set(name, model.nodes.length);
      model.nodes.push({ name });
    }
    return true;
  };

  const number = (token: string, line: number, what: string): number | undefined => {
    const value = Number(token);
    if (token.trim() === '' || !Number.isFinite(value)) {
      error(line, `${what} must be a number, not '${token}'`);
      return undefined;
    }
    return value;
  };

  lines.forEach((raw, i) => {
    const line = i + 1;
    const content = raw.replace(/#.*/, '').trim();
    if (!content) return;
    const t = content.split(/\s+/);

    // Edges: A -- B [w], A -> B [w], A <- B [w], and A -- B w1 w2 with two costs
    if (t.length >= 3 && (t[1] === '--' || t[1] === '->' || t[1] === '<-')) {
      if (t.length > 5) {
        error(line, 'An edge is written "A -- B 4": two nodes and an optional weight');
        return;
      }
      const weight = t.length >= 4 ? number(t[3], line, 'The weight') : 1;
      if (weight === undefined) return;
      const weight2 = t.length === 5 ? number(t[4], line, 'The second cost') : undefined;
      if (t.length === 5 && weight2 === undefined) return;
      const [from, to] = t[1] === '<-' ? [t[2], t[0]] : [t[0], t[2]];
      if (!addNode(from, line) || !addNode(to, line)) return;
      model.edges.push(weight2 === undefined ? { from, to, weight } : { from, to, weight, weight2 });
      edgeOps.push({ op: t[1], line });
      return;
    }
    if (t.some((token) => /^[^-<>]+(--|->|<-)/.test(token) || /(--|->|<-)[^-<>]+$/.test(token))) {
      error(line, 'Put spaces around the edge operator, as in "A -- B 4"');
      return;
    }

    const keyword = t[0];
    switch (keyword) {
      case 'directed':
      case 'undirected':
        if (t.length !== 1) return error(line, `'${keyword}' takes no values`);
        if (directedLine) {
          return error(line, `The graph type was already set on line ${directedLine}`);
        }
        model.directed = keyword === 'directed';
        directedLine = line;
        return;
      case 'objectives':
        if (t.length !== 3 || !OBJECTIVE_NAME.test(t[1]) || !OBJECTIVE_NAME.test(t[2]) || t[1] === t[2]) {
          return error(line, 'Write "objectives time toll": the names of the two costs (letters and digits, starting with a lowercase letter)');
        }
        model.objectives = [t[1], t[2]];
        objectivesLine = line;
        return;
      case 'node':
        if (t.length !== 2) return error(line, 'Write "node NAME"');
        addNode(t[1], line);
        return;
      case 'start':
      case 'goal':
        if (t.length !== 2) return error(line, `Write "${keyword} NAME"`);
        if (addNode(t[1], line)) model[keyword] = t[1];
        return;
      case 'heuristic':
        if (t.length !== 2 || !['none', 'distance', 'table'].includes(t[1])) {
          return error(line, 'Write "heuristic none", "heuristic distance" or "heuristic table"');
        }
        model.heuristic = t[1] as GraphModel['heuristic'];
        heuristicSet = true;
        return;
      case 'h': {
        if (t.length !== 3) return error(line, 'Write "h NAME VALUE"');
        const value = number(t[2], line, 'The heuristic value');
        if (value === undefined || !addNode(t[1], line)) return;
        model.table[t[1]] = value;
        return;
      }
      case 'pos': {
        if (t.length !== 4) return error(line, 'Write "pos NAME X Y"');
        const x = number(t[2], line, 'X');
        const y = number(t[3], line, 'Y');
        if (x === undefined || y === undefined || !addNode(t[1], line)) return;
        const node = model.nodes[nodeIndex.get(t[1])!];
        node.x = x;
        node.y = y;
        return;
      }
      default: {
        const close = KEYWORDS.find((k) => k.length > 1 && distance(k, keyword.toLowerCase()) <= 2);
        if ((t.length === 3 || t.length === 4) && /^[^A-Za-z0-9_.]+$/.test(t[1])) {
          return error(line, `Unknown edge operator '${t[1]}': use -- (undirected) or -> (directed)`);
        }
        return error(line, `Unknown line${close ? ` (did you mean '${close}'?)` : ''}. Edges are written "A -- B 4"`);
      }
    }
  });

  if (!heuristicSet && Object.keys(model.table).length > 0) model.heuristic = 'table';
  for (const { op, line } of edgeOps) {
    if (model.directed && op === '--') {
      error(line, 'This graph is directed: use -> for its edges (or write "undirected")');
    } else if (!model.directed && op !== '--') {
      error(line, 'This graph is undirected: use -- for its edges (or write "directed" at the top)');
    }
  }
  model.edges.forEach((e, i) => {
    const line = edgeOps[i].line;
    if (model.objectives && e.weight2 === undefined) {
      error(line, `This graph has two costs (${model.objectives.join(' and ')}): write both, as in "A -- B 7 1"`);
    } else if (!model.objectives && e.weight2 !== undefined) {
      error(line, 'Two costs need an "objectives" line naming them, like "objectives time toll"');
    }
  });
  if (model.objectives && model.heuristic !== 'none') {
    error(objectivesLine, 'Multiobjective search uses no heuristic: remove the heuristic lines');
  }
  diagnostics.sort((a, b) => a.line - b.line);
  return { model, diagnostics };
}

/** Edit distance, for the suggestions. */
function distance(a: string, b: string): number {
  const d = Array.from({ length: a.length + 1 }, (_, i) => [i, ...Array(b.length).fill(0)]);
  for (let j = 1; j <= b.length; j++) d[0][j] = j;
  for (let i = 1; i <= a.length; i++) {
    for (let j = 1; j <= b.length; j++) {
      d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    }
  }
  return d[a.length][b.length];
}

export function formatNumber(value: number): string {
  return Number.isInteger(value) ? String(value) : String(Number(value.toPrecision(12)));
}

export function formatNotation(model: GraphModel): string {
  if (model.grid) return formatGrid(model.grid);
  if (model.puzzle) return formatPuzzle(model.puzzle);
  if (model.queens) return formatQueens(model.queens);
  if (model.text) return formatTextProblem(model.text);
  const out: string[] = [model.directed ? 'directed' : 'undirected'];
  if (model.objectives) out.push(`objectives ${model.objectives.join(' ')}`);
  if (model.start) out.push(`start ${model.start}`);
  if (model.goal) out.push(`goal ${model.goal}`);
  if (model.heuristic !== 'none') out.push(`heuristic ${model.heuristic}`);
  const op = model.directed ? '->' : '--';
  if (model.edges.length) out.push('');
  for (const e of model.edges) {
    out.push(model.objectives
      ? `${e.from} ${op} ${e.to} ${formatNumber(e.weight)} ${formatNumber(e.weight2 ?? 1)}`
      : `${e.from} ${op} ${e.to}${e.weight === 1 ? '' : ' ' + formatNumber(e.weight)}`);
  }
  const inEdges = new Set(model.edges.flatMap((e) => [e.from, e.to]));
  const lonely = model.nodes.filter((n) => !inEdges.has(n.name) && n.x === undefined);
  if (lonely.length) out.push('');
  for (const n of lonely) out.push(`node ${n.name}`);
  const table = model.nodes.filter((n) => n.name in model.table);
  if (table.length) out.push('');
  for (const n of table) out.push(`h ${n.name} ${formatNumber(model.table[n.name])}`);
  const placed = model.nodes.filter((n) => n.x !== undefined && n.y !== undefined);
  if (placed.length) out.push('');
  for (const n of placed) out.push(`pos ${n.name} ${Math.round(n.x!)} ${Math.round(n.y!)}`);
  return out.join('\n') + '\n';
}
