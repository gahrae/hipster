import { describe, expect, it } from 'vitest';
import { algorithmById } from './algorithms.ts';
import { generateMain, generateProject, generateTest, validClassName, validPackageName, generateReadme } from './codegen.ts';
import { placeNodes } from './model.ts';
import { parseNotation } from './notation.ts';
import { decodeShare, encodeShare, makeFragment, readFragment } from './share.ts';
import { toRuntimeSpec } from './spec.ts';
import { zip } from './zip.ts';

const model = placeNodes(parseNotation('directed\nA -> B 4\nB -> C 0.5\nstart A\ngoal C\nheuristic table\nh A 2').model);
const options = { packageName: 'com.example', className: 'Route' };

describe('generateMain', () => {
  it('builds the graph and runs the algorithm', () => {
    const code = generateMain(model, algorithmById('astar')!, {}, options);
    expect(code).toContain('package com.example;');
    expect(code).toContain('public class Route {');
    expect(code).toContain('.connect("A").to("B").withEdge(4d)');
    expect(code).toContain('.connect("B").to("C").withEdge(0.5d)');
    expect(code).toContain('.createDirectedGraph();');
    expect(code).toContain('HEURISTIC.put("A", 2d);');
    expect(code).toContain('.useHeuristicFunction(heuristic())');
    expect(code).toContain('Hipster.createAStar(problem()).search(GOAL).getGoalNode();');
  });

  it('gets hipster-core from JitPack', () => {
    const pom = generateProject(model, algorithmById('astar')!, {}, options).find((f) => f.path === 'pom.xml')!.content;
    expect(pom).toContain('<url>https://jitpack.io</url>');
    expect(pom).toContain('<groupId>com.github.gahrae.hipster</groupId>');
    expect(pom).toContain('<version>v1.1.0</version>');
  });

  it('runs AD* with each epsilon down to 1', () => {
    const code = generateMain(model, algorithmById('adstar')!, { epsilon: 2, decrement: 0.5 }, options);
    expect(code).toContain('ADStarForward<Double, String, Double, ADStarNodeImpl<Double, String, Double>>.Iterator it = Hipster.createADStar(components()).iterator();');
    expect(code).toContain('for (double epsilon = 2d; ; epsilon = Math.max(1, epsilon - 0.5d)) {');
    expect(code).toContain('public static ADStarNodeImpl<Double, String, Double> solve() {');
    const test = generateTest(algorithmById('adstar')!, options, { found: true, path: ['A', 'B', 'C'], cost: 4.5 });
    expect(test).toContain('ADStarNodeImpl<Double, String, Double> goal = Route.solve();');
    expect(test).toContain('import es.usc.citius.hipster.model.impl.ADStarNodeImpl;');
  });

  it('passes the parameters', () => {
    expect(generateMain(model, algorithmById('iddfs')!, { maxDepth: 7, prune: false }, options))
      .toContain('Hipster.createIterativeDeepeningSearch(problem(), 7, false)');
    expect(generateMain(model, algorithmById('arastar')!, {}, options))
      .toContain('Hipster.createARAStar(components(), 3d, 0.5d).iterator()');
  });

  it('does not use the heuristic for Dijkstra', () => {
    const code = generateMain(model, algorithmById('dijkstra')!, {}, options);
    expect(code).not.toContain('HEURISTIC');
    expect(code).toContain('.takeCostsFromEdges()\n                .build();');
  });

  it('gives D* Lite the straight-line heuristic between states', () => {
    const m = placeNodes(parseNotation('undirected\nA -- B 10\nstart A\ngoal B\nheuristic distance\npos A 0 0\npos B 5 0').model);
    const code = generateMain(m, algorithmById('dstarlite')!, {}, options);
    expect(code).toContain('private static final double SCALE = 2;');
    expect(code).toContain('Hipster.createDStarLite(components(), heuristic())');
    expect(generateMain(model, algorithmById('dstarlite')!, {}, options)).toContain('Hipster.createDStarLite(components(), null)');
  });
});

describe('generateTest', () => {
  it('checks the path and, for optimal algorithms, the cost', () => {
    const test = generateTest(algorithmById('astar')!, options, { found: true, path: ['A', 'B', 'C'], cost: 4.5 });
    expect(test).toContain(' * The designer found the path A, B, C (cost 4.5).');
    expect(test).toContain('assertTrue(connected(graph, path.get(i - 1), path.get(i))');
    expect(test).toContain('assertEquals(4.5d, goal.getCost(), 1e-6);');
    const greedy = generateTest(algorithmById('gbfs')!, options, { found: true, path: ['A', 'C'], cost: 9 });
    expect(greedy).toContain('void findsAPath()');
    expect(greedy).not.toContain('assertEquals');
  });

  it('checks that there is no path', () => {
    expect(generateTest(algorithmById('bfs')!, options, { found: false })).toContain('assertNull(Route.solve());');
  });

  it('is only part of the project after a run', () => {
    const def = algorithmById('bfs')!;
    expect(generateProject(model, def, {}, options).map((f) => f.path)).toEqual(['pom.xml', 'src/main/java/com/example/Route.java', 'README.md']);
    expect(generateProject(model, def, {}, options, { found: false }).map((f) => f.path)).toContain('src/test/java/com/example/RouteTest.java');
  });
});

describe('generateReadme', () => {
  it('explains how to run the project', () => {
    const readme = generateReadme(model, algorithmById('astar')!, options, { found: true, path: ['A', 'B'], cost: 1 },
      { designer: 'https://example.org/designer/', problem: 'https://example.org/designer/#g=abc&a=astar' });
    expect(readme).toContain('# Route');
    expect(readme).toContain('[Open this problem in the designer](https://example.org/designer/#g=abc&a=astar)');
    expect(readme).toContain('Maven downloads hipster-core v1.1.0 from [JitPack]');
    expect(readme).not.toContain('mvn install');
    expect(readme).toContain('mvn compile exec:java');
    expect(readme).toContain('mvn test');
    expect(generateReadme(model, algorithmById('bfs')!, options)).not.toContain('mvn test');
  });
});

describe('names', () => {
  it('validates Java names', () => {
    expect(validClassName('Route')).toBe(true);
    expect(validClassName('route')).toBe(false);
    expect(validPackageName('com.example')).toBe(true);
    expect(validPackageName('com.class')).toBe(false);
  });
});

describe('toRuntimeSpec', () => {
  it('lists the problem for the Java runtime', () => {
    expect(toRuntimeSpec(model, algorithmById('wastar')!, { weight: 1.5 }, 1000)).toBe(
      'graph directed\nedge A B 4\nedge B C 0.5\nstart A\ngoal C\nh A 2\nalgorithm wastar\nparam weight 1.5\nlimit 1000\n');
  });
});

describe('share', () => {
  it('encodes the text in the URL fragment', () => {
    const text = 'undirected\nÁ -- B 4 # ünïcode\n';
    expect(decodeShare(encodeShare(text))).toBe(text);
    expect(readFragment(makeFragment(text, 'astar'))).toEqual({ text, algorithm: 'astar' });
    expect(decodeShare('%%%')).toBeUndefined();
  });
});

describe('zip', () => {
  it('writes the local headers and the end of the central directory', () => {
    const data = zip([{ path: 'a.txt', content: 'hello' }]);
    const view = new DataView(data.buffer);
    expect(view.getUint32(0, true)).toBe(0x04034b50);
    expect(view.getUint32(14, true)).toBe(0x3610a686); // CRC-32 of "hello"
    expect(view.getUint32(data.length - 22, true)).toBe(0x06054b50);
  });
});
