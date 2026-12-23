import type { Analysis } from '../analysis.ts';
import { type GridModel, MAX_GRID_SIZE, minCost, resizeGrid } from '../grid.ts';
import { type GraphModel, NAME_PATTERN, findNode } from '../model.ts';
import { formatNumber } from '../notation.ts';
import { MAX_QUEENS, MIN_QUEENS, type QueensModel, conflicts, randomQueens, resizeQueens } from '../queens.ts';
import { PUZZLE_SIZES, type PuzzleModel, emptyPuzzle, shuffled, solvedBoard } from '../puzzle.ts';
import type { Selection } from './GraphCanvas.tsx';
import { formulation } from '../formulation.ts';
import { KINDS, TEXT_KINDS, type TextKind, type TextProblem, option, textToModel } from '../textproblem.ts';

export type ProblemKind = 'graph' | 'multi' | 'grid' | 'puzzle' | 'queens' | TextKind;

export function kindOf(model: GraphModel): ProblemKind {
  return model.text ? model.text.kind : model.queens ? 'queens' : model.puzzle ? 'puzzle' : model.grid ? 'grid' : model.objectives ? 'multi' : 'graph';
}

/** The problem as a search problem (states, actions, cost, goal, heuristic). */
function Formulation({ model }: { model: GraphModel }) {
  let rows: [string, string][];
  try {
    rows = formulation(model);
  } catch {
    return null;
  }
  return (
    <details class="formulation" data-testid="formulation">
      <summary>Formulation as a search problem</summary>
      <table>
        <tbody>{rows.map(([k, v]) => <tr><th>{k}</th><td>{v}</td></tr>)}</tbody>
      </table>
    </details>
  );
}

/** Options of a problem written as text; the problem itself is edited in the text below. */
function TextControls({ problem, onChange }: { problem: TextProblem; onChange: (p: TextProblem) => void }) {
  const info = KINDS[problem.kind];
  return (
    <>
      {info.options.map((o) => (
        <label class="param" title={o.help}>
          {o.label}{' '}
          {o.choices ? (
            <select
              aria-label={o.label}
              value={option(problem, o.name)}
              onChange={(e) => onChange({ ...problem, options: { ...problem.options, [o.name]: (e.target as HTMLSelectElement).value } })}
            >
              {o.choices.map(([v, label]) => <option value={v}>{label}</option>)}
            </select>
          ) : (
            <input
              type="number"
              aria-label={o.label}
              value={option(problem, o.name)}
              onChange={(e) => {
                const v = (e.target as HTMLInputElement).value.trim();
                if (Number.isFinite(Number(v)) && v !== '') onChange({ ...problem, options: { ...problem.options, [o.name]: v } });
              }}
            />
          )}
          <small>{o.help}</small>
        </label>
      ))}
      <p class="hint">{TEXT_HELP[problem.kind]}</p>
    </>
  );
}

const TEXT_HELP: Record<TextKind, string> = {
  machine: 'Write the problem in the text below: integer variables (var), the start, the goal condition, actions with a condition and effects, and an optional heuristic. Help shows the notation.',
  planning: 'Write the problem in the text below: objects, the initial facts, the goal facts and the action schemas with their preconditions (pre), add and delete lists. They are grounded for every combination of objects.',
  sokoban: 'Edit the level in the text below: # wall, @ player, $ box, . goal, * box on a goal, + player on a goal.',
  sudoku: 'Edit the board in the text below: 4 or 9 rows of digits, with . for the empty cells.',
  tsp: 'Edit the cities in the text below: one per line, "name x y". The tour starts at the first one.',
  alignment: 'Edit the two sequences in the text below, one per line.',
  mapf: 'Edit the grid in the text below: . free, # wall, a-h the starts of the agents and A-H their goals.',
};

