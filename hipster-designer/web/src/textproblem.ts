import type { GraphModel } from './model.ts';
import { emptyModel } from './model.ts';
import type { Diagnostic } from './notation.ts';

/**
 * Problems written as text and run by the classes of hipster-core (StateMachine, StripsProblem, Sokoban,
 * Sudoku, TravellingSalesman, SequenceAlignment, AgentGrid with ConflictBasedSearch or JointProblem). The
 * notation is a header line with the kind, "option name value" lines, and the problem's own text:
 *
 *   sokoban
 *   option deadlocks true
 *   #######
 *   #.@ $ #
 *   #######
 *
 * The browser only checks what its views need (the board of a Sokoban level, the cells of a Sudoku...);
 * the Java runtime reads the problem when it runs, and reports its errors with the line.
 */
export type TextKind = 'machine' | 'planning' | 'sokoban' | 'sudoku' | 'tsp' | 'alignment' | 'mapf';

export const TEXT_KINDS: TextKind[] = ['machine', 'planning', 'sokoban', 'sudoku', 'tsp', 'alignment', 'mapf'];

export interface TextProblem {
  kind: TextKind;
  /** Problem text: the lines after the header, without the options. */
  body: string;
  options: Record<string, string>;
  /** Line of the text where the body starts (0-based), for the diagnostics. */
  bodyLine?: number;
}

export interface OptionDef {
  name: string;
  label: string;
  /** Values of a choice ([value, label]); none for a number. */
  choices?: [string, string][];
  default: string;
  help: string;
}

/** Algorithms that search a path in a SearchProblem: all the problems written as text can use them. */
export const PATH_ALGORITHMS = ['bfs', 'dfs', 'dls', 'iddfs', 'dijkstra', 'bellmanford', 'astar', 'wastar', 'gbfs', 'beam',
  'idastar', 'rbfs', 'smastar', 'fringe', 'dfbnb'];
export const LOCAL_ALGORITHMS = ['hillclimbing', 'enforcedhc', 'stochastichc', 'firstchoicehc', 'randomrestart', 'tabu', 'annealing'];

export interface KindInfo {
  kind: TextKind;
  label: string;
  /** Java class of hipster-core that reads the problem. */
  javaClass: string;
  options: OptionDef[];
  /** Name of the heuristic option. */
  heuristicOption?: string;
  /** The heuristic values that never overestimate. */
  admissible: string[];
  /** Text of a new problem of this kind. */
  template: string;
  /** Lines starting with # are comments that the Java class doesn't read (they are removed before it runs). */
  stripComments: boolean;
}

const ON_OFF = (label: string): [string, string][] => [['on', label], ['none', 'none (0)']];

