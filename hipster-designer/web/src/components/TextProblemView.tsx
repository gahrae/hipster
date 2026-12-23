import { useEffect, useMemo, useState } from 'preact/hooks';
import { formatNumber } from '../notation.ts';
import {
  type TextProblem, KINDS, jointCells, option, parseAgents, parseCities, parseSokoban, parseSokobanState, parseSudoku, runtimeBody,
} from '../textproblem.ts';
import type { Trace } from '../trace.ts';

interface Props {
  problem: TextProblem;
  trace?: Trace;
  position: number;
}

/** The node shown: the goal at the end of a run that found one, else the node of the current step. */
function shownNode(trace: Trace | undefined, position: number): number | undefined {
  if (!trace) return undefined;
  if (position >= trace.length && trace.goalNode !== undefined) return trace.goalNode;
  return position > 0 ? trace.nodeAt(Math.min(position, trace.length) - 1) : undefined;
}

export function TextProblemView({ problem, trace, position }: Props) {
  const node = shownNode(trace, position);
  const atGoal = trace !== undefined && node !== undefined && node === trace.goalNode && position >= trace.length;
  let view;
  try {
    switch (problem.kind) {
      case 'sokoban': view = <SokobanBoard problem={problem} state={node !== undefined ? trace!.state(node) : undefined} />; break;
      case 'sudoku': view = <SudokuBoard problem={problem} state={node !== undefined ? trace!.state(node) : undefined} />; break;
      case 'tsp': view = <TspMap problem={problem} state={node !== undefined ? trace!.state(node) : undefined} />; break;
      case 'alignment': view = <AlignmentMatrix problem={problem} trace={trace} position={position} node={node} />; break;
      case 'mapf': view = <AgentsBoard problem={problem} trace={trace} node={node} atGoal={atGoal} />; break;
      default: view = <StateBox problem={problem} trace={trace} node={node} />;
    }
  } catch (e) {
    view = <p class="error">{(e as Error).message}</p>;
  }
  return (
    <div class="text-view" data-testid="text-view">
      {view}
      {trace && node !== undefined && problem.kind !== 'mapf' && !(problem.kind === 'tsp' && option(problem, 'formulation') === 'tour') && (
        <PathList trace={trace} node={node} atGoal={atGoal} kind={problem.kind} />
      )}
      {!trace && <p class="hint">Run a search: the view shows the state of each step of the replay, and the solution at the end.</p>}
    </div>
  );
}

/** The actions and states of the path to a node. */
function PathList({ trace, node, atGoal, kind }: { trace: Trace; node: number; atGoal: boolean; kind: string }) {
  const nodes = trace.pathNodes(node);
  const shown = nodes.length > 200 ? [...nodes.slice(0, 100), -1, ...nodes.slice(-99)] : nodes;
  const showStates = kind === 'machine' || kind === 'planning';
  return (
    <details class="path-list" open={showStates}>
      <summary>{atGoal ? 'Solution' : 'Path to the current node'}: {nodes.length - 1} steps, cost {formatNumber(trace.cost(node) ?? 0)}</summary>
      <ol start={0}>
        {shown.map((n) => n < 0 ? <li class="gap">…</li> : (
          <li>
            {trace.label(n) ? <strong>{trace.label(n)}</strong> : n === nodes[0] ? <em>start</em> : null}
            {showStates && <span class="state"> {trace.state(n)}</span>}
            {trace.estimate(n) !== null && <span class="gh"> g={formatNumber(trace.cost(n) ?? 0)} h={formatNumber(trace.estimate(n)!)}</span>}
          </li>
        ))}
      </ol>
    </details>
  );
}

