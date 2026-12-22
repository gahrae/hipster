import { useEffect, useRef, useState } from 'preact/hooks';
import { type GridModel, cellName, cellOf, cost, gridEstimate, paintCell } from '../grid.ts';
import { formatNumber } from '../notation.ts';
import type { Overlay } from './GraphCanvas.tsx';

/** What a click or a drag does: paint a cost (0 is a wall, 1 a free cell), or place the start or the goal. */
export type GridTool = number | 'start' | 'goal';

interface Props {
  grid: GridModel;
  tool: GridTool;
  overlay?: Overlay;
  onChange: (grid: GridModel) => void;
}

function cellColor(c: number): string {
  if (c === 0) return '#3e4c59';
  if (c === 1) return '#ffffff';
  // Darker for more expensive cells
  return `hsl(35, 50%, ${92 - (c - 2) * 5.5}%)`;
}

interface Layout {
  size: number;
  ox: number;
  oy: number;
}

export function GridCanvas({ grid, tool, overlay, onChange }: Props) {
  const wrapper = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const [box, setBox] = useState({ width: 600, height: 400 });
  const [hover, setHover] = useState<[number, number]>();
  // Grid being painted (committed when the mouse button is released)
  const draft = useRef<GridModel | undefined>(undefined);
  const [, redraw] = useState(0);

  useEffect(() => {
    const observer = new ResizeObserver(([entry]) => {
      setBox({ width: entry.contentRect.width, height: entry.contentRect.height });
    });
    observer.observe(wrapper.current!);
    return () => observer.disconnect();
  }, []);

  const shown = draft.current ?? grid;
  const size = Math.max(4, Math.min(48, Math.floor(Math.min((box.width - 16) / shown.width, (box.height - 16) / shown.height))));
  const layout: Layout = {
    size,
    ox: Math.floor((box.width - size * shown.width) / 2),
    oy: Math.floor((box.height - size * shown.height) / 2),
  };

  useEffect(() => {
    const c = canvas.current!;
    const ratio = window.devicePixelRatio || 1;
    c.width = Math.round(box.width * ratio);
    c.height = Math.round(box.height * ratio);
    const ctx = c.getContext('2d')!;
    ctx.setTransform(ratio, 0, 0, ratio, 0, 0);
    draw(ctx, shown, layout, box, overlay);
  });

  const cellAt = (e: PointerEvent): [number, number] | undefined => {
    const r = canvas.current!.getBoundingClientRect();
    const x = Math.floor((e.clientX - r.left - layout.ox) / layout.size);
    const y = Math.floor((e.clientY - r.top - layout.oy) / layout.size);
    return x >= 0 && y >= 0 && x < shown.width && y < shown.height ? [x, y] : undefined;
  };

  const paint = (e: PointerEvent) => {
    const cell = cellAt(e);
    if (!cell) return;
    // The right button erases
    const t: GridTool = e.buttons === 2 ? 1 : tool;
    const next = paintCell(draft.current ?? grid, cell[0], cell[1], t);
    if (next !== (draft.current ?? grid)) {
      draft.current = next;
      redraw((n) => n + 1);
    }
  };

  const commit = () => {
    if (draft.current) {
      const g = draft.current;
      draft.current = undefined;
      onChange(g);
    }
  };

  const hovered = hover && hover[0] < shown.width && hover[1] < shown.height ? hover : undefined;
  const hoverCost = hovered ? cost(shown, hovered[0], hovered[1]) : 0;
  const visits = hovered ? overlay?.counts.get(cellName(...hovered)) : undefined;

  return (
    <div class="grid-area">
      <div class="grid-wrapper" ref={wrapper}>
        <canvas
          ref={canvas}
          data-testid="grid-canvas"
          aria-label="Grid: click or drag to paint cells"
          style={{ width: `${box.width}px`, height: `${box.height}px` }}
          onPointerDown={(e) => {
            (e.target as HTMLCanvasElement).setPointerCapture(e.pointerId);
            paint(e);
          }}
          onPointerMove={(e) => {
            setHover(cellAt(e));
            if (e.buttons && tool !== 'start' && tool !== 'goal') paint(e);
          }}
          onPointerUp={commit}
          onPointerCancel={commit}
          onPointerLeave={() => setHover(undefined)}
          onContextMenu={(e) => e.preventDefault()}
        />
      </div>
      <p class="grid-status" data-testid="grid-status">
        {hovered
          ? <>Cell {cellName(...hovered)}: {hoverCost === 0 ? 'wall' : <>cost {hoverCost}{shown.heuristic === 'distance' && shown.goal ? <>, h {formatNumber(gridEstimate(shown, ...hovered))}</> : ''}</>}{visits ? <>, expanded{visits > 1 ? ` ${visits} times` : ''}</> : ''}</>
          : <>{shown.width} × {shown.height} cells. Click or drag to paint; right-click erases.</>}
      </p>
    </div>
  );
}

