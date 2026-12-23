import { type AlgorithmDef } from './algorithms.ts';
import { distanceScale, heuristicValues, overestimates } from './heuristic.ts';
import { type GraphModel, adjacency, findNode } from './model.ts';
import { solvable } from './puzzle.ts';
import { KINDS, admissibleHeuristic, hasHeuristic, option, textAlgorithms } from './textproblem.ts';

export interface Problem {
  severity: 'error' | 'warning' | 'info';
  message: string;
  /** Nodes to highlight. */
  nodes?: string[];
}

export interface Analysis {
  problems: Problem[];
  /** True when there is an error that stops the search from running. */
  blocking: boolean;
  negativeWeights: boolean;
  goalReachable: boolean;
  heuristic: Record<string, number>;
  /** The heuristic overestimates the real cost for some state (only checked up to 2000 states). */
  overestimates: boolean;
}

function reachable(model: GraphModel, from: string): Set<string> {
  const adj = adjacency(model);
  const seen = new Set([from]);
  const stack = [from];
  while (stack.length) {
    for (const { to } of adj.get(stack.pop()!) ?? []) {
      if (!seen.has(to)) {
        seen.add(to);
        stack.push(to);
      }
    }
  }
  return seen;
}

/** A sliding puzzle: the only problem is a goal that can't be reached. */
function analysePuzzle(model: GraphModel): Analysis {
  const p = model.puzzle!;
  const problems: Problem[] = [];
  const goalReachable = solvable(p.start, p.goal);
  if (!goalReachable) {
    problems.push({
      severity: 'warning',
      message: `This start board can't reach the goal (half of the boards can't: swapping two tiles makes a puzzle unsolvable). The algorithms search every reachable board (${p.size === 3 ? '181,440' : 'too many'}) before they report it.`,
    });
  }
  return { problems, blocking: false, negativeWeights: false, goalReachable, heuristic: {}, overestimates: false };
}

export function analyse(model: GraphModel): Analysis {
  if (model.puzzle) return analysePuzzle(model);
  if (model.queens || model.text) return { problems: [], blocking: false, negativeWeights: false, goalReachable: true, heuristic: {}, overestimates: false };
  const problems: Problem[] = [];
  const negativeWeights = model.edges.some((e) => e.weight < 0);
  const heuristic = heuristicValues(model);
  let goalReachable = false;

  const grid = model.grid !== undefined;
  if (model.nodes.length === 0) {
    problems.push({
      severity: 'error',
      message: grid ? 'Every cell is a wall.' : 'The graph is empty. Double-click the canvas to add a node, or type edges like "A -- B 4".',
    });
  }
  if (!model.start) {
    problems.push({ severity: 'error', message: grid ? 'There is no start cell. Choose the Start tool and click a cell.' : 'There is no start state. Select a node and click "Start".' });
  }
  if (!model.goal) {
    problems.push({ severity: 'error', message: grid ? 'There is no goal cell. Choose the Goal tool and click a cell.' : 'There is no goal state. Select a node and click "Goal".' });
  }
  if (model.start && !model.edges.some((e) => e.from === model.start || (!model.directed && e.to === model.start))) {
    problems.push({
      severity: 'error',
      message: grid ? `The start cell ${model.start} is surrounded by walls.` : `The start state ${model.start} has no edges leaving it.`,
      nodes: [model.start],
    });
  }

  if (model.start && model.goal) {
    goalReachable = reachable(model, model.start).has(model.goal);
    if (!goalReachable) {
      problems.push({
        severity: 'warning',
        message: `The goal ${model.goal} can't be reached from ${model.start}: the algorithms will report that there is no path.`,
        nodes: [model.goal],
      });
    }
  }

  if (model.objectives && model.edges.some((e) => e.weight < 0 || (e.weight2 ?? 0) < 0)) {
    problems.push({ severity: 'error', message: 'Multiobjective search needs costs of 0 or more.' });
  } else if (negativeWeights) {
    problems.push({
      severity: 'info',
      message: 'Some weights are negative: only Bellman-Ford finds the cheapest path. The algorithms that need non-negative weights are disabled.',
    });
  }

  const seen = new Map<string, number>();
  for (const e of model.edges) {
    const key = model.directed ? `${e.from}->${e.to}` : [e.from, e.to].sort().join('--');
    seen.set(key, (seen.get(key) ?? 0) + 1);
  }
  const parallel = [...seen].filter(([, n]) => n > 1).map(([k]) => k);
  if (parallel.length) {
    problems.push({
      severity: 'warning',
      message: `Some edges are defined more than once (${parallel.join(', ')}). Each one is a separate transition.`,
    });
  }

  if (model.heuristic === 'distance') {
    const goal = model.goal ? findNode(model, model.goal) : undefined;
    if (model.nodes.some((n) => n.x === undefined)) {
      problems.push({ severity: 'warning', message: 'The straight-line heuristic needs the position of every node; nodes without one estimate 0.' });
    } else if (goal && distanceScale(model) === 0) {
      problems.push({ severity: 'warning', message: 'The straight-line heuristic is 0 everywhere: some edge has a weight of 0 or less.' });
    }
  }
  // The grid heuristic never overestimates (it uses the lowest cell cost)
  let overestimating = false;
  if (model.heuristic !== 'none' && !grid) {
    const over = overestimates(model, heuristic);
    overestimating = over.length > 0;
    if (over.length) {
      const list = over.slice(0, 5).map((o) => `${o.state} (${o.estimate} > ${o.cost})`).join(', ');
      problems.push({
        severity: 'warning',
        message: `The heuristic overestimates the real cost to the goal for ${list}${over.length > 5 ? ', ...' : ''}. A* and the other optimal algorithms may return a more expensive path.`,
        nodes: over.map((o) => o.state),
      });
    }
  }

  return {
    problems, blocking: problems.some((p) => p.severity === 'error'), negativeWeights, goalReachable, heuristic, overestimates: overestimating,
  };
}

