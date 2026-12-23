import { ALGORITHMS, type AlgorithmDef, type ParamValues, cleanParams } from '../algorithms.ts';
import { type Analysis, availability } from '../analysis.ts';
import type { GraphModel } from '../model.ts';
import { guideLink } from '../guide.ts';
import { formatNumber } from '../notation.ts';
import { FrontPanel } from './FrontPanel.tsx';
import { type RunResult, type Trace, bestLocal, branchingFactor } from '../trace.ts';
import { KINDS, option, textAlgorithms } from '../textproblem.ts';

export interface RunState {
  spec: string;
  result: RunResult;
  trace?: Trace;
  algorithm: string;
}

interface Props {
  model: GraphModel;
  analysis: Analysis;
  algorithm: AlgorithmDef;
  params: ParamValues;
  limit: number;
  running: boolean;
  textHasErrors: boolean;
  run?: RunState;
  stale: boolean;
  position: number;
  playing: boolean;
  speed: number;
  onAlgorithm: (id: string) => void;
  onParams: (p: ParamValues) => void;
  onLimit: (n: number) => void;
  onRun: () => void;
  /** Repairs the path of the last LPA*, D* Lite or AD* run after the problem changed. */
  onReplan: () => void;
  onCancel: () => void;
  onPosition: (p: number) => void;
  onPlay: (playing: boolean) => void;
  onSpeed: (s: number) => void;
  /** Multiobjective: the route of the front shown on the graph. */
  frontIndex: number;
  onFrontIndex: (i: number) => void;
}

const GROUPS = ['Uninformed', 'Shortest path', 'Heuristic', 'Low memory', 'Anytime and incremental', 'Real-time and multi-agent', 'Local search', 'Multiobjective'] as const;

/** The algorithms of the problem's family: local search for N-Queens, multiobjective for two costs, the others for paths. */
function groupFits(group: string, model: GraphModel): boolean {
  if (model.text) {
    // A group with an algorithm that can search the problem (full tours of a TSP only take local search)
    const ids = textAlgorithms(model.text);
    return ALGORITHMS.some((a) => a.group === group && ids.includes(a.id));
  }
  if (model.queens) return group === 'Local search';
  if (model.objectives) return group === 'Multiobjective';
  return group !== 'Local search' && group !== 'Multiobjective';
}
export const SPEEDS = [1, 2, 5, 10, 25, 100, 500];

function fmt(v: number | null | undefined): string {
  return v === null || v === undefined ? '-' : formatNumber(v);
}

