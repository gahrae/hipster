import { ALGORITHMS } from '../algorithms.ts';
import { type Analysis, availability } from '../analysis.ts';
import { type Comparison, PATH_COLORS, bestCost, extraCost, summarize } from '../compare.ts';
import type { GraphModel } from '../model.ts';
import { formatNumber } from '../notation.ts';

export interface CompareProgress {
  index: number;
  total: number;
  name: string;
}

interface Props {
  model: GraphModel;
  analysis: Analysis;
  textHasErrors: boolean;
  busy: boolean;
  ids: string[];
  comparison?: Comparison;
  stale: boolean;
  progress?: CompareProgress;
  selected?: string;
  allPaths: boolean;
  onIds: (ids: string[]) => void;
  onRun: () => void;
  onCancel: () => void;
  onSelect: (id: string) => void;
  onReplay: (id: string) => void;
  onAllPaths: (all: boolean) => void;
}

/** At most 2 decimals, so the table fits; the exact cost is in the tooltip. */
function shortNumber(v: number): string {
  return String(Math.round(v * 100) / 100);
}

const GROUPS = ['Uninformed', 'Shortest path', 'Heuristic', 'Low memory', 'Anytime and incremental'] as const;

export function ComparePanel(p: Props) {
  const available = ALGORITHMS.filter((a) => availability(a, p.model, p.analysis).enabled).map((a) => a.id);
  const chosen = p.ids.filter((id) => available.includes(id));
  const canRun = !p.analysis.blocking && !p.textHasErrors && !p.busy && chosen.length > 0;
  const rows = p.comparison?.rows ?? [];
  const best = bestCost(rows);
  const grid = p.model.grid !== undefined;

  return (
    <div class="compare-panel">
      <p class="hint">
        Runs several algorithms on this problem, one after the other, with their parameters from the Run tab and the
        step limit.
      </p>
      <fieldset class="compare-list">
        <legend>Algorithms</legend>
        {GROUPS.map((g) => (
          <div class="compare-group">
            <span class="compare-group-name">{g}</span>
            {ALGORITHMS.filter((a) => a.group === g).map((a) => {
              const av = availability(a, p.model, p.analysis);
              return (
                <label title={av.enabled ? a.summary : av.note}>
                  <input
                    type="checkbox"
                    disabled={!av.enabled}
                    checked={av.enabled && p.ids.includes(a.id)}
                    onChange={(e) => {
                      const on = (e.target as HTMLInputElement).checked;
                      p.onIds(on ? [...p.ids, a.id] : p.ids.filter((x) => x !== a.id));
                    }}
                  />
                  {a.name}
                </label>
              );
            })}
          </div>
        ))}
        <div class="row">
          <button type="button" onClick={() => p.onIds(available)}>All</button>
          <button type="button" onClick={() => p.onIds([])}>None</button>
        </div>
      </fieldset>
      <div class="row">
        <button type="button" class="primary" disabled={!canRun} onClick={p.onRun} data-testid="compare-run">
          {p.progress ? `Running ${p.progress.name} (${p.progress.index} of ${p.progress.total})…` : `Compare ${chosen.length} algorithms`}
        </button>
        {p.progress && <button type="button" onClick={p.onCancel}>Cancel</button>}
      </div>
      {(p.analysis.blocking || p.textHasErrors) && <p class="error">Fix the errors in the problem to compare algorithms.</p>}

      {rows.length > 0 && (
        <section class="result">
          {p.stale && <p class="warning">The problem changed since this comparison. Compare again to update it.</p>}
          <div class="table-wrap">
          <table class="compare" data-testid="compare-table">
            <thead>
              <tr>
                <th>Algorithm</th>
                <th title="Cost of the path found">Cost</th>
                <th title="Edges of the path found">Edges</th>
                <th title="States returned by the algorithm">Steps</th>
                <th title="Distinct states returned">States</th>
                <th title="Time in milliseconds">ms</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {rows.map((row, i) => {
                const s = summarize(row);
                const def = ALGORITHMS.find((a) => a.id === row.algorithm)!;
                const extra = s.cost !== undefined && best !== undefined ? extraCost(s.cost, best) : undefined;
                return (
                  <tr
                    class={row.algorithm === p.selected ? 'selected' : ''}
                    data-algorithm={row.algorithm}
                    onClick={() => p.onSelect(row.algorithm)}
                    aria-selected={row.algorithm === p.selected}
                  >
                    <td>
                      {p.allPaths && grid && s.status === 'found' && <span class="swatch" style={{ background: PATH_COLORS[i % PATH_COLORS.length] }} />}
                      {def.name}
                    </td>
                    {s.status === 'found' ? (
                      <>
                        <td class={extra ? 'worse' : 'best'}>
                          <span title={formatNumber(s.cost ?? 0)}>{shortNumber(s.cost ?? 0)}</span>{extra && <small> {extra}</small>}
                        </td>
                        <td>{s.edges}</td>
                      </>
                    ) : (
                      <td colSpan={2} class="muted">
                        {s.status === 'error' ? s.error : s.status === 'limit' ? 'step limit' : 'no path'}
                      </td>
                    )}
                    <td>{s.steps ?? '-'}</td>
                    <td>{s.states ?? '-'}</td>
                    <td>{s.timeMs ?? '-'}</td>
                    <td>
                      {row.trace && (
                        <button
                          type="button"
                          class="icon"
                          title="Replay step by step in the Run tab"
                          aria-label={`Replay ${def.name}`}
                          onClick={(e) => {
                            e.stopPropagation();
                            p.onReplay(row.algorithm);
                          }}
                        >
                          ▶
                        </button>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
          </div>
          {grid && (
            <label class="row">
              <input type="checkbox" checked={p.allPaths} onChange={(e) => p.onAllPaths((e.target as HTMLInputElement).checked)} />
              Draw every path on the grid
            </label>
          )}
          <p class="hint">
            Click a row to see the states that algorithm explored and its path. Bold cost: the cheapest found; +n%: how much
            more a path costs. Steps: states returned by the algorithm; States: distinct ones. ▶ replays a search step by step.
          </p>
        </section>
      )}
    </div>
  );
}
