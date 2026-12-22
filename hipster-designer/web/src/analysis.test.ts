import { describe, expect, it } from 'vitest';
import { ALGORITHMS, algorithmById, cleanParams } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { distanceScale, heuristicValues, overestimates } from './heuristic.ts';
import { placeNodes, renameNode, removeNode } from './model.ts';
import { parseNotation } from './notation.ts';

const model = (text: string) => placeNodes(parseNotation(text).model);

describe('analyse', () => {
  it('needs a start, a goal and edges from the start', () => {
    const messages = analyse(model('undirected\nnode A')).problems.map((p) => p.message);
    expect(messages).toContain('There is no start state. Select a node and click "Start".');
    expect(messages).toContain('There is no goal state. Select a node and click "Goal".');
    expect(analyse(model('directed\nB -> A\nstart A\ngoal B')).problems[0].message).toBe('The start state A has no edges leaving it.');
    expect(analyse(model('directed\nB -> A\nstart A\ngoal B')).blocking).toBe(true);
  });

  it('warns about an unreachable goal and parallel edges', () => {
    const a = analyse(model('directed\nA -> B\nA -> B 2\nC -> D\nstart A\ngoal D'));
    expect(a.blocking).toBe(false);
    expect(a.goalReachable).toBe(false);
    expect(a.problems.map((p) => p.severity)).toEqual(['warning', 'warning']);
  });

  it('disables the algorithms that need non-negative weights', () => {
    const m = model('directed\nA -> B -1\nstart A\ngoal B');
    const a = analyse(m);
    const enabled = ALGORITHMS.filter((d) => availability(d, m, a).enabled).map((d) => d.id);
    expect(enabled).toEqual(['bfs', 'dfs', 'dls', 'iddfs', 'bellmanford', 'gbfs']);
  });

  it('warns when the heuristic overestimates', () => {
    const m = model('undirected\nA -- B 1\nB -- C 1\nstart A\ngoal C\nh A 5\nh B 1');
    expect(overestimates(m, heuristicValues(m))).toEqual([{ state: 'A', estimate: 5, cost: 2 }]);
    expect(analyse(m).problems[0].nodes).toEqual(['A']);
  });
});

describe('straight-line heuristic', () => {
  it('is scaled by the lowest weight per unit of length, so it is admissible', () => {
    const m = model('undirected\nA -- B 10\nB -- C 3\nstart A\ngoal C\nheuristic distance\npos A 0 0\npos B 10 0\npos C 20 0');
    expect(distanceScale(m)).toBeCloseTo(0.3);
    expect(heuristicValues(m)).toEqual({ A: 6, B: 3, C: 0 });
    expect(overestimates(m, heuristicValues(m))).toEqual([]);
  });

  it('is 0 when an edge has no cost', () => {
    const m = model('undirected\nA -- B 0\nstart A\ngoal B\nheuristic distance\npos A 0 0\npos B 10 0');
    expect(distanceScale(m)).toBe(0);
    expect(heuristicValues(m)).toEqual({});
  });
});

describe('model edits', () => {
  it('renames and removes nodes everywhere', () => {
    const m = model('undirected\nA -- B\nstart A\ngoal B\nh A 3');
    const r = renameNode(m, 'A', 'X');
    expect(r.edges[0].from).toBe('X');
    expect(r.start).toBe('X');
    expect(r.table).toEqual({ X: 3 });
    const d = removeNode(r, 'B');
    expect(d.edges).toEqual([]);
    expect(d.goal).toBeUndefined();
  });

  it('places nodes without positions deterministically', () => {
    const a = model('undirected\nA -- B\nB -- C');
    expect(a).toEqual(model('undirected\nA -- B\nB -- C'));
    expect(a.nodes.every((n) => n.x !== undefined && n.y !== undefined)).toBe(true);
  });
});

describe('parameters', () => {
  it('replaces invalid values with the defaults', () => {
    expect(cleanParams(algorithmById('iddfs')!, { maxDepth: -3, prune: 'x' as unknown as boolean })).toEqual({ maxDepth: 0, prune: true });
    expect(cleanParams(algorithmById('beam')!, { width: 2.6 })).toEqual({ width: 3 });
  });
});