export const KINDS: Record<TextKind, KindInfo> = {
  machine: {
    kind: 'machine', label: 'state machine', javaClass: 'StateMachine', stripComments: false,
    options: [], admissible: ['on', 'none'],
    template: '# A counter: reach 10 from 1 by adding 1 or 3, or doubling.\nmachine\nvar x 0..20\nstart x=1\ngoal x == 10\naction inc: -> x = x + 1\naction add3: -> x = x + 3\naction double: -> x = 2 * x\n',
  },
  planning: {
    kind: 'planning', label: 'planning (STRIPS)', javaClass: 'StripsProblem', stripComments: false,
    heuristicOption: 'heuristic', admissible: ['none', 'max'],
    options: [{
      name: 'heuristic', label: 'Heuristic', default: 'max',
      choices: [['none', 'none (0)'], ['goalcount', 'goal count'], ['max', 'h_max (admissible)'], ['add', 'h_add'], ['ff', 'h_FF']],
      help: 'Domain-independent heuristics computed on the relaxed problem (delete lists ignored). h_max never overestimates; goal count, h_add and h_FF are better informed but can overestimate.',
    }],
    template: '# Swap the two blocks: a is on b, put b on a.\nplanning\nobjects block: a b\ninit on(a,b) ontable(b) clear(a) handempty\ngoal on(b,a)\naction pickup(?x - block)\n  pre clear(?x) ontable(?x) handempty\n  add holding(?x)\n  del clear(?x) ontable(?x) handempty\naction putdown(?x - block)\n  pre holding(?x)\n  add ontable(?x) clear(?x) handempty\n  del holding(?x)\naction stack(?x - block, ?y - block)\n  pre holding(?x) clear(?y) ?x != ?y\n  add on(?x,?y) clear(?x) handempty\n  del holding(?x) clear(?y)\naction unstack(?x - block, ?y - block)\n  pre on(?x,?y) clear(?x) handempty ?x != ?y\n  add holding(?x) clear(?y)\n  del on(?x,?y) clear(?x) handempty\n',
  },
  sokoban: {
    kind: 'sokoban', label: 'Sokoban', javaClass: 'Sokoban', stripComments: false,
    heuristicOption: 'heuristic', admissible: ['on', 'none'],
    options: [
      { name: 'heuristic', label: 'Heuristic', default: 'on', choices: ON_OFF('box distances'), help: 'Sum of the distances of the boxes to their nearest goal: never more than the pushes left.' },
      { name: 'deadlocks', label: 'Prune dead ends', default: 'true', choices: [['true', 'boxes in corners'], ['false', 'no']], help: "Don't generate states with a box stuck in a corner that isn't a goal: it can never be moved again." },
    ],
    template: 'sokoban\n#######\n#     #\n# $@$ #\n#.   .#\n#######\n',
  },
  sudoku: {
    kind: 'sudoku', label: 'Sudoku (constraints)', javaClass: 'Sudoku', stripComments: true,
    heuristicOption: 'heuristic', admissible: ['on', 'none'],
    options: [
      { name: 'mrv', label: 'Cell order', default: 'true', choices: [['true', 'fewest values first (MRV)'], ['false', 'row by row']], help: 'Which empty cell each step fills.' },
      { name: 'forward', label: 'Forward checking', default: 'true', choices: [['true', 'yes'], ['false', 'no']], help: "Don't try a value that leaves another empty cell without values." },
      { name: 'heuristic', label: 'Heuristic', default: 'on', choices: ON_OFF('empty cells'), help: 'The number of empty cells: exactly the steps left on any path.' },
    ],
    template: 'sudoku\n1...\n..2.\n.3..\n...4\n',
  },
  tsp: {
    kind: 'tsp', label: 'travelling salesman', javaClass: 'TravellingSalesman', stripComments: true,
    heuristicOption: 'heuristic', admissible: ['on', 'none'],
    options: [
      { name: 'formulation', label: 'Formulation', default: 'path', choices: [['path', 'path: build the tour city by city'], ['tour', 'local search: improve a full tour']], help: 'Exact search over partial tours, or local search with 2-opt moves (reverse a part of the tour).' },
      { name: 'heuristic', label: 'Heuristic', default: 'on', choices: ON_OFF('minimum spanning tree'), help: 'Weight of a minimum spanning tree of the cities left: never more than the rest of the tour.' },
      { name: 'seed', label: 'Seed', default: '1', help: 'Random numbers of the stochastic local searches.' },
    ],
    template: '# name x y\ntsp\nA 0 0\nB 40 10\nC 70 40\nD 50 80\nE 10 60\n',
  },
  alignment: {
    kind: 'alignment', label: 'sequence alignment', javaClass: 'SequenceAlignment', stripComments: true,
    heuristicOption: 'heuristic', admissible: ['on', 'none'],
    options: [
      { name: 'mismatch', label: 'Mismatch cost', default: '1', help: 'Cost of aligning two different characters.' },
      { name: 'gap', label: 'Gap cost', default: '1', help: 'Cost of aligning a character with a gap.' },
      { name: 'heuristic', label: 'Heuristic', default: 'on', choices: ON_OFF('gaps needed'), help: 'gap × the difference of the lengths left: never more than the cost left.' },
    ],
    template: 'alignment\nGATTACA\nGCATGCU\n',
  },
  mapf: {
    kind: 'mapf', label: 'multi-agent paths', javaClass: 'AgentGrid', stripComments: true,
    heuristicOption: 'heuristic', admissible: ['on', 'none'],
    options: [
      { name: 'heuristic', label: 'Heuristic', default: 'on', choices: ON_OFF('sum of distances'), help: 'Joint search: the sum of the distances of the agents to their goals, ignoring the others.' },
    ],
    template: '# a, b: starts of the agents; A, B: their goals\nmapf\na..B\n.##.\nb..A\n',
  },
};