function draw(ctx: CanvasRenderingContext2D, grid: GridModel, { size, ox, oy }: Layout, box: { width: number; height: number }, overlay?: Overlay) {
  ctx.clearRect(0, 0, box.width, box.height);
  ctx.font = `${Math.round(size * 0.55)}px system-ui, sans-serif`;
  ctx.textAlign = 'center';
  ctx.textBaseline = 'middle';
  for (let y = 0; y < grid.height; y++) {
    for (let x = 0; x < grid.width; x++) {
      const c = cost(grid, x, y);
      ctx.fillStyle = cellColor(c);
      ctx.fillRect(ox + x * size, oy + y * size, size, size);
      if (c > 1 && size >= 14) {
        ctx.fillStyle = '#7c5e10';
        ctx.fillText(String(c), ox + (x + 0.5) * size, oy + (y + 0.5) * size);
      }
    }
  }
  if (overlay) {
    for (const [state, count] of overlay.counts) {
      const [x, y] = cellOf(state);
      ctx.fillStyle = count > 1 ? 'rgba(221, 107, 32, 0.55)' : 'rgba(246, 173, 85, 0.5)';
      ctx.fillRect(ox + x * size, oy + y * size, size, size);
    }
  }
  if (size >= 8) {
    ctx.strokeStyle = 'rgba(100, 116, 139, 0.25)';
    ctx.lineWidth = 1;
    ctx.beginPath();
    for (let x = 0; x <= grid.width; x++) {
      ctx.moveTo(ox + x * size + 0.5, oy);
      ctx.lineTo(ox + x * size + 0.5, oy + grid.height * size);
    }
    for (let y = 0; y <= grid.height; y++) {
      ctx.moveTo(ox, oy + y * size + 0.5);
      ctx.lineTo(ox + grid.width * size, oy + y * size + 0.5);
    }
    ctx.stroke();
  }
  if (overlay && overlay.path.length) {
    ctx.strokeStyle = overlay.solution ? '#2f855a' : '#2b6cb0';
    ctx.lineWidth = Math.max(2, size * 0.25);
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    ctx.beginPath();
    overlay.path.forEach((state, i) => {
      const [x, y] = cellOf(state);
      const px = ox + (x + 0.5) * size;
      const py = oy + (y + 0.5) * size;
      if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
    });
    ctx.stroke();
  }
  if (overlay?.paths) {
    const n = overlay.paths.length;
    ctx.lineWidth = Math.max(1.5, size * 0.16);
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';
    overlay.paths.forEach(({ path, color }, k) => {
      // Side by side, so paths that share cells stay visible
      const offset = n > 1 ? (k - (n - 1) / 2) * Math.min(size * 0.5 / n, size * 0.15) : 0;
      ctx.strokeStyle = color;
      ctx.beginPath();
      path.forEach((state, i) => {
        const [x, y] = cellOf(state);
        const px = ox + (x + 0.5) * size + offset;
        const py = oy + (y + 0.5) * size + offset;
        if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
      });
      ctx.stroke();
    });
  }
  if (overlay?.current) {
    const [x, y] = cellOf(overlay.current);
    ctx.strokeStyle = '#c53030';
    ctx.lineWidth = Math.max(2, size * 0.12);
    ctx.strokeRect(ox + x * size + 1, oy + y * size + 1, size - 2, size - 2);
  }
  for (const [p, color, label] of [[grid.start, '#2f855a', 'S'], [grid.goal, '#c53030', 'G']] as const) {
    if (!p) continue;
    const px = ox + (p[0] + 0.5) * size;
    const py = oy + (p[1] + 0.5) * size;
    ctx.fillStyle = color;
    ctx.beginPath();
    ctx.arc(px, py, size * 0.42, 0, 2 * Math.PI);
    ctx.fill();
    if (size >= 10) {
      ctx.fillStyle = '#ffffff';
      ctx.font = `bold ${Math.round(size * 0.5)}px system-ui, sans-serif`;
      ctx.fillText(label, px, py + 1);
    }
  }
}
