import { describe, expect, it } from 'vitest';
import { algorithmById } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { defaultCompareIds } from './compare.ts';
import { generateMain, generateTest } from './codegen.ts';
import { guideLink } from './guide.ts';
import { formatNotation, parseNotation } from './notation.ts';
import { attackedRows, conflicts, resizeQueens } from './queens.ts';
import { toRuntimeSpec } from './spec.ts';

const text = 'queens 8\nstart 0 0 0 0 0 0 0 0\nseed 1\n';
const options = { packageName: 'com.example', className: 'Queens' };

describe('queens', () => {
  it('counts the pairs of attacking queens', () => {
    expect(conflicts([0, 0, 0, 0, 0, 0, 0, 0])).toBe(28);
    expect(conflicts([1, 3, 0, 2])).toBe(0);
    expect(conflicts([0, 1, 3, 2])).toBe(2);
    expect([...attackedRows([0, 1, 3, 2])].sort()).toEqual([0, 1, 2, 3]);
    expect(resizeQueens({ size: 8, start: [7, 7, 7, 7, 7, 7, 7, 7], seed: 1 }, 5).start).toEqual([4, 4, 4, 4, 4]);
  });

  it('round-trips the notation and reports mistakes', () => {
    const { model, diagnostics } = parseNotation(text);
    expect(diagnostics).toEqual([]);
    expect(model.queens).toEqual({ size: 8, start: [0, 0, 0, 0, 0, 0, 0, 0], seed: 1 });
    expect(model.start).toBe('0,0,0,0,0,0,0,0');
    expect(formatNotation(model)).toBe(text);
    expect(parseNotation('queens 3\n').diagnostics[0].message).toContain('from 4 to 20');
    expect(parseNotation('queens 4\nstart 0 1 2\n').diagnostics[0]).toMatchObject({ line: 2 });
    expect(parseNotation('queens 4\nstart 0 1 2 4\n').diagnostics[0].message).toContain('from 0 to 3');
  });

  it('runs only local search, and local search only on N-Queens', () => {
    const { model } = parseNotation(text);
    const a = analyse(model);
    expect(availability(algorithmById('astar')!, model, a).enabled).toBe(false);
    expect(availability(algorithmById('tabu')!, model, a).enabled).toBe(true);
    const graph = parseNotation('undirected\nstart A\ngoal B\nA -- B\n').model;
    expect(availability(algorithmById('tabu')!, graph, analyse(graph)).enabled).toBe(false);
    expect(defaultCompareIds(model, a)).toEqual(['hillclimbing', 'enforcedhc', 'randomrestart', 'tabu', 'annealing']);
    expect(guideLink(model, a)).toContain('goal=solution');
  });

  it('becomes a runtime spec', () => {
    const { model } = parseNotation(text);
    expect(toRuntimeSpec(model, algorithmById('tabu')!, {}, 500)).toBe(
      'queens 8\nstart 0,0,0,0,0,0,0,0\nseed 1\nalgorithm tabu\nparam tenure 10\nparam maxIterations 200\nlimit 500\n');
  });

  it('generates the local search and its test', () => {
    const { model } = parseNotation(text);
    const tabu = generateMain(model, algorithmById('tabu')!, {}, options);
    expect(tabu).toContain('Hipster.createTabuSearch(problem(START), 10, 200).iterator()');
    expect(tabu).not.toContain('SEED');
    const annealing = generateMain(model, algorithmById('annealing')!, {}, options);
    expect(annealing).toContain('public static final long SEED = 1L;');
    expect(annealing).toContain('Hipster.createAnnealingSearch(problem(START), 0.95d, 0.001d, acceptance, successor)');
    expect(generateMain(model, algorithmById('randomrestart')!, {}, options)).toContain('String board = first ? START : randomBoard(random);');
    const test = generateTest(algorithmById('tabu')!, options, { found: true, board: '3,1,6,2,5,7,4,0', score: 0 });
    expect(test).toContain('assertEquals("3,1,6,2,5,7,4,0", best.state());');
    expect(test).toContain('assertEquals(0d, Queens.conflicts(best.state()));');
  });
});