export function RunPanel(p: Props) {
  const def = p.algorithm;
  const avail = availability(def, p.model, p.analysis);
  const params = cleanParams(def, p.params);
  const trace = p.run?.trace;
  const result = p.run?.result;
  const canRun = !p.analysis.blocking && !p.textHasErrors && avail.enabled && !p.running;

  return (
    <div class="run-panel">
      <label class="block">
        Algorithm{' '}
        <select
          aria-label="Algorithm"
          data-testid="algorithm"
          value={def.id}
          onChange={(e) => p.onAlgorithm((e.target as HTMLSelectElement).value)}
        >
          {GROUPS.filter((g) => groupFits(g, p.model)).map((g) => (
            <optgroup label={g}>
              {ALGORITHMS.filter((a) => a.group === g).map((a) => {
                const av = availability(a, p.model, p.analysis);
                return (
                  <option value={a.id} disabled={!av.enabled}>
                    {a.name}{av.enabled ? '' : ` (${av.note})`}
                  </option>
                );
              })}
            </optgroup>
          ))}
        </select>
      </label>
      <p class="summary">
        {def.summary} {def.local ? <span class="badge">local search</span> : def.optimal ? <span class="badge ok">optimal</span> : <span class="badge">not optimal</span>}
      </p>
      {avail.note && <p class={avail.enabled ? 'hint' : 'error'}>{avail.note}</p>}
      <p class="hint">
        Not sure? <a href={guideLink(p.model, p.analysis)} target="_blank" rel="noopener" data-testid="guide-link">Help me choose</a>
        {' '}(the guide starts with what it can tell from this problem)
      </p>

      {def.params.map((d) => (
        <label class="param" title={d.help}>
          {d.label}{' '}
          {d.type === 'boolean' ? (
            <input
              type="checkbox"
              checked={params[d.name] as boolean}
              onChange={(e) => p.onParams({ ...params, [d.name]: (e.target as HTMLInputElement).checked })}
            />
          ) : (
            <input
              type="number"
              aria-label={d.label}
              min={d.min}
              step={d.step ?? 1}
              value={params[d.name] as number}
              onChange={(e) => p.onParams({ ...params, [d.name]: Number((e.target as HTMLInputElement).value) })}
            />
          )}
          <small>{d.help}</small>
        </label>
      ))}
      <label class="param" title="The search stops after this many steps, so slow algorithms can't run forever.">
        Step limit{' '}
        <input
          type="number"
          aria-label="Step limit"
          min={1}
          value={p.limit}
          onChange={(e) => p.onLimit(Math.max(1, Math.round(Number((e.target as HTMLInputElement).value) || 1)))}
        />
      </label>

      <div class="row">
        <button type="button" class="primary" disabled={!canRun} onClick={p.onRun} data-testid="run">
          {p.running ? 'Running…' : 'Run'}
        </button>
        {p.running && <button type="button" onClick={p.onCancel}>Cancel</button>}
      </div>
      {(p.analysis.blocking || p.textHasErrors) && <p class="error">Fix the errors in the problem to run a search.</p>}

      {result && (
        <section class="result" data-testid="result">
          {p.stale && canReplan(p) && (
            <div class="replan" data-testid="replan-box">
              <p>
                The problem changed since this run. {def.name} can <strong>repair its path</strong> instead of searching
                again: it only re-expands the states whose cost changed.
              </p>
              <div class="row">
                <button type="button" class="primary" disabled={!canRun} onClick={p.onReplan} data-testid="replan">Replan</button>
                <button type="button" disabled={!canRun} onClick={p.onRun}>Search again</button>
              </div>
            </div>
          )}
          {p.stale && !canReplan(p) && <p class="warning">The problem or the algorithm changed since this run. Run it again to update the result.</p>}
          {!result.ok && <p class="error">{result.error}</p>}
          {result.ok && trace && (
            <>
              <p data-testid="result-summary" class={result.found ? 'found' : 'not-found'}>
                {p.model.objectives
                  ? (result.found
                    ? <>Found <strong>{result.front?.length ?? 0}</strong> {result.front?.length === 1 ? 'route' : 'routes'} that no other route beats on both {p.model.objectives.join(' and ')}.</>
                    : result.limitReached
                      ? <>Stopped at the step limit ({result.iterations} steps) before the search ended.</>
                      : <>No path to the goal.</>)
                  : p.model.text
                  ? <TextSummary model={p.model} trace={trace} />
                  : p.model.queens
                  ? (result.found
                    ? <>Solved: no queens attack each other, after <strong>{result.iterations}</strong> steps.</>
                    : <>{result.limitReached ? 'Stopped at the step limit' : 'Stopped'} without a solution: the best board has <strong>{bestLocal(trace)?.score ?? '-'}</strong> attacking pairs.</>)
                  : result.found
                  ? <>Path found: cost <strong>{fmt(trace.solutionCost)}</strong>, {trace.solutionPath!.length - 1} {p.model.puzzle ? 'moves' : 'edges'}.</>
                  : result.limitReached
                    ? <>Stopped at the step limit ({result.iterations} steps) before reaching the goal.</>
                    : <>No path to the goal.</>}
              </p>
              {result.replanning && (
                <p class="replanned" data-testid="replan-summary">
                  Repaired after {result.replanning.transitionsChanged} changed {result.replanning.transitionsChanged === 1 ? 'edge' : 'edges'}
                  {' '}(counted in each direction) in <strong>{result.iterations} steps</strong>; a new search takes{' '}
                  {result.replanning.stepsFromScratch} steps (the first search took {result.replanning.stepsBefore}).
                  The replay shows the steps of the repair.
                </p>
              )}
              {p.model.objectives && result.found && (
                <FrontPanel trace={trace} names={p.model.objectives} selected={p.frontIndex} onSelect={p.onFrontIndex} />
              )}
              {trace.solutionPath && !p.model.queens && !p.model.objectives && !p.model.text && (
                <p class="path" data-testid="result-path">
                  {p.model.puzzle ? 'The boards of the solution are shown under the puzzle.' : trace.solutionPath.join(' → ')}
                </p>
              )}
              <dl class="stats">
                <dt>Steps</dt><dd>{result.iterations}</dd>
                <dt>Distinct states</dt><dd>{new Set(result.steps.map((s) => trace.state(s))).size}</dd>
                <dt title="Nodes created: returned by the algorithm, or on the path of one">Nodes</dt><dd>{trace.nodeCount}</dd>
                {(() => {
                  const g = trace.goalNode;
                  if (g === undefined || def.local || p.model.objectives) return null;
                  const depth = trace.pathNodes(g).length - 1;
                  const b = branchingFactor(trace.nodeCount - 1, depth);
                  const root = trace.pathNodes(g)[0];
                  const h = trace.estimate(root);
                  const cost = trace.cost(g);
                  return (
                    <>
                      {b !== undefined && <><dt title="The b of a uniform tree of the depth of the solution with as many nodes: closer to 1 is a better-guided search">Effective branching factor</dt><dd data-testid="ebf">{b.toFixed(2)}</dd></>}
                      {def.usesHeuristic && def.optimal && h !== null && cost !== null && cost > 0 && (
                        <><dt title="The estimate of the start state against the cost found: closer to 100% is a better-informed heuristic">h(start) / cost</dt><dd>{fmt(h)} / {fmt(cost)} ({Math.round((100 * h) / cost)}%)</dd></>
                      )}
                    </>
                  );
                })()}
                <dt>Time</dt><dd>{result.timeMs} ms</dd>
                {result.solutions.length > 1 && (
                  <>
                    <dt>Solutions</dt>
                    <dd>{result.solutions.map((s) => fmt(trace.cost(s))).join(', ')}</dd>
                  </>
                )}
              </dl>
              <Playback {...p} trace={trace} />
            </>
          )}
        </section>
      )}
    </div>
  );
}

