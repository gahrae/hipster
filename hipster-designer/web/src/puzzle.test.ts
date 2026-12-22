import { describe, expect, it } from 'vitest';
import { analyse, availability } from './analysis.ts';
import { algorithmById } from './algorithms.ts';
import { generateMain, generateTest } from './codegen.ts';
import { guideLink } from './guide.ts';
import { formatNotation, parseNotation } from './notation.ts';
import { checkBoard, distance, moves, shuffled, slide, solvable, solvedBoard } from './puzzle.ts';
import { toRuntimeSpec } from './spec.ts';

const GOAL = '123/456/78_';
const options = { packageName: 'com.example', className: 'Puzzle' };

describe('puzzle boards', () => {
  it('moves the blank up, down, left and right, like the Java code', () => {
    expect(moves(GOAL)).toEqual(['123/45_/786', '123/456/7_8']);
    expect(moves('1_3/426/758')).toEqual(['123/4_6/758', '_13/426/758', '13_/426/758']);
  });

  it('slides only the tiles next to the blank', () => {
    expect(slide(GOAL, 5)).toBe('123/45_/786');
    expect(slide(GOAL, 0)).toBeUndefined();
  });

  it('estimates the moves left', () => {
    expect(distance('123/4_6/758', GOAL, 'misplaced')).toBe(2);
    expect(distance('_52/481/763', GOAL, 'manhattan')).toBe(10);
    expect(distance('_52/481/763', GOAL, 'misplaced')).toBe(6);
    expect(distance('_52/481/763', GOAL, 'none')).toBe(0);
  });

  it('knows which boards can reach the goal', () => {
    expect(solvable('_52/481/763', GOAL)).toBe(true);
    expect(solvable('123/456/87_', GOAL)).toBe(false);
    expect(solvable('2_/13', '12/3_')).toBe(true);
    let seed = 1;
    const random = () => ((seed = (seed * 16807) % 2147483647) / 2147483647);
    for (let i = 0; i < 50; i++) expect(solvable(shuffled(solvedBoard(4), 30, random), solvedBoard(4))).toBe(true);
  });

  it('checks the boards', () => {
    expect(checkBoard('123/456/78_', 3)).toBeUndefined();
    expect(checkBoard('123/456/788', 3)).toContain('once each');
    expect(checkBoard('1234/56_/78', 3)).toContain('3 rows of 3');
  });
});

describe('puzzle notation', () => {
  const text = 'puzzle 3\nheuristic manhattan\nstart _52/481/763\ngoal 123/456/78_\n';

  it('round-trips', () => {
    const { model, diagnostics } = parseNotation(text);
    expect(diagnostics).toEqual([]);
    expect(model.puzzle).toEqual({ size: 3, start: '_52/481/763', goal: GOAL, heuristic: 'manhattan' });
    expect(model.start).toBe('_52/481/763');
    expect(formatNotation(model)).toBe(text);
  });

  it('reports mistakes on their line', () => {
    expect(parseNotation('puzzle 5\n').diagnostics[0]).toMatchObject({ line: 1 });
    expect(parseNotation('puzzle 3\nstart 123/456/78\n').diagnostics[0]).toMatchObject({ line: 2, message: expect.stringContaining('3 rows of 3') });
    expect(parseNotation('puzzle 3\nheuristic far\nstart _52/481/763\n').diagnostics[0]).toMatchObject({ line: 2 });
    expect(parseNotation('puzzle 3\nheuristic none\n').diagnostics[0].message).toContain('start board');
  });

  it('warns about a goal that cannot be reached', () => {
    const { model } = parseNotation('puzzle 3\nstart 123/456/87_\n');
    const a = analyse(model);
    expect(a.blocking).toBe(false);
    expect(a.goalReachable).toBe(false);
    expect(a.problems[0].message).toContain("can't reach the goal");
  });

  it('becomes a runtime spec with the heuristic only for the algorithms that use it', () => {
    const { model } = parseNotation(text);
    expect(toRuntimeSpec(model, algorithmById('astar')!, {}, 1000)).toBe(
      'puzzle 3\nstart _52/481/763\ngoal 123/456/78_\nheuristic manhattan\nalgorithm astar\nlimit 1000\n');
    expect(toRuntimeSpec(model, algorithmById('bfs')!, {}, 1000)).toContain('heuristic none');
    expect(availability(algorithmById('dfs')!, model, analyse(model)).note).toContain('very long');
    expect(guideLink(model, analyse(model))).toContain('costs=equal&heuristic=admissible');
  });
});

describe('puzzle code', () => {
  const { model } = parseNotation('puzzle 3\nheuristic misplaced\nstart _52/481/763\n');

  it('generates the moves and the heuristic', () => {
    const code = generateMain(model, algorithmById('astar')!, {}, options);
    expect(code).toContain('public static final String START = "_52/481/763";');
    expect(code).toContain('public static List<String> moves(String board) {');
    expect(code).toContain('if (i != j) d++;');
    expect(code).toContain('.useHeuristicFunction(state -> distance(state, GOAL))');
    expect(code).toContain('Hipster.createAStar(problem())');
    expect(generateMain(model, algorithmById('bfs')!, {}, options)).not.toContain('distance(');
  });

  it('uses search components for the bidirectional and incremental algorithms', () => {
    expect(generateMain(model, algorithmById('bidirectional')!, {}, options)).toContain('new SearchComponents<>(START, GOAL');
    expect(generateMain(model, algorithmById('dstarlite')!, {}, options)).toContain('Hipster.createDStarLite(components(), (from, to) -> distance(from, to))');
  });

  it('tests that each step is a move', () => {
    const test = generateTest(algorithmById('astar')!, options, { found: true, path: ['_52/481/763', GOAL], cost: 18 }, true);
    expect(test).toContain('WeightedNode<Void, String, Double> goal = Puzzle.solve();');
    expect(test).toContain('Puzzle.moves(path.get(i - 1)).contains(path.get(i))');
    expect(test).toContain('assertEquals(18d, goal.getCost(), 1e-6);');
    expect(test).not.toContain('HipsterGraph');
  });
});
