import { describe, expect, it } from 'vitest';
import { EXAMPLES } from './examples.ts';
import { formatNotation, parseNotation } from './notation.ts';

describe('parseNotation', () => {
  it('reads edges, start, goal, heuristic and positions', () => {
    const { model, diagnostics } = parseNotation(`
      # comment
      undirected
      A -- B 4
      B -- C          # weight 1
      start A
      goal C
      heuristic table
      h A 5
      pos A 10 20
    `);
    expect(diagnostics).toEqual([]);
    expect(model.directed).toBe(false);
    expect(model.nodes.map((n) => n.name)).toEqual(['A', 'B', 'C']);
    expect(model.edges).toEqual([{ from: 'A', to: 'B', weight: 4 }, { from: 'B', to: 'C', weight: 1 }]);
    expect(model.start).toBe('A');
    expect(model.goal).toBe('C');
    expect(model.heuristic).toBe('table');
    expect(model.table).toEqual({ A: 5 });
    expect(model.nodes[0]).toEqual({ name: 'A', x: 10, y: 20 });
  });

  it('reads directed edges in both directions', () => {
    const { model, diagnostics } = parseNotation('directed\nA -> B 2\nC <- B -1.5\n');
    expect(diagnostics).toEqual([]);
    expect(model.edges).toEqual([{ from: 'A', to: 'B', weight: 2 }, { from: 'B', to: 'C', weight: -1.5 }]);
  });

  it('uses the table heuristic when there are h lines', () => {
    expect(parseNotation('A -- B\nh A 3').model.heuristic).toBe('table');
  });

  it('reports errors by line, with suggestions', () => {
    const { diagnostics } = parseNotation('undirected\nA -- B x\nstrat A\nA--B\nA -> B\nA ~ B\nC -- D 1 2\nnode a-b\n');
    expect(diagnostics.map((d) => [d.line, d.message])).toEqual([
      [2, "The weight must be a number, not 'x'"],
      [3, "Unknown line (did you mean 'start'?). Edges are written \"A -- B 4\""],
      [4, 'Put spaces around the edge operator, as in "A -- B 4"'],
      [5, 'This graph is undirected: use -- for its edges (or write "directed" at the top)'],
      [6, "Unknown edge operator '~': use -- (undirected) or -> (directed)"],
      [7, 'Two costs need an "objectives" line naming them, like "objectives time toll"'],
      [8, "Invalid name 'a-b': use letters, digits, '_' and '.'"],
    ]);
  });

  it('rejects invalid names and a second graph type', () => {
    const { diagnostics } = parseNotation('directed\nundirected\nnode a$b\n');
    expect(diagnostics.map((d) => d.line)).toEqual([2, 3]);
  });
});

describe('formatNotation', () => {
  it('round-trips every example', () => {
    for (const example of EXAMPLES) {
      const { model, diagnostics } = parseNotation(example.text);
      expect(diagnostics, example.id).toEqual([]);
      const again = parseNotation(formatNotation(model));
      expect(again.diagnostics).toEqual([]);
      expect(again.model).toEqual(model);
    }
  });

  it('writes isolated nodes without a position', () => {
    const text = formatNotation(parseNotation('directed\nA -> B 2.5\nnode C\nstart A\ngoal B').model);
    expect(text).toBe('directed\nstart A\ngoal B\n\nA -> B 2.5\n\nnode C\n');
  });
});