/** Result of a problem written as text. */
function TextSummary({ model, trace }: { model: GraphModel; trace: Trace }) {
  const p = model.text!;
  const r = trace.result;
  if (p.kind === 'tsp' && option(p, 'formulation') === 'tour') {
    const g = trace.goalNode;
    return <>Best tour: length <strong>{g === undefined ? '-' : fmt(trace.estimate(g))}</strong> after {r.iterations} steps{r.limitReached ? ' (step limit)' : ''}.</>;
  }
  if (!r.found) {
    return r.limitReached
      ? <>Stopped at the step limit ({r.iterations} steps) before reaching a goal.</>
      : <>No solution: no state reachable from the start satisfies the goal.</>;
  }
  const g = trace.goalNode!;
  const depth = trace.pathNodes(g).length - 1;
  if (p.kind === 'mapf' && trace.state(g).startsWith('#')) {
    return <>Solution: sum of the agents' costs <strong>{fmt(trace.cost(g))}</strong>, after {r.iterations} nodes of the constraint tree.</>;
  }
  const unit = p.kind === 'mapf' ? 'time steps' : p.kind === 'sudoku' ? 'cells filled' : p.kind === 'tsp' ? 'cities' : p.kind === 'alignment' ? 'columns' : 'actions';
  return <>Solution found: cost <strong>{fmt(trace.cost(g))}</strong>, {depth} {unit} ({KINDS[p.kind].label}).</>;
}

