import type { Analysis } from '../analysis.ts';
import { type GraphModel, NAME_PATTERN, findNode } from '../model.ts';
import { formatNumber } from '../notation.ts';
import type { Selection } from './GraphCanvas.tsx';

interface Props {
  model: GraphModel;
  analysis: Analysis;
  selection: Selection;
  onChange: (model: GraphModel) => void;
  onRename: (from: string, to: string) => void;
  onDelete: () => void;
}

function NumberInput({ value, onCommit, label, testId }: { value: number; onCommit: (v: number) => void; label: string; testId?: string }) {
  return (
    <input
      type="number"
      step="any"
      aria-label={label}
      data-testid={testId}
      value={formatNumber(value)}
      onChange={(e) => {
        const v = Number((e.target as HTMLInputElement).value);
        if ((e.target as HTMLInputElement).value.trim() !== '' && Number.isFinite(v)) onCommit(v);
      }}
    />
  );
}

export function ProblemPanel({ model, analysis, selection, onChange, onRename, onDelete }: Props) {
  const update = (f: (m: GraphModel) => void) => {
    const m = { ...model, nodes: model.nodes.map((n) => ({ ...n })), edges: model.edges.map((e) => ({ ...e })), table: { ...model.table } };
    f(m);
    onChange(m);
  };
  const node = selection?.kind === 'node' ? findNode(model, selection.name) : undefined;
  const edge = selection?.kind === 'edge' ? model.edges[selection.index] : undefined;

  return (
    <div class="problem-panel">
      <div class="row">
        <label>
          Graph{' '}
          <select
            aria-label="Graph type"
            value={model.directed ? 'directed' : 'undirected'}
            onChange={(e) => update((m) => { m.directed = (e.target as HTMLSelectElement).value === 'directed'; })}
          >
            <option value="undirected">undirected</option>
            <option value="directed">directed</option>
          </select>
        </label>
        <label>
          Heuristic{' '}
          <select
            aria-label="Heuristic"
            value={model.heuristic}
            onChange={(e) => update((m) => { m.heuristic = (e.target as HTMLSelectElement).value as GraphModel['heuristic']; })}
          >
            <option value="none">none (0)</option>
            <option value="distance">straight-line distance</option>
            <option value="table">table of values</option>
          </select>
        </label>
      </div>

      {node && (
        <fieldset class="selection" data-testid="node-editor">
          <legend>State {node.name}</legend>
          <div class="row">
            <label>
              Name{' '}
              <input
                key={node.name}
                aria-label="Name"
                defaultValue={node.name}
                onChange={(e) => {
                  const to = (e.target as HTMLInputElement).value.trim();
                  if (to === node.name) return;
                  if (!NAME_PATTERN.test(to) || findNode(model, to)) {
                    (e.target as HTMLInputElement).setCustomValidity(findNode(model, to) ? 'That name is used' : 'Use letters, digits, _ and .');
                    (e.target as HTMLInputElement).reportValidity();
                    return;
                  }
                  (e.target as HTMLInputElement).setCustomValidity('');
                  onRename(node.name, to);
                }}
              />
            </label>
          </div>
          <div class="row">
            <button type="button" class={model.start === node.name ? 'active' : ''} onClick={() => update((m) => { m.start = node.name; })}>
              Start
            </button>
            <button type="button" class={model.goal === node.name ? 'active' : ''} onClick={() => update((m) => { m.goal = node.name; })}>
              Goal
            </button>
            <button type="button" class="danger" onClick={onDelete}>Delete</button>
          </div>
          {model.heuristic === 'table' && (
            <label>
              Heuristic value{' '}
              <NumberInput
                label="Heuristic value"
                value={model.table[node.name] ?? 0}
                onCommit={(v) => update((m) => { m.table[node.name] = v; })}
              />
            </label>
          )}
          {model.heuristic === 'distance' && <p class="hint">Estimate: {formatNumber(analysis.heuristic[node.name] ?? 0)} (drag states to change it)</p>}
        </fieldset>
      )}

      {edge && selection?.kind === 'edge' && (
        <fieldset class="selection" data-testid="edge-editor">
          <legend>Edge {edge.from} {model.directed ? '→' : '—'} {edge.to}</legend>
          <div class="row">
            <label>
              Weight{' '}
              <NumberInput label="Weight" testId="edge-weight" value={edge.weight} onCommit={(v) => update((m) => { m.edges[selection.index].weight = v; })} />
            </label>
            {model.directed && (
              <button type="button" onClick={() => update((m) => { const e = m.edges[selection.index]; [e.from, e.to] = [e.to, e.from]; })}>
                Reverse
              </button>
            )}
            <button type="button" class="danger" onClick={onDelete}>Delete</button>
          </div>
        </fieldset>
      )}

      {!node && !edge && (
        <p class="hint">
          Double-click the canvas to add a state. Shift-click a state to connect the selected one to it, or use
          Connect. Select a state or an edge to edit it.
        </p>
      )}

      {analysis.problems.length > 0 && (
        <ul class="problems" data-testid="problems">
          {analysis.problems.map((p) => <li class={p.severity}>{p.message}</li>)}
        </ul>
      )}
    </div>
  );
}
