import { describe, expect, it } from 'vitest';
import { algorithmById } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { generateMain, generateTest } from './codegen.ts';
import { guideLink } from './guide.ts';
import { formatNotation, parseNotation } from './notation.ts';
import { toRuntimeSpec } from './spec.ts';

const text = 'directed\nobjectives time toll\nstart A\ngoal C\n\nA -> B 7 1\nB -> C 2 2\nA -> C 1 7\n';
const options = { packageName: 'com.example', className: 'Routes' };

describe('graphs with two costs', () => {
  it('round-trip', () => {
    const { model, diagnostics } = parseNotation(text);
    expect(diagnostics).toEqual([]);
    expect(model.objectives).toEqual(['time', 'toll']);
    expect(model.edges[0]).toEqual({ from: 'A', to: 'B', weight: 7, weight2: 1 });
    expect(formatNotation(model)).toBe(text);
  });

  it('need both costs on every edge, and no heuristic', () => {
    expect(parseNotation('objectives time toll\nA -- B 1\n').diagnostics[0]).toMatchObject({ line: 2, message: expect.stringContaining('write both') });
    expect(parseNotation('objectives time\n').diagnostics[0].message).toContain('names of the two costs');
    expect(parseNotation('objectives time toll\nheuristic distance\nA -- B 1 1\n').diagnostics[0]).toMatchObject({ line: 1 });
    const negative = parseNotation('objectives time toll\nstart A\ngoal B\nA -- B 1 -1\n').model;
    expect(analyse(negative).blocking).toBe(true);
  });

  it('run only with Multiobjective LS', () => {
    const { model } = parseNotation(text);
    const a = analyse(model);
    expect(availability(algorithmById('multiobjective')!, model, a).enabled).toBe(true);
    expect(availability(algorithmById('astar')!, model, a).enabled).toBe(false);
    const plain = parseNotation('undirected\nstart A\ngoal B\nA -- B\n').model;
    expect(availability(algorithmById('multiobjective')!, plain, analyse(plain)).enabled).toBe(false);
    expect(guideLink(model, a)).toContain('goal=multi');
    expect(toRuntimeSpec(model, algorithmById('multiobjective')!, {}, 100)).toContain('objectives 2\nedge A B 7 1\n');
  });

  it('generate a cost class named after the objectives, and a test of the front', () => {
    const { model } = parseNotation(text);
    const code = generateMain(model, algorithmById('multiobjective')!, {}, options);
    expect(code).toContain('public final double time;');
    expect(code).toContain('.connect("A").to("B").withEdge(new Cost(7d, 1d))');
    expect(code).toContain('return Hipster.createMultiobjectiveLS(problem()).search(GOAL).getGoalNodes();');
    const test = generateTest(algorithmById('multiobjective')!, options, { found: true, front: [[1, 7], [9, 3]], objectives: ['time', 'toll'] });
    expect(test).toContain('{1d, 7d},');
    expect(test).toContain('found.add(new double[]{c.time, c.toll});');
  });
});
