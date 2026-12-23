import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { ALGORITHMS } from './algorithms.ts';
import { analyse } from './analysis.ts';
import { guideLink } from './guide.ts';
import { parseNotation } from './notation.ts';

const model = (text: string) => parseNotation(text).model;

describe('guideLink', () => {
  it('gives the guide what the designer knows', () => {
    const m = model('undirected\nstart A\ngoal C\nheuristic table\nh A 2\nA -- B 1\nB -- C 2\n');
    expect(guideLink(m, analyse(m))).toBe(
      '../algorithm-guide.html#goal=path&changes=static&costs=positive&heuristic=admissible&memory=plenty&backward=yes&from=designer');
  });

  it('tells equal and negative costs, and heuristics that overestimate', () => {
    const equal = model('grid 4\nS..\n..G\n');
    expect(guideLink(equal, analyse(equal))).toContain('costs=equal&heuristic=none');
    const negative = model('directed\nstart A\ngoal B\nA -> B -1\n');
    expect(guideLink(negative, analyse(negative))).toContain('costs=negative');
    const rough = model('undirected\nstart A\ngoal B\nheuristic table\nh A 9\nA -- B 1\n');
    expect(guideLink(rough, analyse(rough))).toContain('heuristic=rough');
  });
});

describe('guideLink for problems written as text', () => {
  it('asks the questions of each kind', () => {
    const link = (text: string) => { const m = model(text); return guideLink(m, analyse(m)); };
    expect(link('mapf\na.A\n')).toContain('#goal=agents');
    expect(link('sudoku\n1...\n..2.\n.3..\n...4\n')).toContain('#goal=constraint');
    expect(link('tsp\nA 0 0\nB 1 0\nC 0 1\n')).toContain('#goal=optimise&exact=yes&heuristic=admissible');
    expect(link('planning\noption heuristic ff\nobjects a\ninit p(a)\ngoal p(a)\n')).toContain('heuristic=rough&memory=plenty&backward=no');
  });
});

describe('algorithm guide', () => {
  it('links to every algorithm of the designer, by its id', () => {
    const html = readFileSync(new URL('../../../docs/algorithm-guide.html', import.meta.url), 'utf8');
    const block = html.match(/var DESIGNER_IDS = \{([^}]*)\}/)![1];
    const ids = [...block.matchAll(/'(\w+)'/g)].map((m) => m[1]).sort();
    expect(ids).toEqual(ALGORITHMS.map((a) => a.id).sort());
  });
});