/** State machine and planning: the variables or the facts of the state shown. */
function StateBox({ problem, trace, node }: { problem: TextProblem; trace?: Trace; node?: number }) {
  if (!trace || node === undefined) {
    return (
      <div class="state-box">
        <h3>{KINDS[problem.kind].label}</h3>
        <pre class="problem-text">{runtimeBody(problem)}</pre>
      </div>
    );
  }
  const state = trace.state(node);
  if (problem.kind === 'planning') {
    return (
      <div class="state-box">
        <h3>Facts of the state{trace.label(node) ? ` after ${trace.label(node)}` : ''}</h3>
        <div class="facts">{state.split(' ').filter(Boolean).map((f) => <span class="fact">{f}</span>)}</div>
      </div>
    );
  }
  // "small=0 big=3 p=[1,2,3]"
  const vars = state.match(/[A-Za-z_][A-Za-z0-9_]*=(\[[^\]]*\]|-?\d+)/g) ?? [];
  return (
    <div class="state-box">
      <h3>State{trace.label(node) ? ` after ${trace.label(node)}` : ''}</h3>
      <table class="vars">
        <tbody>
          {vars.map((v) => {
            const [name, value] = v.split('=');
            return <tr><th>{name}</th><td>{value.startsWith('[') ? value.slice(1, -1).split(',').map((x) => <span class="cell">{x}</span>) : value}</td></tr>;
          })}
        </tbody>
      </table>
    </div>
  );
}

function SokobanBoard({ problem, state }: { problem: TextProblem; state?: string }) {
  const level = useMemo(() => parseSokoban(runtimeBody(problem)), [problem]);
  const { player, boxes } = parseSokobanState(state ?? level.start);
  const boxSet = new Set(boxes);
  const cells = [];
  for (let c = 0; c < level.width * level.height; c++) {
    const wall = level.walls.has(c);
    const goal = level.goals.has(c);
    const box = boxSet.has(c);
    cells.push(
      <div class={`sk-cell${wall ? ' wall' : ''}${goal ? ' goal' : ''}${box ? ' box' : ''}${box && goal ? ' done' : ''}`}>
        {c === player ? '●' : box ? '■' : ''}
      </div>,
    );
  }
  return (
    <div class="sokoban" style={{ gridTemplateColumns: `repeat(${level.width}, 32px)` }} data-testid="sokoban">
      {cells}
    </div>
  );
}

function SudokuBoard({ problem, state }: { problem: TextProblem; state?: string }) {
  const { size, cells } = useMemo(() => parseSudoku(runtimeBody(problem)), [problem]);
  const shown = state ?? cells;
  const box = size === 4 ? 2 : 3;
  return (
    <div class={`sudoku size${size}`} data-testid="sudoku">
      {[...shown].map((v, i) => {
        const r = Math.floor(i / size);
        const c = i % size;
        const cls = ['su-cell', cells[i] !== '.' ? 'given' : v !== '.' ? 'filled' : '', (c + 1) % box === 0 && c < size - 1 ? 'right' : '',
          (r + 1) % box === 0 && r < size - 1 ? 'bottom' : ''].filter(Boolean).join(' ');
        return <div class={cls}>{v === '.' ? '' : v}</div>;
      })}
    </div>
  );
}

function TspMap({ problem, state }: { problem: TextProblem; state?: string }) {
  const cities = useMemo(() => parseCities(runtimeBody(problem)), [problem]);
  const tour = option(problem, 'formulation') === 'tour';
  const route = state ? state.split(',') : [];
  const xs = cities.map((c) => c.x);
  const ys = cities.map((c) => c.y);
  const [minX, maxX, minY, maxY] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
  const scale = 440 / Math.max(1, maxX - minX, maxY - minY);
  const at = new Map(cities.map((c) => [c.name, { x: 30 + (c.x - minX) * scale, y: 30 + (c.y - minY) * scale }]));
  const points = (tour && route.length ? [...route, route[0]] : route).map((n) => at.get(n)).filter(Boolean) as { x: number; y: number }[];
  return (
    <svg class="tsp" width={500} height={500} data-testid="tsp" role="img" aria-label="Cities and tour">
      {points.length > 1 && <polyline points={points.map((p) => `${p.x},${p.y}`).join(' ')} class="route" />}
      {cities.map((c, i) => {
        const p = at.get(c.name)!;
        return (
          <g>
            <circle cx={p.x} cy={p.y} r={i === 0 ? 8 : 6} class={i === 0 ? 'city first' : route.includes(c.name) ? 'city visited' : 'city'} />
            <text x={p.x + 9} y={p.y - 7}>{c.name}</text>
          </g>
        );
      })}
    </svg>
  );
}

