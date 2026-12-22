import { useState } from 'preact/hooks';
import { formatNumber } from '../notation.ts';
import type { Trace } from '../trace.ts';

const W = 320;
const H = 200;
const PAD = { left: 40, right: 14, top: 12, bottom: 34 };

interface Props {
  trace: Trace;
  names: [string, string];
  selected: number;
  onSelect: (i: number) => void;
}

/** The Pareto front: each route as a point (first cost across, second up) and as a row of a table. */
export function FrontPanel({ trace, names, selected, onSelect }: Props) {
  const [hover, setHover] = useState<number>();
  const front = trace.result.front ?? [];
  const points = front.map((node) => ({ a: trace.cost(node) ?? 0, b: trace.estimate(node) ?? 0, path: trace.path(node) }));
  if (!points.length) return null;
  const maxA = Math.max(...points.map((p) => p.a));
  const maxB = Math.max(...points.map((p) => p.b));
  const minA = Math.min(...points.map((p) => p.a));
  const minB = Math.min(...points.map((p) => p.b));
  const spanA = maxA - minA || 1;
  const spanB = maxB - minB || 1;
  const x = (v: number) => PAD.left + ((v - minA) / spanA) * (W - PAD.left - PAD.right);
  const y = (v: number) => H - PAD.bottom - ((v - minB) / spanB) * (H - PAD.top - PAD.bottom);
  const shown = hover ?? selected;
  // The staircase of the front, from the cheapest in the first cost to the cheapest in the second
  const steps = points.map((p, i) => `${i ? 'L' + x(p.a).toFixed(1) + ',' + y(points[i - 1].b).toFixed(1) + 'L' : 'M'}${x(p.a).toFixed(1)},${y(p.b).toFixed(1)}`).join('');
  return (
    <section class="front" data-testid="front">
      <h3>Pareto front: {points.length} {points.length === 1 ? 'route' : 'routes'}</h3>
      <p class="hint">No route beats another one on both {names[0]} and {names[1]}. Select one to show it on the graph.</p>
      <figure class="front-chart">
        <svg viewBox={`0 0 ${W} ${H}`} role="img" data-testid="front-chart"
          aria-label={`${points.length} routes: ${points.map((p) => `${names[0]} ${formatNumber(p.a)}, ${names[1]} ${formatNumber(p.b)}`).join('; ')}`}>
          <line class="axis" x1={PAD.left} x2={W - PAD.right} y1={H - PAD.bottom} y2={H - PAD.bottom} />
          <line class="axis" x1={PAD.left} x2={PAD.left} y1={PAD.top} y2={H - PAD.bottom} />
          <text class="tick" x={PAD.left} y={H - PAD.bottom + 14} text-anchor="middle">{formatNumber(minA)}</text>
          <text class="tick" x={W - PAD.right} y={H - PAD.bottom + 14} text-anchor="end">{formatNumber(maxA)}</text>
          <text class="axis-title" x={(W + PAD.left) / 2} y={H - 4} text-anchor="middle">{names[0]} →</text>
          <text class="tick" x={PAD.left - 6} y={H - PAD.bottom} text-anchor="end">{formatNumber(minB)}</text>
          <text class="tick" x={PAD.left - 6} y={PAD.top + 8} text-anchor="end">{formatNumber(maxB)}</text>
          <text class="axis-title" x={12} y={(H - PAD.bottom + PAD.top) / 2} text-anchor="middle"
            transform={`rotate(-90 12 ${(H - PAD.bottom + PAD.top) / 2})`}>{names[1]} →</text>
          {points.length > 1 && <path class="front-line" d={steps} />}
          {points.map((p, i) => (
            <g class={'front-point' + (i === shown ? ' selected' : '')}
              onMouseEnter={() => setHover(i)} onMouseLeave={() => setHover(undefined)} onClick={() => onSelect(i)}>
              <circle class="hit" cx={x(p.a)} cy={y(p.b)} r={12} />
              <circle class="dot" cx={x(p.a)} cy={y(p.b)} r={i === shown ? 7 : 5} />
              {i === shown && (
                <text class="point-label" x={x(p.a) + (x(p.a) > W / 2 ? -10 : 10)} y={y(p.b) - 10}
                  text-anchor={x(p.a) > W / 2 ? 'end' : 'start'}>
                  {formatNumber(p.a)}, {formatNumber(p.b)}
                </text>
              )}
            </g>
          ))}
        </svg>
      </figure>
      <table class="steps front-table">
        <thead><tr><th>{names[0]}</th><th>{names[1]}</th><th>Route</th></tr></thead>
        <tbody>
          {points.map((p, i) => (
            <tr class={i === selected ? 'current' : ''} onClick={() => onSelect(i)} data-testid="front-row">
              <td>{formatNumber(p.a)}</td><td>{formatNumber(p.b)}</td><td>{p.path.join(' → ')}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </section>
  );
}
