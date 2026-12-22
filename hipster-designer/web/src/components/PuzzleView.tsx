import { BLANK, type PuzzleModel, cellsOf, distance, slide } from '../puzzle.ts';
import type { Overlay } from './GraphCanvas.tsx';

interface BoardProps {
  board: string;
  size: number;
  label: string;
  small?: boolean;
  /** Tiles that are not in their place in the goal board. */
  goal?: string;
  onSlide?: (board: string) => void;
  testId?: string;
}

/** One board; clicking a tile next to the blank slides it. */
export function Board({ board, size, label, small, goal, onSlide, testId }: BoardProps) {
  const cells = cellsOf(board);
  const target = goal ? cellsOf(goal) : undefined;
  return (
    <div
      class={'board' + (small ? ' small' : '') + (onSlide ? ' editable' : '')}
      style={{ gridTemplateColumns: `repeat(${size}, 1fr)` }}
      role="grid"
      aria-label={label}
      data-testid={testId}
      data-board={board}
    >
      {cells.map((tile, i) => {
        const blank = tile === BLANK;
        const misplaced = !blank && target !== undefined && target[i] !== tile;
        const cls = 'tile' + (blank ? ' blank' : '') + (misplaced ? ' misplaced' : '');
        if (!onSlide || blank) return <div class={cls} role="gridcell">{blank ? '' : tile}</div>;
        return (
          <button
            type="button"
            class={cls}
            role="gridcell"
            aria-label={`Tile ${tile}`}
            onClick={() => {
              const next = slide(board, i);
              if (next) onSlide(next);
            }}
          >
            {tile}
          </button>
        );
      })}
    </div>
  );
}

interface Props {
  puzzle: PuzzleModel;
  overlay?: Overlay;
  onChange: (puzzle: PuzzleModel) => void;
}

const MAX_SHOWN = 60;

/** The boards of the puzzle, and the board expanded at the current step of the replay. */
export function PuzzleView({ puzzle, overlay, onChange }: Props) {
  const { size, heuristic } = puzzle;
  const estimate = (b: string) => (heuristic === 'none' ? '' : `, h ${distance(b, puzzle.goal, heuristic)}`);
  const path = overlay?.path ?? [];
  const shown = path.length > MAX_SHOWN ? [...path.slice(0, MAX_SHOWN / 2), undefined, ...path.slice(-MAX_SHOWN / 2)] : path;
  return (
    <div class="puzzle-view" data-testid="puzzle-view">
      <div class="boards">
        <figure>
          <Board board={puzzle.start} size={size} label="Start board" goal={puzzle.goal} testId="start-board"
            onSlide={(start) => onChange({ ...puzzle, start })} />
          <figcaption>Start{estimate(puzzle.start)}</figcaption>
        </figure>
        <figure>
          <Board board={puzzle.goal} size={size} label="Goal board" testId="goal-board" onSlide={(goal) => onChange({ ...puzzle, goal })} />
          <figcaption>Goal</figcaption>
        </figure>
        {overlay?.current && (
          <figure>
            <Board board={overlay.current} size={size} label="Board at this step" goal={puzzle.goal} testId="current-board" />
            <figcaption>This step: {path.length - 1} moves{estimate(overlay.current)}</figcaption>
          </figure>
        )}
      </div>
      <p class="hint">
        Click a tile next to the blank to slide it. Tiles out of their goal place are highlighted.
        {overlay && <> {overlay.counts.size} boards expanded so far.</>}
      </p>
      {path.length > 1 && (
        <section class="moves" aria-label={overlay?.solution ? 'Solution' : 'Path to this board'}>
          <h3>{overlay?.solution ? `Solution: ${path.length - 1} moves` : `Path to this board: ${path.length - 1} moves`}</h3>
          <ol class="path-boards" data-testid="path-boards">
            {shown.map((b, i) => (b === undefined
              ? <li class="gap">…</li>
              : <li><Board board={b} size={size} small label={`Move ${i}`} /></li>))}
          </ol>
        </section>
      )}
    </div>
  );
}