function AlignmentMatrix({ problem, trace, position, node }: { problem: TextProblem; trace?: Trace; position: number; node?: number }) {
  const [a, b] = runtimeBody(problem).split('\n').map((l) => l.trim());
  // Cells returned by the algorithm up to the step shown, and the path of the node shown
  const explored = new Set<string>();
  if (trace) for (let s = 0; s < Math.min(position, trace.length); s++) explored.add(trace.state(trace.nodeAt(s)));
  const path = new Set(trace && node !== undefined ? trace.pathNodes(node).map((n) => trace.state(n)) : []);
  const labels = trace && node !== undefined ? trace.pathNodes(node).slice(1).map((n) => trace.label(n) ?? '') : [];
  const top = labels.map((l) => l[0]).join('');
  const bottom = labels.map((l) => l[2]).join('');
  const marks = labels.map((l) => (l[0] === l[2] ? '|' : l.includes('-') ? ' ' : '·')).join('');
  return (
    <div class="alignment" data-testid="alignment">
      <table class="dp">
        <thead><tr><th /><th />{[...b].map((ch) => <th>{ch}</th>)}</tr></thead>
        <tbody>
          {[...' ' + a].map((ch, i) => (
            <tr>
              <th>{i === 0 ? '' : ch}</th>
              {Array.from({ length: b.length + 1 }, (_, j) => {
                const s = `${i},${j}`;
                return <td class={path.has(s) ? 'on-path' : explored.has(s) ? 'explored' : ''} title={s} />;
              })}
            </tr>
          ))}
        </tbody>
      </table>
      {labels.length > 0 && <pre class="aligned">{top}{'\n'}{marks}{'\n'}{bottom}</pre>}
      <p class="hint">Rows: {a}; columns: {b}. Each cell (i, j) is a state; shaded cells were expanded, the path is the alignment.</p>
    </div>
  );
}

const AGENT_COLORS = ['#2b6cb0', '#c05621', '#2f855a', '#6b46c1', '#b83280', '#2c7a7b', '#975a16', '#4a5568'];

function AgentsBoard({ problem, trace, node, atGoal }: { problem: TextProblem; trace?: Trace; node?: number; atGoal: boolean }) {
  const grid = useMemo(() => parseAgents(runtimeBody(problem)), [problem]);
  const paths = atGoal ? trace?.result.agentPaths : undefined;
  const makespan = paths ? Math.max(...paths.map((p) => p.length - 1)) : 0;
  const [time, setTime] = useState(0);
  useEffect(() => setTime(0), [trace]);
  let positions = grid.starts;
  let note = 'The start of each agent (a, b...) and its goal (A, B...).';
  if (paths) {
    positions = paths.map((p) => p[Math.min(time, p.length - 1)]);
    note = `Time ${time} of ${makespan}: the agents move together; an agent that arrived waits at its goal.`;
  } else if (trace && node !== undefined) {
    const s = trace.state(node);
    if (s.startsWith('#')) {
      note = `Constraint tree node: ${s.replace(/^#\d+ /, '')}`;
    } else {
      positions = jointCells(s);
      note = `Joint state: the cells of all the agents at time ${trace.pathNodes(node).length - 1}.`;
    }
  }
  const width = Math.max(...grid.rows.map((r) => r.length));
  const cells = [];
  for (let y = 0; y < grid.rows.length; y++) {
    for (let x = 0; x < width; x++) {
      const cell = `${x},${y}`;
      const wall = (grid.rows[y][x] ?? '#') === '#';
      const agent = positions.indexOf(cell);
      const goal = grid.goals.indexOf(cell);
      cells.push(
        <div class={`ag-cell${wall ? ' wall' : ''}`} style={goal >= 0 ? { boxShadow: `inset 0 0 0 3px ${AGENT_COLORS[goal % 8]}` } : undefined}>
          {agent >= 0 && <span class="agent" style={{ background: AGENT_COLORS[agent % 8] }}>{'abcdefgh'[agent]}</span>}
          {agent < 0 && goal >= 0 && <span class="goal-label">{'ABCDEFGH'[goal]}</span>}
        </div>,
      );
    }
  }
  return (
    <div class="agents">
      <div class="agents-grid" style={{ gridTemplateColumns: `repeat(${width}, 36px)` }} data-testid="agents">{cells}</div>
      {paths && (
        <label class="row">
          Time{' '}
          <input type="range" min={0} max={makespan} value={time} aria-label="Time" onInput={(e) => setTime(Number((e.target as HTMLInputElement).value))} />
          {' '}{time}
        </label>
      )}
      <p class="hint">{note}</p>
    </div>
  );
}
