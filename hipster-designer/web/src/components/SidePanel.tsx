import type { ComponentChildren } from 'preact';
import { useRef } from 'preact/hooks';
import { MAX_WIDTH, MIN_WIDTH } from '../layout.ts';

interface Props {
  id: string;
  title: string;
  side: 'left' | 'right';
  width: number;
  collapsed: boolean;
  canMoveLeft: boolean;
  canMoveRight: boolean;
  onMove: (direction: -1 | 1) => void;
  onCollapse: (collapsed: boolean) => void;
  onWidth: (width: number) => void;
  children: ComponentChildren;
}

/** A side panel that can be moved to either side of the canvas, resized, and hidden. */
export function SidePanel(p: Props) {
  const drag = useRef<{ x: number; width: number } | undefined>(undefined);
  // Dragging towards the canvas makes the panel wider
  const grow = p.side === 'left' ? 1 : -1;

  if (p.collapsed) {
    return (
      <aside class={`panel collapsed ${p.side}`} data-panel={p.id} aria-label={p.title}>
        <button type="button" class="expand" onClick={() => p.onCollapse(false)} title={`Show the ${p.title} panel`} aria-label={`Show the ${p.title} panel`}>
          <span>{p.title}</span>
        </button>
      </aside>
    );
  }

  return (
    <aside class={`panel ${p.side}`} data-panel={p.id} aria-label={p.title} style={{ width: `${p.width}px` }}>
      <div class="panel-header">
        <h2>{p.title}</h2>
        <span class="spacer" />
        <button type="button" class="icon" disabled={!p.canMoveLeft} onClick={() => p.onMove(-1)} title="Move left" aria-label={`Move the ${p.title} panel left`}>←</button>
        <button type="button" class="icon" disabled={!p.canMoveRight} onClick={() => p.onMove(1)} title="Move right" aria-label={`Move the ${p.title} panel right`}>→</button>
        <button type="button" class="icon" onClick={() => p.onCollapse(true)} title="Hide" aria-label={`Hide the ${p.title} panel`}>{p.side === 'left' ? '«' : '»'}</button>
      </div>
      <div class="panel-body">{p.children}</div>
      <div
        class="resizer"
        role="separator"
        aria-orientation="vertical"
        aria-label={`Resize the ${p.title} panel`}
        aria-valuemin={MIN_WIDTH}
        aria-valuemax={MAX_WIDTH}
        aria-valuenow={p.width}
        tabIndex={0}
        onPointerDown={(e) => {
          (e.target as HTMLElement).setPointerCapture(e.pointerId);
          drag.current = { x: e.clientX, width: p.width };
        }}
        onPointerMove={(e) => {
          if (drag.current) p.onWidth(drag.current.width + grow * (e.clientX - drag.current.x));
        }}
        onPointerUp={() => { drag.current = undefined; }}
        onPointerCancel={() => { drag.current = undefined; }}
        onKeyDown={(e) => {
          const step = e.shiftKey ? 50 : 10;
          if (e.key === 'ArrowLeft') p.onWidth(p.width - grow * step);
          else if (e.key === 'ArrowRight') p.onWidth(p.width + grow * step);
          else return;
          e.preventDefault();
        }}
      />
    </aside>
  );
}
