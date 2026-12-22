import { describe, expect, it } from 'vitest';
import { algorithmById } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { generateMain } from './codegen.ts';
import { emptyGrid, formatGrid, gridEstimate, gridToGraph, paintCell, randomMaze, resizeGrid } from './grid.ts';
import { formatNotation, parseNotation } from './notation.ts';
import { toRuntimeSpec } from './spec.ts';

const parse = (text: string) => parseNotation(text);

describe('grid notation', () => {
  it('reads costs, walls, the start and the goal', () => {
    const { model, diagnostics } = parse('# comment\ngrid 4\nheuristic distance\n\nS.X\n.3G\n');
    expect(diagnostics).toEqual([]);
    const grid = model.grid!;
    expect([grid.width, grid.height, grid.moves, grid.heuristic]).toEqual([3, 2, 4, 'distance']);
    expect(grid.cells).toEqual([1, 1, 0, 1, 3, 1]);
    expect(grid.start).toEqual([0, 0]);
    expect(grid.goal).toEqual([2, 1]);
  });

  it("reads Hipster's ASCII mazes: spaces are free, other characters are walls", () => {
    const grid = parse('grid 8\n|S  |\n|   |\n\n| G\n').model.grid!;
    expect(grid.height).toBe(4);
    expect(grid.cells.slice(0, 5)).toEqual([0, 1, 1, 1, 0]);
    // A blank line inside the map is a row of free cells; a short row ends with free cells
    expect(grid.cells.slice(10, 15)).toEqual([1, 1, 1, 1, 1]);
    expect(grid.cells.slice(15)).toEqual([0, 1, 1, 1, 1]);
  });

  it('reports errors', () => {
    expect(parse('grid 5\nS.G').diagnostics[0].message).toContain('grid 4');
    expect(parse('grid 8\nS.S.G').diagnostics[0].message).toBe('There is more than one S: the grid has one start');
    expect(parse('grid 8\nheuristic manhattan\nS.G').diagnostics[0].line).toBe(2);
    expect(parse('grid 8\n').diagnostics[0].message).toContain('no rows');
  });

  it('round-trips', () => {
    const text = 'grid 8\nheuristic distance\n\nS.X9\n.2.G\n';
    expect(formatNotation(parse(text).model)).toBe(text);
  });
});

describe('gridToGraph', () => {
  it('connects free cells, with the cost of the cell entered', () => {
    const model = parse('grid 4\nS3\n.G\n').model;
    expect(model.directed).toBe(true);
    expect(model.edges.filter((e) => e.from === '0,0')).toEqual([
      { from: '0,0', to: '1,0', weight: 3 },
      { from: '0,0', to: '0,1', weight: 1 },
    ]);
  });

  it("doesn't cut the corners of walls", () => {
    const model = parse('grid 8\nSX\n.G\n').model;
    expect(model.edges.some((e) => e.from === '0,0' && e.to === '1,1')).toBe(false);
    const open = parse('grid 8\nS.\n.2\n').model;
    expect(open.edges.find((e) => e.from === '0,0' && e.to === '1,1')!.weight).toBe(Math.sqrt(2) * 2);
  });

  it('uses an admissible distance heuristic', () => {
    const grid = parse('grid 8\nheuristic distance\nS222\n2222\n222G\n').model.grid!;
    // The goal cell costs 1, so the lowest cost is 1
    expect(gridEstimate(grid, 0, 0)).toBeCloseTo(3 + (Math.SQRT2 - 1) * 2);
    const expensive = parse('grid 8\nheuristic distance\nS222\n2222\n2222\n').model.grid!;
    expect(gridEstimate({ ...expensive, goal: [3, 2], cells: expensive.cells.map(() => 2) }, 0, 0))
      .toBeCloseTo(2 * (3 + (Math.SQRT2 - 1) * 2));
    const four = parse('grid 4\nheuristic distance\nS..\n..G\n').model;
    expect(four.table['0,0']).toBe(3);
    expect(four.pairScale).toBe(1);
  });
});

describe('grid edits', () => {
  it('paints, resizes and makes mazes', () => {
    let g = emptyGrid(4, 3);
    g = paintCell(g, 1, 1, 0);
    expect(g.cells[5]).toBe(0);
    expect(paintCell(g, g.start![0], g.start![1], 0)).toBe(g);
    g = paintCell(g, 1, 1, 'goal');
    expect(g.goal).toEqual([1, 1]);
    expect(g.cells[5]).toBe(1);
    const small = resizeGrid(g, 3, 2);
    expect([small.width, small.height, small.cells.length]).toEqual([3, 2, 6]);
    expect(small.goal).toEqual([1, 1]);
    let seed = 1;
    const maze = randomMaze(emptyGrid(11, 9), () => ((seed = (seed * 16807) % 2147483647) / 2147483647));
    const a = analyse(gridToGraph(maze));
    expect(a.goalReachable).toBe(true);
    expect(a.blocking).toBe(false);
  });

  it('explains missing cells', () => {
    const messages = analyse(gridToGraph({ ...emptyGrid(3, 3), start: undefined })).problems.map((p) => p.message);
    expect(messages).toContain('There is no start cell. Choose the Start tool and click a cell.');
  });
});

describe('grid code', () => {
  const model = parse('grid 8\nheuristic distance\nS.X\n.3G\n').model;
  const options = { packageName: 'example', className: 'Maze' };

  it('builds the graph from the map', () => {
    const code = generateMain(model, algorithmById('astar')!, {}, options);
    expect(code).toContain('"S.X",');
    expect(code).toContain('".3G"');
    expect(code).toContain('{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}');
    expect(code).toContain('return MIN_COST * (Math.max(dx, dy) + (Math.sqrt(2) - 1) * Math.min(dx, dy));');
    expect(code).not.toContain('HEURISTIC.put');
  });

  it('gives D* Lite the straight-line distance between cells', () => {
    expect(availability(algorithmById('dstarlite')!, model, analyse(model)).note).toBeUndefined();
    const spec = toRuntimeSpec(model, algorithmById('dstarlite')!, {}, 10);
    expect(spec).toContain('hscale 1\n');
    expect(spec).toContain('pos 0,0 0 0\n');
    expect(generateMain(model, algorithmById('dstarlite')!, {}, options)).toContain('return MIN_COST * Math.sqrt(dx * dx + dy * dy);');
  });

  it('writes the map like the notation', () => {
    expect(formatGrid(model.grid!)).toContain('S.X\n.3G');
  });
});
