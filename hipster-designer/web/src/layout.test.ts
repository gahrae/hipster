import { describe, expect, it } from 'vitest';
import { MAX_WIDTH, defaultLayout, movePanel, parseLayout, setCollapsed, setWidth, sideOf } from './layout.ts';

describe('layout', () => {
  it('moves panels past the canvas and each other', () => {
    let l = defaultLayout();
    expect(sideOf(l, 'problem')).toBe('left');
    l = movePanel(l, 'problem', 1);
    expect(l.order).toEqual(['canvas', 'problem', 'search']);
    expect(sideOf(l, 'problem')).toBe('right');
    l = movePanel(l, 'problem', 1);
    expect(l.order).toEqual(['canvas', 'search', 'problem']);
    expect(movePanel(l, 'problem', 1)).toBe(l);
  });

  it('keeps widths in range and reads saved layouts safely', () => {
    expect(setWidth(defaultLayout(), 'search', 5000).widths.search).toBe(MAX_WIDTH);
    const saved = setCollapsed(movePanel(defaultLayout(), 'search', -1), 'problem', true);
    expect(parseLayout(JSON.parse(JSON.stringify(saved)))).toEqual(saved);
    expect(parseLayout({ order: ['canvas', 'canvas', 'x'], widths: { problem: 'wide' } })).toEqual(defaultLayout());
    expect(parseLayout(null)).toEqual(defaultLayout());
  });
});
