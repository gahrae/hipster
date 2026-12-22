/** Where the side panels are, their widths, and which ones are hidden. Saved in the browser. */

export type PanelId = 'problem' | 'search';
export type Slot = PanelId | 'canvas';

export interface Layout {
  /** From left to right; the canvas is always there. */
  order: Slot[];
  collapsed: Record<PanelId, boolean>;
  widths: Record<PanelId, number>;
}

export const MIN_WIDTH = 240;
export const MAX_WIDTH = 720;
const KEY = 'hipster-designer:layout';

export function defaultLayout(): Layout {
  return {
    order: ['problem', 'canvas', 'search'],
    collapsed: { problem: false, search: false },
    widths: { problem: 330, search: 370 },
  };
}

export function clampWidth(width: number): number {
  return Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, Math.round(width)));
}

/** Moves a panel one place to the left (-1) or to the right (1), past the canvas or the other panel. */
export function movePanel(layout: Layout, id: PanelId, direction: -1 | 1): Layout {
  const order = layout.order.slice();
  const i = order.indexOf(id);
  const j = i + direction;
  if (j < 0 || j >= order.length) return layout;
  [order[i], order[j]] = [order[j], order[i]];
  return { ...layout, order };
}

/** The side of the canvas the panel is on. */
export function sideOf(layout: Layout, id: PanelId): 'left' | 'right' {
  return layout.order.indexOf(id) < layout.order.indexOf('canvas') ? 'left' : 'right';
}

export function setCollapsed(layout: Layout, id: PanelId, collapsed: boolean): Layout {
  return layout.collapsed[id] === collapsed ? layout : { ...layout, collapsed: { ...layout.collapsed, [id]: collapsed } };
}

export function setWidth(layout: Layout, id: PanelId, width: number): Layout {
  return { ...layout, widths: { ...layout.widths, [id]: clampWidth(width) } };
}

/** Reads a saved layout, or the default one if there is none or it isn't valid. */
export function parseLayout(data: unknown): Layout {
  const base = defaultLayout();
  if (!data || typeof data !== 'object') return base;
  const d = data as Partial<Layout>;
  const order = Array.isArray(d.order) && d.order.length === 3 && [...base.order].sort().join() === [...d.order].sort().join()
    ? (d.order as Slot[]) : base.order;
  const ids: PanelId[] = ['problem', 'search'];
  const collapsed = { ...base.collapsed };
  const widths = { ...base.widths };
  for (const id of ids) {
    if (typeof d.collapsed?.[id] === 'boolean') collapsed[id] = d.collapsed[id];
    const w = d.widths?.[id];
    if (typeof w === 'number' && Number.isFinite(w)) widths[id] = clampWidth(w);
  }
  return { order, collapsed, widths };
}

export function loadLayout(): Layout {
  try {
    return parseLayout(JSON.parse(localStorage.getItem(KEY) ?? 'null'));
  } catch {
    return defaultLayout();
  }
}

export function saveLayout(layout: Layout): void {
  try {
    localStorage.setItem(KEY, JSON.stringify(layout));
  } catch {
    // Storage full or disabled
  }
}