interface Props {
  model: GraphModel;
  analysis: Analysis;
  selection: Selection;
  onChange: (model: GraphModel) => void;
  onRename: (from: string, to: string) => void;
  onDelete: () => void;
  onKind: (kind: ProblemKind) => void;
  onGrid: (grid: GridModel) => void;
  onPuzzle: (puzzle: PuzzleModel) => void;
  onQueens: (queens: QueensModel) => void;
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

function GridControls({ grid, onGrid }: { grid: GridModel; onGrid: (g: GridModel) => void }) {
  const size = (axis: 'width' | 'height') => (
    <input
      type="number"
      aria-label={axis === 'width' ? 'Columns' : 'Rows'}
      min={2}
      max={MAX_GRID_SIZE}
      value={grid[axis]}
      onChange={(e) => {
        const v = Number((e.target as HTMLInputElement).value);
        if (Number.isFinite(v)) onGrid(resizeGrid(grid, axis === 'width' ? v : grid.width, axis === 'height' ? v : grid.height));
      }}
    />
  );
  return (
    <>
      <div class="row">
        <label>Columns {size('width')}</label>
        <label>Rows {size('height')}</label>
      </div>
      <div class="row">
        <label>
          Moves{' '}
          <select
            aria-label="Moves"
            value={grid.moves}
            onChange={(e) => onGrid({ ...grid, moves: Number((e.target as HTMLSelectElement).value) === 4 ? 4 : 8 })}
          >
            <option value={4}>4 (no diagonals)</option>
            <option value={8}>8 (diagonals cost ×1.41)</option>
          </select>
        </label>
        <label>
          Heuristic{' '}
          <select
            aria-label="Heuristic"
            value={grid.heuristic}
            onChange={(e) => onGrid({ ...grid, heuristic: (e.target as HTMLSelectElement).value as GridModel['heuristic'] })}
          >
            <option value="none">none (0)</option>
            <option value="distance">{grid.moves === 4 ? 'Manhattan' : 'octile'} distance</option>
          </select>
        </label>
      </div>
      <p class="hint">
        Moving into a cell costs its number (1 to 9){grid.moves === 8 ? ', times 1.41 diagonally; diagonal moves can\'t cut the corner of a wall' : ''}.
        {grid.heuristic === 'distance' && <> The heuristic is the {grid.moves === 4 ? 'Manhattan' : 'octile'} distance to the goal times the lowest cost ({minCost(grid)}), so it never overestimates.</>}
      </p>
    </>
  );
}

function PuzzleControls({ puzzle, onPuzzle }: { puzzle: PuzzleModel; onPuzzle: (p: PuzzleModel) => void }) {
  return (
    <>
      <div class="row">
        <label>
          Size{' '}
          <select
            aria-label="Puzzle size"
            value={puzzle.size}
            onChange={(e) => onPuzzle(emptyPuzzle(Number((e.target as HTMLSelectElement).value)))}
          >
            {PUZZLE_SIZES.map((s) => <option value={s}>{s} × {s} ({s * s - 1}-puzzle)</option>)}
          </select>
        </label>
        <label>
          Heuristic{' '}
          <select
            aria-label="Heuristic"
            value={puzzle.heuristic}
            onChange={(e) => onPuzzle({ ...puzzle, heuristic: (e.target as HTMLSelectElement).value as PuzzleModel['heuristic'] })}
          >
            <option value="none">none (0)</option>
            <option value="misplaced">misplaced tiles</option>
            <option value="manhattan">Manhattan distance</option>
          </select>
        </label>
      </div>
      <div class="row">
        <button type="button" onClick={() => onPuzzle({ ...puzzle, start: shuffled(puzzle.goal, 10) })}>Shuffle 10 moves</button>
        <button type="button" onClick={() => onPuzzle({ ...puzzle, start: shuffled(puzzle.goal, 40) })}>Shuffle 40 moves</button>
        <button type="button" onClick={() => onPuzzle({ ...puzzle, goal: solvedBoard(puzzle.size) })}>Standard goal</button>
      </div>
      <p class="hint">
        Each move slides a tile into the blank and costs 1. The states are the boards: {puzzle.size === 3 ? '181,440' : puzzle.size === 4 ? 'about 10 trillion' : '12'} can be
        reached, too many to draw, so the canvas shows the boards.
        {puzzle.heuristic === 'misplaced' && ' The heuristic counts the tiles out of place.'}
        {puzzle.heuristic === 'manhattan' && ' The heuristic adds up the distance of each tile to its place: it is never less than the misplaced tiles, and never more than the moves left.'}
      </p>
    </>
  );
}

function QueensControls({ queens, onQueens }: { queens: QueensModel; onQueens: (q: QueensModel) => void }) {
  return (
    <>
      <div class="row">
        <label>
          Queens{' '}
          <input
            type="number"
            aria-label="Queens"
            min={MIN_QUEENS}
            max={MAX_QUEENS}
            value={queens.size}
            onChange={(e) => {
              const v = Math.round(Number((e.target as HTMLInputElement).value));
              if (v >= MIN_QUEENS && v <= MAX_QUEENS) onQueens(resizeQueens(queens, v));
            }}
          />
        </label>
        <label title="Random numbers of the stochastic algorithms and the random restarts: the same seed gives the same run">
          Seed{' '}
          <input
            type="number"
            aria-label="Seed"
            value={queens.seed}
            onChange={(e) => {
              const v = Number((e.target as HTMLInputElement).value);
              if (Number.isSafeInteger(v)) onQueens({ ...queens, seed: v });
            }}
          />
        </label>
      </div>
      <div class="row">
        <button type="button" onClick={() => onQueens({ ...queens, start: randomQueens(queens.size) })}>Random board</button>
        <button type="button" onClick={() => onQueens({ ...queens, start: queens.start.map(() => 0) })}>All in column 1</button>
      </div>
      <p class="hint">
        Place {queens.size} queens so that none attacks another. Each row has one queen; a move puts a queen in another
        column of its row ({queens.size * (queens.size - 1)} neighbours). Local search minimizes the pairs of queens that
        attack each other ({conflicts(queens.start)} at the start) and stops at 0. It doesn't look for a path, and it can
        get stuck in a local minimum.
      </p>
    </>
  );
}

export function ProblemPanel({ model, analysis, selection, onChange, onRename, onDelete, onKind, onGrid, onPuzzle, onQueens }: Props) {
  const kindSelect = (
    <label>
      Problem{' '}
      <select
        aria-label="Problem type"
        data-testid="problem-type"
        value={kindOf(model)}
        onChange={(e) => onKind((e.target as HTMLSelectElement).value as ProblemKind)}
      >
        <option value="graph">graph</option>
        <option value="multi">graph with two costs</option>
        <option value="grid">grid</option>
        <option value="puzzle">sliding puzzle</option>
        <option value="queens">N-Queens (local search)</option>
        <optgroup label="Written as text">
          {TEXT_KINDS.map((k) => <option value={k}>{KINDS[k].label}</option>)}
        </optgroup>
      </select>
    </label>
  );
  if (model.grid || model.puzzle || model.queens || model.text) {
    return (
      <div class="problem-panel">
        <div class="row">{kindSelect}</div>
        {model.text && <TextControls problem={model.text} onChange={(p) => onChange(textToModel(p))} />}
        {model.grid && <GridControls grid={model.grid} onGrid={onGrid} />}
        {model.puzzle && <PuzzleControls puzzle={model.puzzle} onPuzzle={onPuzzle} />}
        {model.queens && <QueensControls queens={model.queens} onQueens={onQueens} />}
        {analysis.problems.length > 0 && (
          <ul class="problems" data-testid="problems">
            {analysis.problems.map((p) => <li class={p.severity}>{p.message}</li>)}
          </ul>
        )}
        <Formulation model={model} />
      </div>
    );
  }

  const update = (f: (m: GraphModel) => void) => {
    const m = { ...model, nodes: model.nodes.map((n) => ({ ...n })), edges: model.edges.map((e) => ({ ...e })), table: { ...model.table } };
    f(m);
    onChange(m);
  };
  const node = selection?.kind === 'node' ? findNode(model, selection.name) : undefined;
  const edge = selection?.kind === 'edge' ? model.edges[selection.index] : undefined;

  return (
    <div class="problem-panel">
      <div class="row">{kindSelect}</div>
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
        {model.objectives ? (
          <p class="hint">Each edge has two costs: {model.objectives[0]} / {model.objectives[1]}.</p>
        ) : (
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
        )}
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
              {model.objectives ? model.objectives[0] : 'Weight'}{' '}
              <NumberInput label={model.objectives ? model.objectives[0] : 'Weight'} testId="edge-weight" value={edge.weight} onCommit={(v) => update((m) => { m.edges[selection.index].weight = v; })} />
            </label>
            {model.objectives && (
              <label>
                {model.objectives[1]}{' '}
                <NumberInput label={model.objectives[1]} testId="edge-weight2" value={edge.weight2 ?? 1} onCommit={(v) => update((m) => { m.edges[selection.index].weight2 = v; })} />
              </label>
            )}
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
      <Formulation model={model} />
    </div>
  );
}
