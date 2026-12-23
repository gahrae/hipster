import type { GridModel } from './grid.ts';
import type { PuzzleModel } from './puzzle.ts';
import type { QueensModel } from './queens.ts';
import type { TextProblem } from './textproblem.ts';

/** Graph search problem edited in the designer. */

export interface GraphNode {
  name: string;
  /** Position on the canvas (also used by the straight-line heuristic). */
  x?: number;
  y?: number;
}

export interface GraphEdge {
  from: string;
  to: string;
  weight: number;
  /** Second cost, in a multiobjective graph. */
  weight2?: number;
}

/**
 * - none: every state estimates 0.
 * - distance: straight-line distance between canvas positions, scaled so it never overestimates.
 * - table: values typed by the user.
 */
export type HeuristicMode = 'none' | 'distance' | 'table';

export interface GraphModel {
  directed: boolean;
  /** In order of first appearance. */
  nodes: GraphNode[];
  /** In the order they were defined (the generated code adds them in this order). */
  edges: GraphEdge[];
  start?: string;
  goal?: string;
  heuristic: HeuristicMode;
  /** Heuristic values of the 'table' mode. Missing states estimate 0. */
  table: Record<string, number>;
  /** Set when the graph comes from a grid (see gridToGraph): the grid is what is edited. */
  grid?: GridModel;
  /** Set for a sliding puzzle: there are no nodes or edges, the boards are the states. */
  puzzle?: PuzzleModel;
  /** Set for N-Queens (local search): there are no nodes, edges or goal state. */
  queens?: QueensModel;
  /** Names of the two costs of a multiobjective graph (each edge has weight and weight2). */
  objectives?: [string, string];
  /** Set for a problem written as text (state machine, planning, Sokoban...): there are no nodes or edges. */
  text?: TextProblem;
  /** Factor of the straight-line distance between positions used by D* Lite, when it isn't computed from the edges. */
  pairScale?: number;
}

export const NAME_PATTERN = /^[A-Za-z0-9_][A-Za-z0-9_.]*$/;

export function emptyModel(): GraphModel {
  return { directed: false, nodes: [], edges: [], heuristic: 'none', table: {} };
}

export function cloneModel(model: GraphModel): GraphModel {
  return {
    ...model,
    nodes: model.nodes.map((n) => ({ ...n })),
    edges: model.edges.map((e) => ({ ...e })),
    table: { ...model.table },
  };
}

export function findNode(model: GraphModel, name: string): GraphNode | undefined {
  return model.nodes.find((n) => n.name === name);
}

/** Outgoing transitions of each state (both directions for undirected graphs). */
export function adjacency(model: GraphModel): Map<string, { to: string; weight: number }[]> {
  const adj = new Map<string, { to: string; weight: number }[]>();
  for (const n of model.nodes) adj.set(n.name, []);
  for (const e of model.edges) {
    adj.get(e.from)?.push({ to: e.to, weight: e.weight });
    if (!model.directed) adj.get(e.to)?.push({ to: e.from, weight: e.weight });
  }
  return adj;
}

/** Name for a new node: A, B, ... Z, then N1, N2, ... */
export function nextNodeName(model: GraphModel): string {
  const used = new Set(model.nodes.map((n) => n.name));
  for (let c = 65; c <= 90; c++) {
    const name = String.fromCharCode(c);
    if (!used.has(name)) return name;
  }
  for (let i = 1; ; i++) {
    if (!used.has('N' + i)) return 'N' + i;
  }
}

/**
 * Gives a position to the nodes without one, deterministically (so the text alone defines the
 * problem, including the straight-line heuristic): on a circle when no node has a position,
 * otherwise in rows below the nodes that have one.
 */
export function placeNodes(model: GraphModel): GraphModel {
  const missing = model.nodes.filter((n) => n.x === undefined || n.y === undefined);
  if (!missing.length) return model;
  const m = cloneModel(model);
  const placed = m.nodes.filter((n) => n.x !== undefined && n.y !== undefined);
  const todo = m.nodes.filter((n) => n.x === undefined || n.y === undefined);
  if (!placed.length) {
    const r = Math.max(120, (todo.length * 90) / (2 * Math.PI));
    todo.forEach((n, i) => {
      const a = (2 * Math.PI * i) / todo.length - Math.PI / 2;
      n.x = Math.round(r + 60 + r * Math.cos(a));
      n.y = Math.round(r + 60 + r * Math.sin(a));
    });
  } else {
    const minX = Math.min(...placed.map((n) => n.x!));
    const maxY = Math.max(...placed.map((n) => n.y!));
    todo.forEach((n, i) => {
      n.x = minX + (i % 8) * 100;
      n.y = maxY + 100 + Math.floor(i / 8) * 100;
    });
  }
  return m;
}

export function renameNode(model: GraphModel, from: string, to: string): GraphModel {
  const m = cloneModel(model);
  for (const n of m.nodes) if (n.name === from) n.name = to;
  for (const e of m.edges) {
    if (e.from === from) e.from = to;
    if (e.to === from) e.to = to;
  }
  if (m.start === from) m.start = to;
  if (m.goal === from) m.goal = to;
  if (from in m.table) {
    m.table[to] = m.table[from];
    delete m.table[from];
  }
  return m;
}

export function removeNode(model: GraphModel, name: string): GraphModel {
  const m = cloneModel(model);
  m.nodes = m.nodes.filter((n) => n.name !== name);
  m.edges = m.edges.filter((e) => e.from !== name && e.to !== name);
  if (m.start === name) m.start = undefined;
  if (m.goal === name) m.goal = undefined;
  delete m.table[name];
  return m;
}
