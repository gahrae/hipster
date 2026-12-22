import { describe, expect, it } from 'vitest';
import { analyse } from './analysis.ts';
import { defaultCompareIds, extraCost } from './compare.ts';
import { parseNotation } from './notation.ts';

describe('compare', () => {
  it('shows how much more a path costs', () => {
    expect(extraCost(418, 418)).toBeUndefined();
    expect(extraCost(450, 418)).toBe('+8%');
    expect(extraCost(100.5, 100)).toBe('+0.5%');
    expect(extraCost(-1, -3)).toBe('+2');
  });

  it('checks the classic algorithms that can run', () => {
    const plain = parseNotation('undirected\nstart A\ngoal B\nA -- B 1\n').model;
    expect(defaultCompareIds(plain, analyse(plain))).toEqual(['bfs', 'dijkstra', 'bidirectional', 'astar', 'gbfs', 'idastar']);
    const negative = parseNotation('directed\nstart A\ngoal B\nA -> B -1\n').model;
    expect(defaultCompareIds(negative, analyse(negative))).not.toContain('dijkstra');
  });
});