export function isTextKind(word: string): word is TextKind {
  return (TEXT_KINDS as string[]).includes(word);
}

export function option(p: TextProblem, name: string): string {
  return p.options[name] ?? KINDS[p.kind].options.find((o) => o.name === name)?.default ?? '';
}

/** Ids of the algorithms that can run on a problem. */
export function textAlgorithms(p: TextProblem): string[] {
  if (p.kind === 'tsp' && option(p, 'formulation') === 'tour') return LOCAL_ALGORITHMS;
  if (p.kind === 'mapf') return [...PATH_ALGORITHMS, 'cbs'];
  return PATH_ALGORITHMS;
}

/** Whether a heuristic algorithm gets a heuristic (the problem's, or the option chosen). */
export function hasHeuristic(p: TextProblem): boolean {
  if (p.kind === 'machine') return /^\s*heuristic\b/m.test(p.body);
  const name = KINDS[p.kind].heuristicOption;
  return name !== undefined && option(p, name) !== 'none';
}

/** Whether the heuristic, when used, never overestimates (for the machine, as far as the designer knows). */
export function admissibleHeuristic(p: TextProblem): boolean {
  const name = KINDS[p.kind].heuristicOption;
  return name === undefined || KINDS[p.kind].admissible.includes(option(p, name));
}

/** The text the Java class reads: the body, without the comment lines for the kinds that don't have comments. */
export function runtimeBody(p: TextProblem): string {
  const lines = p.body.split(/\r?\n/);
  const kept = KINDS[p.kind].stripComments ? lines.filter((l) => !l.trim().startsWith('#')) : lines;
  while (kept.length && kept[kept.length - 1].trim() === '') kept.pop();
  while (kept.length && kept[0].trim() === '') kept.shift();
  return kept.join('\n');
}

export function textToModel(p: TextProblem): GraphModel {
  return { ...emptyModel(), text: p };
}

export function formatTextProblem(p: TextProblem): string {
  const out: string[] = [p.kind];
  for (const o of KINDS[p.kind].options) {
    if (p.options[o.name] !== undefined) out.push(`option ${o.name} ${p.options[o.name]}`);
  }
  return out.join('\n') + '\n' + p.body.replace(/\n*$/, '\n');
}