export interface Availability {
  enabled: boolean;
  /** Why it is disabled, or a note about how it behaves with this problem. */
  note?: string;
}

/** Algorithms on a problem written as text: the ones its formulation allows. */
function textAvailability(def: AlgorithmDef, model: GraphModel): Availability {
  const p = model.text!;
  if (!textAlgorithms(p).includes(def.id)) {
    if (def.local) return { enabled: false, note: p.kind === 'tsp' ? 'Local search: choose the local search formulation' : 'Local search: for N-Queens and the TSP' };
    if (def.only) return { enabled: false, note: 'Only for multi-agent paths' };
    if (def.multi) return { enabled: false, note: 'Needs two costs per edge ("objectives")' };
    if (p.kind === 'tsp' && option(p, 'formulation') === 'tour') return { enabled: false, note: 'Finds paths: choose the path formulation' };
    return { enabled: false, note: def.components ? 'Needs one goal state and the predecessors of the states' : 'Not for this problem' };
  }
  if (def.local) return { enabled: true };
  if (def.usesHeuristic && !hasHeuristic(p)) {
    return { enabled: true, note: p.kind === 'machine' ? 'The problem has no "heuristic" line, so every state estimates 0.' : 'No heuristic is set, so every state estimates 0.' };
  }
  if (def.usesHeuristic && def.optimal && !admissibleHeuristic(p)) {
    return { enabled: true, note: `The ${option(p, KINDS[p.kind].heuristicOption!)} heuristic can overestimate: the result may not be optimal.` };
  }
  if (def.id === 'dfs' && p.kind !== 'sudoku') return { enabled: true, note: 'Goes deep first: the path it finds can be very long, or it can get lost in a large space.' };
  return { enabled: true };
}

export function availability(def: AlgorithmDef, model: GraphModel, analysis: Analysis): Availability {
  if (model.text) return textAvailability(def, model);
  if (def.only) return { enabled: false, note: 'Only for multi-agent paths' };
  if (analysis.negativeWeights && !def.negativeWeights) {
    return { enabled: false, note: 'Needs weights of 0 or more.' };
  }
  if (model.objectives || def.multi) {
    if (!model.objectives) return { enabled: false, note: 'Needs two costs per edge ("objectives")' };
    if (!def.multi) return { enabled: false, note: 'Uses one cost: this graph has two' };
    return { enabled: true };
  }
  if (model.queens || def.local) {
    if (!model.queens) return { enabled: false, note: 'Local search: for N-Queens' };
    if (!def.local) return { enabled: false, note: 'Finds paths: use local search' };
    return { enabled: true };
  }
  if (model.puzzle) {
    if (def.usesHeuristic && model.puzzle.heuristic === 'none') return { enabled: true, note: 'No heuristic is set, so every board estimates 0.' };
    if (def.id === 'dfs') return { enabled: true, note: 'Goes deep into a huge space of boards: the path it finds is very long.' };
    return { enabled: true };
  }
  if (def.pairHeuristic && model.heuristic !== 'distance' && !model.pairScale) {
    return { enabled: true, note: 'Only uses the straight-line heuristic ("distance"); without it, it estimates 0.' };
  }
  if (def.usesHeuristic && model.heuristic === 'none') {
    return { enabled: true, note: 'No heuristic is set, so every state estimates 0.' };
  }
  return { enabled: true };
}
