import { useState } from 'preact/hooks';
import { type QueensModel, attackedRows, conflicts, parseState } from '../queens.ts';
import type { Trace } from '../trace.ts';

function Chessboard({ queens, label, onMove, testId }: { queens: number[]; label: string; onMove?: (row: number, col: number) => void; testId?: string }) {
  const n = queens.length;
  const attacked = attackedRows(queens);
  return (
    <div class="chessboard" role="grid" aria-label={label} data-testid={testId} data-board={queens.join(',')}
      style={{ gridTemplateColumns: `repeat(${n}, 1fr)` }}>
      {queens.flatMap((q, row) => Array.from({ length: n }, (_, col) => {
        const cls = 'square' + ((row + col) % 2 ? ' dark' : '') + (q === col ? (attacked.has(row) ? ' queen attacked' : ' queen') : '');
        const content = q === col ? '♛' : '';
        if (!onMove) return <div class={cls} role="gridcell">{content}</div>;
        return (
          <button type="button" class={cls} role="gridcell" aria-label={`Row ${row + 1}, column ${col + 1}`} onClick={() => onMove(row, col)}>
            {content}
          </button>
        );
      }))}
    </div>
  );
}

const W = 600;
const H = 170;
const PAD = { left: 36, right: 12, top: 12, bottom: 28 };

/** Score (pairs of attacking queens) of the board returned at each step; click to go to a step. */
function ScoreChart({ trace, position, onPosition }: { trace: Trace; position: number; onPosition: (p: number) => void }) {
  const [hover, setHover] = useState<number>();
  const scores = trace.result.steps.map((node) => trace.estimate(node) ?? 0);
  const n = scores.length;
  const max = Math.max(1, ...scores);
  const x = (i: number) => PAD.left + (n <= 1 ? 0 : (i / (n - 1)) * (W - PAD.left - PAD.right));
  const y = (v: number) => PAD.top + (1 - v / max) * (H - PAD.top - PAD.bottom);
  const line = scores.map((v, i) => `${i ? 'L' : 'M'}${x(i).toFixed(1)},${y(v).toFixed(1)}`).join('');
  const ticks = max <= 5 ? Array.from({ length: max + 1 }, (_, i) => i) : [0, Math.round(max / 2), max];
  const stepAt = (e: MouseEvent) => {
    const svg = e.currentTarget as SVGSVGElement;
    const r = svg.getBoundingClientRect();
    const px = ((e.clientX - r.left) / r.width) * W;
    return Math.max(0, Math.min(n - 1, Math.round(((px - PAD.left) / (W - PAD.left - PAD.right)) * (n - 1))));
  };
  const current = position > 0 ? position - 1 : undefined;
  const shown = hover ?? current;
  return (
    <figure class="score-chart">
      <figcaption>Pairs of attacking queens at each step{shown !== undefined && <span class="readout"> · step {shown + 1}: {scores[shown]}</span>}</figcaption>
      <svg viewBox={`0 0 ${W} ${H}`} role="img" aria-label={`Score at each of the ${n} steps, from ${scores[0]} to ${scores[n - 1]}`}
        data-testid="score-chart"
        onMouseMove={(e) => setHover(stepAt(e))} onMouseLeave={() => setHover(undefined)} onClick={(e) => onPosition(stepAt(e) + 1)}>
        {ticks.map((t) => (
          <g>
            <line class="grid" x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} />
            <text class="tick" x={PAD.left - 6} y={y(t) + 4} text-anchor="end">{t}</text>
          </g>
        ))}
        <text class="tick" x={PAD.left} y={H - 8}>1</text>
        <text class="tick" x={W - PAD.right} y={H - 8} text-anchor="end">{n} steps</text>
        <path class="score-line" d={line} />
        {shown !== undefined && (
          <g>
            <line class="crosshair" x1={x(shown)} x2={x(shown)} y1={PAD.top} y2={H - PAD.bottom} />
            <circle class="score-dot" cx={x(shown)} cy={y(scores[shown])} r={5} />
          </g>
        )}
      </svg>
    </figure>
  );
}

interface Props {
  queens: QueensModel;
  trace?: Trace;
  position: number;
  current?: string;
  onPosition: (p: number) => void;
  onChange: (q: QueensModel) => void;
}

/** N-Queens: the start board (click a square to move the queen of its row), the board of the current step and the score. */
export function QueensView({ queens, trace, position, current, onPosition, onChange }: Props) {
  const board = current ? parseState(current) : undefined;
  return (
    <div class="queens-view" data-testid="queens-view">
      <div class="boards">
        <figure>
          <Chessboard queens={queens.start} label="Start board" testId="start-queens"
            onMove={(row, col) => onChange({ ...queens, start: queens.start.map((c, r) => (r === row ? col : c)) })} />
          <figcaption>Start: {conflicts(queens.start)} attacking pairs</figcaption>
        </figure>
        {board && (
          <figure>
            <Chessboard queens={board} label="Board at this step" testId="current-queens" />
            <figcaption>Step {position}: {conflicts(board)} attacking pairs</figcaption>
          </figure>
        )}
      </div>
      <p class="hint">Click a square of the start board to move the queen of its row there. Attacked queens are red.</p>
      {trace && trace.length > 0 && <ScoreChart trace={trace} position={position} onPosition={onPosition} />}
    </div>
  );
}