/** Reads the notation from the header line on. */
export function parseTextProblem(lines: string[], header: number, kind: TextKind): { problem?: TextProblem; diagnostics: Diagnostic[] } {
  const diagnostics: Diagnostic[] = [];
  const info = KINDS[kind];
  const options: Record<string, string> = {};
  let i = header + 1;
  for (; i < lines.length; i++) {
    const m = /^\s*option\s+(\S+)\s+(\S+)\s*(?:#.*)?$/.exec(lines[i]);
    if (!m) {
      if (/^\s*option\b/.test(lines[i])) diagnostics.push({ line: i + 1, severity: 'error', message: 'Write "option name value"' });
      else break;
      continue;
    }
    const def = info.options.find((o) => o.name === m[1]);
    if (!def) {
      diagnostics.push({ line: i + 1, severity: 'error', message: `Unknown option '${m[1]}'${info.options.length ? ` (options: ${info.options.map((o) => o.name).join(', ')})` : ''}` });
    } else if (def.choices && !def.choices.some(([v]) => v === m[2])) {
      diagnostics.push({ line: i + 1, severity: 'error', message: `'${m[2]}' is not a value of ${m[1]} (${def.choices.map(([v]) => v).join(', ')})` });
    } else if (!def.choices && !Number.isFinite(Number(m[2]))) {
      diagnostics.push({ line: i + 1, severity: 'error', message: `${m[1]} needs a number` });
    } else {
      options[m[1]] = m[2];
    }
  }
  const body = lines.slice(i).join('\n');
  const problem: TextProblem = { kind, body, options, bodyLine: i };
  diagnostics.push(...checkBody(problem));
  // The line is only for the diagnostics: the model is the same wherever the problem starts
  delete problem.bodyLine;
  return { problem: diagnostics.some((d) => d.severity === 'error') ? undefined : problem, diagnostics };
}

/** Lines of the body with their line number in the text (1-based), skipping comments if the kind has none. */
function bodyLines(p: TextProblem): { text: string; line: number }[] {
  const start = (p.bodyLine ?? 0) + 1;
  return p.body.split(/\r?\n/).map((text, i) => ({ text, line: start + i }))
    .filter((l) => l.text.trim() !== '' && !(KINDS[p.kind].stripComments && l.text.trim().startsWith('#')));
}

function checkBody(p: TextProblem): Diagnostic[] {
  const line = (p.bodyLine ?? 0) + 1;
  const error = (message: string, at = line): Diagnostic[] => [{ line: at, severity: 'error', message }];
  try {
    switch (p.kind) {
      case 'sokoban': parseSokoban(runtimeBody(p)); break;
      case 'sudoku': parseSudoku(runtimeBody(p)); break;
      case 'tsp': {
        for (const l of bodyLines(p)) {
          if (!/^\s*[A-Za-z0-9_]+\s+-?\d+(\.\d+)?\s+-?\d+(\.\d+)?\s*$/.test(l.text)) return error('Write a city as "name x y"', l.line);
        }
        const cities = parseCities(runtimeBody(p));
        if (cities.length < 3) return error('Add at least 3 cities ("name x y")');
        if (cities.length > 11 && option(p, 'formulation') === 'path') {
          return [{ line, severity: 'warning', message: `${cities.length} cities: the exact search can take very long. Try the local search formulation.` }];
        }
        break;
      }
      case 'alignment': {
        const lines = bodyLines(p);
        if (lines.length !== 2) return error('Write the two sequences, one per line');
        for (const l of lines) if (/[\s/-]/.test(l.text.trim())) return error('A sequence has no spaces, / or -', l.line);
        break;
      }
      case 'mapf': parseAgents(runtimeBody(p)); break;
      default:
        if (runtimeBody(p).trim() === '') return error('The problem is empty');
    }
  } catch (e) {
    return error((e as Error).message);
  }
  return [];
}

// ---------------------------------------------------------------------------------------- Sokoban

export interface SokobanLevel {
  width: number;
  height: number;
  walls: Set<number>;
  goals: Set<number>;
  /** Initial state: "player;box,box" (cells numbered row by row, boxes in increasing order). */
  start: string;
}

/** Same reading as Sokoban.java. */
export function parseSokoban(text: string): SokobanLevel {
  const rows = text.split(/\r?\n/).filter((r) => r.trim() !== '');
  const width = Math.max(0, ...rows.map((r) => r.length));
  const walls = new Set<number>();
  const goals = new Set<number>();
  let player = -1;
  const boxes: number[] = [];
  rows.forEach((row, y) => {
    for (let x = 0; x < width; x++) {
      const ch = row[x] ?? ' ';
      const cell = y * width + x;
      if (ch === '#') walls.add(cell);
      else if (ch === '@' || ch === '+') {
        if (player >= 0) throw new Error('The level has more than one player');
        player = cell;
        if (ch === '+') goals.add(cell);
      } else if (ch === '$') boxes.push(cell);
      else if (ch === '*') { boxes.push(cell); goals.add(cell); }
      else if (ch === '.') goals.add(cell);
      else if (ch !== ' ' && ch !== '-' && ch !== '_') throw new Error(`Unknown character '${ch}' in row ${y + 1}`);
    }
  });
  if (player < 0) throw new Error('The level has no player (@)');
  if (!boxes.length) throw new Error('The level has no boxes ($)');
  if (boxes.length !== goals.size) throw new Error(`The level has ${boxes.length} boxes and ${goals.size} goals`);
  return { width, height: rows.length, walls, goals, start: sokobanState(player, boxes) };
}

export function sokobanState(player: number, boxes: number[]): string {
  return player + ';' + [...boxes].sort((a, b) => a - b).join(',');
}

export function parseSokobanState(state: string): { player: number; boxes: number[] } {
  const [p, b] = state.split(';');
  return { player: Number(p), boxes: b ? b.split(',').map(Number) : [] };
}

// ---------------------------------------------------------------------------------------- Sudoku

/** The cells of a board (4 or 9 rows), as one string with '.' for the empty cells. */
export function parseSudoku(text: string): { size: number; cells: string } {
  const rows = text.split(/[/\r\n]+/).map((r) => r.trim()).filter((r) => r !== '');
  const size = rows.length;
  if (size !== 4 && size !== 9) throw new Error(`A board has 4 or 9 rows, not ${size}`);
  rows.forEach((row, r) => {
    if (row.length !== size) throw new Error(`Row ${r + 1} has ${row.length} cells instead of ${size}`);
    for (const ch of row) if (ch !== '.' && !(ch >= '1' && ch <= String(size))) throw new Error(`Row ${r + 1}: use 1 to ${size} and . for empty cells`);
  });
  const cells = rows.join('');
  const box = size === 4 ? 2 : 3;
  for (let i = 0; i < cells.length; i++) {
    if (cells[i] === '.') continue;
    for (let j = i + 1; j < cells.length; j++) {
      if (cells[j] !== cells[i]) continue;
      const [ri, ci, rj, cj] = [Math.floor(i / size), i % size, Math.floor(j / size), j % size];
      if (ri === rj || ci === cj || (Math.floor(ri / box) === Math.floor(rj / box) && Math.floor(ci / box) === Math.floor(cj / box))) {
        throw new Error(`The value ${cells[i]} is repeated (row ${ri + 1}, column ${ci + 1} and row ${rj + 1}, column ${cj + 1})`);
      }
    }
  }
  return { size, cells };
}

// ---------------------------------------------------------------------------------------- TSP

export interface City {
  name: string;
  x: number;
  y: number;
}

export function parseCities(text: string): City[] {
  const cities: City[] = [];
  for (const line of text.split(/\r?\n/)) {
    const f = line.trim().split(/\s+/);
    if (f.length !== 3 || line.trim().startsWith('#')) continue;
    if (cities.some((c) => c.name === f[0])) throw new Error(`The city ${f[0]} is repeated`);
    cities.push({ name: f[0], x: Number(f[1]), y: Number(f[2]) });
  }
  return cities;
}

// ---------------------------------------------------------------------------------------- MAPF

export interface AgentsGrid {
  rows: string[];
  starts: string[];
  goals: string[];
}

/** Same reading as AgentGrid.java: a-h starts, A-H goals, # walls; cells are "x,y". */
export function parseAgents(text: string): AgentsGrid {
  const rows = text.split(/\r?\n/).map((r) => r.trim()).filter((r) => r !== '');
  const s: (string | undefined)[] = [];
  const g: (string | undefined)[] = [];
  rows.forEach((row, y) => {
    for (let x = 0; x < row.length; x++) {
      const ch = row[x];
      const lower = 'abcdefgh'.indexOf(ch);
      const upper = 'ABCDEFGH'.indexOf(ch);
      if (lower >= 0) {
        if (s[lower]) throw new Error(`'${ch}' appears more than once`);
        s[lower] = x + ',' + y;
      } else if (upper >= 0) {
        if (g[upper]) throw new Error(`'${ch}' appears more than once`);
        g[upper] = x + ',' + y;
      } else if (ch !== '.' && ch !== '#') {
        throw new Error(`Unknown character '${ch}' in row ${y + 1}`);
      }
    }
  });
  const starts: string[] = [];
  const goals: string[] = [];
  for (let i = 0; i < 8; i++) {
    const name = 'abcdefgh'[i];
    if (!s[i] && !g[i]) continue;
    if (!s[i]) throw new Error(`Agent ${name} has a goal but no start`);
    if (!g[i]) throw new Error(`Agent ${name} has a start but no goal`);
    if (starts.length !== i) throw new Error('Name the agents a, b, c... without skipping letters');
    starts.push(s[i]!);
    goals.push(g[i]!);
  }
  if (!starts.length) throw new Error('The grid has no agents (a for the start of an agent, A for its goal)');
  return { rows, starts, goals };
}

/** Cells of the agents in a state of the joint search: "x,y x,y* ..." (* when the agent has finished). */
export function jointCells(state: string): string[] {
  return state.split(' ').map((c) => c.replace('*', ''));
}
