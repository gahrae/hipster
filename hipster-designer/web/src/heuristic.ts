import { type GraphModel, adjacency, findNode } from './model.ts';

/**
 * Scale of the straight-line heuristic: the lowest weight per unit of length among the edges,
 * so the estimate (scale x distance to the goal) never exceeds the cost of a path. Returns 0
 * when it can't be computed (edges without positions, or with a weight of 0 or less).
 */
export function distanceScale(model: GraphModel): number {
  let scale = Infinity;
  for (const e of model.edges) {
    const a = findNode(model, e.from);
    const b = findNode(model, e.to);
    if (a?.x === undefined || b?.x === undefined || a.y === undefined || b.y === undefined) return 0;
    const length = Math.hypot(a.x - b.x, a.y - b.y);
    if (length === 0) continue;
    if (e.weight <= 0) return 0;
    scale = Math.min(scale, e.weight / length);
  }
  return Number.isFinite(scale) ? scale : 0;
}

/** Rounds down, so the values stay admissible and print short in the generated code. */
function floor4(value: number): number {
  return Math.floor(value * 1e4 + 1e-9) / 1e4;
}

/**
 * Heuristic value of each node, as used by the search and written in the generated code.
 * Empty for the 'none' mode.
 */
export function heuristicValues(model: GraphModel): Record<string, number> {
  const values: Record<string, number> = {};
  if (model.heuristic === 'table') {
    for (const n of model.nodes) if (n.name in model.table) values[n.name] = model.table[n.name];
  } else if (model.heuristic === 'distance') {
    const goal = model.goal ? findNode(model, model.goal) : undefined;
    const scale = distanceScale(model);
    if (!goal || goal.x === undefined || goal.y === undefined || scale === 0) return values;
    for (const n of model.nodes) {
      if (n.x === undefined || n.y === undefined) continue;
      values[n.name] = floor4(scale * Math.hypot(n.x - goal.x, n.y - goal.y));
    }
  }
  return values;
}

/**
 * Exact cost from each state to the goal (Dijkstra on the reversed graph), for the
 * admissibility check. Undefined when some weight is negative.
 */
export function costsToGoal(model: GraphModel): Map<string, number> | undefined {
  if (!model.goal || model.edges.some((e) => e.weight < 0)) return undefined;
  // Reverse transitions: for each state, the states with a transition to it
  const reverse = new Map<string, { to: string; weight: number }[]>();
  for (const [from, list] of adjacency(model)) {
    for (const { to, weight } of list) {
      if (!reverse.has(to)) reverse.set(to, []);
      reverse.get(to)!.push({ to: from, weight });
    }
  }
  const dist = new Map<string, number>([[model.goal, 0]]);
  const done = new Set<string>();
  // Graphs in the designer are small: a linear scan for the minimum is enough
  for (;;) {
    let best: string | undefined;
    for (const [s, d] of dist) if (!done.has(s) && (best === undefined || d < dist.get(best)!)) best = s;
    if (best === undefined) break;
    done.add(best);
    for (const { to, weight } of reverse.get(best) ?? []) {
      const d = dist.get(best)! + weight;
      if (!dist.has(to) || d < dist.get(to)!) dist.set(to, d);
    }
  }
  return dist;
}

export interface Overestimate {
  state: string;
  estimate: number;
  cost: number;
}

/** States whose estimate is greater than their real cost to the goal. */
export function overestimates(model: GraphModel, values: Record<string, number>): Overestimate[] {
  if (model.nodes.length > 2000) return [];
  const costs = costsToGoal(model);
  if (!costs) return [];
  const result: Overestimate[] = [];
  for (const [state, estimate] of Object.entries(values)) {
    const cost = costs.get(state);
    if (cost !== undefined && estimate > cost + 1e-9) result.push({ state, estimate, cost });
  }
  return result;
}