const INCREMENTAL = ['lpastar', 'dstarlite', 'adstar'];

/** LPA*, D* Lite and AD* can repair the path of their last complete run. */
function canReplan(p: Props): boolean {
  const r = p.run;
  return r !== undefined && !p.model.puzzle && INCREMENTAL.includes(p.algorithm.id) && r.algorithm === p.algorithm.id
    && r.result.ok && !r.result.limitReached && !p.textHasErrors && !p.analysis.blocking;
}

function Playback(p: Props & { trace: Trace }) {
  const { trace, position } = p;
  // Multiobjective: the two costs of each path instead of g and h
  const names = p.model.objectives;
  const n = trace.length;
  const node = position > 0 ? trace.nodeAt(position - 1) : undefined;
  const first = Math.max(0, position - 30);
  const rows: number[] = [];
  for (let i = first; i < Math.min(n, first + 60); i++) rows.push(i);
  const f = (node: number) => {
    const g = trace.cost(node);
    const h = trace.estimate(node);
    return g !== null && h !== null ? g + h : null;
  };

  return (
    <div class="playback">
      <div class="row controls">
        <button type="button" title="First step" aria-label="First step" onClick={() => p.onPosition(0)}>⏮</button>
        <button type="button" title="Previous step" aria-label="Previous step" onClick={() => p.onPosition(Math.max(0, position - 1))}>◀</button>
        <button
          type="button"
          title={p.playing ? 'Pause' : 'Play'}
          aria-label={p.playing ? 'Pause' : 'Play'}
          data-testid="play"
          onClick={() => {
            if (!p.playing && position >= n) p.onPosition(0);
            p.onPlay(!p.playing);
          }}
        >
          {p.playing ? '⏸' : '▶'}
        </button>
        <button type="button" title="Next step" aria-label="Next step" onClick={() => p.onPosition(Math.min(n, position + 1))}>▶|</button>
        <button type="button" title="Last step" aria-label="Last step" onClick={() => p.onPosition(n)}>⏭</button>
        <select aria-label="Speed" value={p.speed} onChange={(e) => p.onSpeed(Number((e.target as HTMLSelectElement).value))}>
          {SPEEDS.map((s) => <option value={s}>{s} steps/s</option>)}
        </select>
      </div>
      <input
        type="range"
        aria-label="Step"
        min={0}
        max={n}
        value={position}
        onInput={(e) => p.onPosition(Number((e.target as HTMLInputElement).value))}
      />
      <p class="step-info" data-testid="step-info">
        Step {position} of {n}
        {node !== undefined && (names
          ? <>: {trace.state(node)} ({names[0]} {fmt(trace.cost(node))}, {names[1]} {fmt(trace.estimate(node))})</>
          : <>: {trace.state(node)} (g {fmt(trace.cost(node))}, h {fmt(trace.estimate(node))})</>)}
      </p>
      <table class="steps">
        <thead><tr><th>#</th><th>State</th><th>{names ? names[0] : 'g'}</th><th>{names ? names[1] : 'h'}</th>{!names && <th>f</th>}</tr></thead>
        <tbody>
          {rows.map((i) => {
            const nd = trace.nodeAt(i);
            return (
              <tr class={i === position - 1 ? 'current' : ''} onClick={() => p.onPosition(i + 1)}>
                <td>{i + 1}</td><td>{trace.state(nd)}</td><td>{fmt(trace.cost(nd))}</td><td>{fmt(trace.estimate(nd))}</td>{!names && <td>{fmt(f(nd))}</td>}
              </tr>
            );
          })}
        </tbody>
      </table>
      <p class="hint">Orange: states the algorithm has returned (darker: more than once). Blue: path of the current state. Green: the solution.</p>
    </div>
  );
}
