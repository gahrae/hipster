import { describe, expect, it } from 'vitest';
import { ALGORITHMS } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { EXAMPLES } from './examples.ts';
import { formulation } from './formulation.ts';
import { formatNotation, parseNotation } from './notation.ts';
import { toRuntimeSpec } from './spec.ts';
import {
  KINDS, TEXT_KINDS, admissibleHeuristic, hasHeuristic, parseAgents, parseCities, parseSokoban, parseSudoku, runtimeBody, textAlgorithms,
} from './textproblem.ts';
import { branchingFactor } from './trace.ts';

const textExamples = EXAMPLES.filter((e) => parseNotation(e.text).model.text);

describe('problems written as text', () => {
  it('has examples of every kind', () => {
    const kinds = new Set(textExamples.map((e) => parseNotation(e.text).model.text!.kind));
    expect([...kinds].sort()).toEqual([...TEXT_KINDS].sort());
  });

  it('parses every example and its template without errors, and formats them back', () => {
    const texts = [...textExamples.map((e) => e.text), ...TEXT_KINDS.map((k) => KINDS[k].template)];
    for (const text of texts) {
      const parsed = parseNotation(text);
      expect(parsed.diagnostics, text).toEqual([]);
      const again = parseNotation(formatNotation(parsed.model));
      expect(again.diagnostics).toEqual([]);
      expect(again.model.text).toEqual(parsed.model.text);
    }
  });

  it('reports errors with their line', () => {
    const sudoku = parseNotation('sudoku\n12\n34\n');
    expect(sudoku.diagnostics.length).toBeGreaterThan(0);
    const agents = parseNotation('mapf\na..\n...\n');
    expect(agents.diagnostics.map((d) => d.message).join(' ')).toMatch(/goal/i);
    const option = parseNotation('planning\noption heuristic best\nobjects a\ninit p(a)\ngoal p(a)\n');
    expect(option.diagnostics[0]?.line).toBe(2);
  });

  it('reads the boards, cities and grids', () => {
    expect(parseSudoku('1.../..2./.3../...4').size).toBe(4);
    const level = parseSokoban('#####\n#@$.#\n#####');
    expect(level.start).toBe('6;7');
    expect([...level.goals]).toEqual([8]);
    expect(parseCities('A 0 0\nB 3 4').map((c) => c.name)).toEqual(['A', 'B']);
    const grid = parseAgents('a.B\nb.A');
    expect(grid.starts.length).toBe(2);
    expect(grid.goals.length).toBe(2);
  });

  it('offers the algorithms that fit each kind', () => {
    const p = (text: string) => parseNotation(text).model.text!;
    expect(textAlgorithms(p('mapf\na.A\n'))).toContain('cbs');
    expect(textAlgorithms(p('tsp\nA 0 0\nB 1 1\nC 0 1\n'))).not.toContain('hillclimbing');
    expect(textAlgorithms(p('tsp\noption formulation tour\nA 0 0\nB 1 1\nC 0 1\n'))).toContain('hillclimbing');
    for (const e of textExamples) {
      const model = parseNotation(e.text).model;
      const analysis = analyse(model);
      for (const def of ALGORITHMS) {
        const enabled = availability(def, model, analysis).enabled;
        if (def.id === 'bidirectional' || def.id === 'lpastar' || def.id === 'multiobjective') expect(enabled, `${e.id} ${def.id}`).toBe(false);
        if (def.id === 'cbs') expect(enabled).toBe(model.text!.kind === 'mapf');
      }
      const def = ALGORITHMS.find((a) => a.id === e.algorithm)!;
      expect(availability(def, model, analysis).enabled, e.id).toBe(true);
    }
  });

  it('knows which heuristics never overestimate', () => {
    const p = (text: string) => parseNotation(text).model.text!;
    const planning = (h: string) => p(`planning\noption heuristic ${h}\nobjects a\ninit p(a)\ngoal p(a)\n`);
    expect(admissibleHeuristic(planning('max'))).toBe(true);
    expect(admissibleHeuristic(planning('ff'))).toBe(false);
    expect(hasHeuristic(planning('none'))).toBe(false);
    expect(hasHeuristic(p('machine\nvar x 0..2\nstart x=0\ngoal x == 2\naction inc: x < 2 -> x = x + 1\n'))).toBe(false);
  });

  it('sends the problem to the runtime without its comments', () => {
    const model = parseNotation('sudoku\n# a comment\n1...\n..2.\n.3..\n...4\n').model;
    expect(runtimeBody(model.text!)).not.toContain('#');
    const spec = toRuntimeSpec(model, ALGORITHMS.find((a) => a.id === 'dfs')!, {}, 1000);
    expect(spec).toContain('problem sudoku');
    expect(spec).toContain('|1...');
  });

  it('describes the formulation of every kind', () => {
    for (const e of textExamples) {
      const rows = formulation(parseNotation(e.text).model);
      expect(rows.map(([label]) => label), e.id).toEqual(expect.arrayContaining(['States', 'Goal']));
      for (const [, text] of rows) expect(text.length, e.id).toBeGreaterThan(0);
    }
  });
});

describe('branchingFactor', () => {
  it('solves N = b + b^2 + ... + b^d', () => {
    expect(branchingFactor(2 + 4 + 8, 3)).toBeCloseTo(2, 6);
    expect(branchingFactor(3 + 9, 2)).toBeCloseTo(3, 6);
  });
  it('is undefined at depth 0 or without enough nodes', () => {
    expect(branchingFactor(10, 0)).toBeUndefined();
    expect(branchingFactor(3, 3)).toBeUndefined();
  });
});
