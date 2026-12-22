import type { GraphModel } from './model.ts';
import type { Diagnostic } from './notation.ts';

/**
 * Grid problem: cells with a cost of entering them (1 to 9) or walls, a start and a goal cell.
 * It is searched as a directed graph whose states are the free cells ("x,y"), built in the same
 * order by gridToGraph and by the generated Java code.
 */
export interface GridModel {
  width: number;
  height: number;
  moves: 4 | 8;
  /** distance: Manhattan (4 moves) or octile (8 moves) distance times the lowest cell cost. */
  heuristic: 'none' | 'distance';
  /** Row-major: 0 for a wall, otherwise the cost of entering the cell (1 to 9). */
  cells: number[];
  start?: [number, number];
  goal?: [number, number];
}

export const MAX_GRID_SIZE = 100;

/** Moves in the order they are tried: the first 4 are orthogonal, the rest diagonal. */
export const MOVES: [number, number][] = [[1, 0], [0, 1], [-1, 0], [0, -1], [1, 1], [-1, 1], [-1, -1], [1, -1]];

export function cellName(x: number, y: number): string {
  return `${x},${y}`;
}

export function cellOf(name: string): [number, number] {
  const [x, y] = name.split(',').map(Number);
  return [x, y];
}

export function emptyGrid(width: number, height: number): GridModel {
  return {
    width, height, moves: 8, heuristic: 'distance', cells: Array(width * height).fill(1),
    start: [0, Math.floor(height / 2)], goal: [width - 1, Math.floor(height / 2)],
  };
}

export function cost(grid: GridModel, x: number, y: number): number {
  return grid.cells[y * grid.width + x];
}

export function isFree(grid: GridModel, x: number, y: number): boolean {
  return x >= 0 && y >= 0 && x < grid.width && y < grid.height && cost(grid, x, y) > 0;
}

/** Lowest cost of a free cell: the heuristic multiplies the distance by it, so it never overestimates. */
export function minCost(grid: GridModel): number {
  let min = Infinity;
  for (const c of grid.cells) if (c > 0 && c < min) min = c;
  return Number.isFinite(min) ? min : 1;
}

/** Same expression as the generated Java code, so both compute the same doubles. */
export function gridEstimate(grid: GridModel, x: number, y: number, m = minCost(grid)): number {
  if (!grid.goal) return 0;
  const dx = Math.abs(x - grid.goal[0]);
  const dy = Math.abs(y - grid.goal[1]);
  return grid.moves === 4 ? m * (dx + dy) : m * (Math.max(dx, dy) + (Math.sqrt(2) - 1) * Math.min(dx, dy));
}

/** Graph searched by the algorithms. Diagonal moves can't cut the corner of a wall. */
export function gridToGraph(grid: GridModel): GraphModel {
  const model: GraphModel = { directed: true, nodes: [], edges: [], heuristic: 'none', table: {}, grid };
  for (let y = 0; y < grid.height; y++) {
    for (let x = 0; x < grid.width; x++) {
      if (!isFree(grid, x, y)) continue;
      const name = cellName(x, y);
      model.nodes.push({ name, x, y });
      for (const [mx, my] of MOVES.slice(0, grid.moves)) {
        const nx = x + mx;
        const ny = y + my;
        if (!isFree(grid, nx, ny)) continue;
        const diagonal = mx !== 0 && my !== 0;
        if (diagonal && !(isFree(grid, x + mx, y) && isFree(grid, x, y + my))) continue;
        const c = cost(grid, nx, ny);
        model.edges.push({ from: name, to: cellName(nx, ny), weight: diagonal ? Math.sqrt(2) * c : c });
      }
    }
  }
  if (grid.start) model.start = cellName(...grid.start);
  if (grid.goal) model.goal = cellName(...grid.goal);
  if (grid.heuristic === 'distance' && grid.goal) {
    model.heuristic = 'table';
    const m = minCost(grid);
    for (const n of model.nodes) model.table[n.name] = gridEstimate(grid, n.x!, n.y!, m);
    // D* Lite estimates between any two cells: straight-line distance times the lowest cost
    model.pairScale = m;
  }
  return model;
}

const OPEN = new Set([' ', '.']);

/**
 * Reads a grid from the lines after the "grid 4" or "grid 8" line. Map rows: '.' or a space is a
 * free cell of cost 1, '1' to '9' a cell with that cost, 'S' the start, 'G' the goal, and any
 * other character a wall (so Hipster's ASCII mazes can be pasted). '#' starts a comment. Rows
 * shorter than the longest one end with free cells.
 */
export function parseGrid(lines: string[], headerLine: number, moves: string): { grid?: GridModel; diagnostics: Diagnostic[] } {
  const diagnostics: Diagnostic[] = [];
  const error = (line: number, message: string) => diagnostics.push({ line, severity: 'error', message });
  if (moves !== '4' && moves !== '8') error(headerLine, 'Write "grid 4" (moves up, down, left and right) or "grid 8" (also diagonal)');
  let heuristic: GridModel['heuristic'] = 'none';
  let rows: { text: string; line: number }[] = [];
  for (let i = headerLine; i < lines.length; i++) {
    const line = i + 1;
    // Lines that are only a comment are skipped; blank lines inside the map are rows of free cells
    if (/^\s*#/.test(lines[i])) continue;
    const raw = lines[i].replace(/#.*/, '').replace(/\s+$/, '');
    const words = raw.trim().split(/\s+/);
    if (words[0] === 'heuristic') {
      if (words.length !== 2 || !['none', 'distance'].includes(words[1])) error(line, 'Write "heuristic none" or "heuristic distance"');
      else heuristic = words[1] as GridModel['heuristic'];
      continue;
    }
    rows.push({ text: raw, line });
  }
  const first = rows.findIndex((r) => r.text.trim() !== '');
  let last = rows.length - 1;
  while (last >= 0 && rows[last].text.trim() === '') last--;
  rows = first < 0 ? [] : rows.slice(first, last + 1);
  if (!rows.length) {
    error(headerLine, 'The grid has no rows: write one line per row, such as "S..X..G"');
    return { diagnostics };
  }
  const width = Math.max(...rows.map((r) => r.text.length));
  if (width > MAX_GRID_SIZE || rows.length > MAX_GRID_SIZE) {
    error(headerLine, `The grid can have at most ${MAX_GRID_SIZE} rows and ${MAX_GRID_SIZE} columns`);
  }
  const grid: GridModel = { width, height: rows.length, moves: moves === '4' ? 4 : 8, heuristic, cells: [] };
  rows.forEach(({ text, line }, y) => {
    // Shorter rows (trailing spaces removed by an editor) end with free cells
    for (let x = 0; x < width; x++) {
      const c = text[x] ?? '.';
      if (OPEN.has(c)) grid.cells.push(1);
      else if (c >= '1' && c <= '9') grid.cells.push(Number(c));
      else if (c === 'S' || c === 'G') {
        const key = c === 'S' ? 'start' : 'goal';
        if (grid[key]) error(line, `There is more than one ${c}: the grid has one ${key}`);
        grid[key] = [x, y];
        grid.cells.push(1);
      } else grid.cells.push(0);
    }
  });
  return { grid: diagnostics.some((d) => d.severity === 'error') ? undefined : grid, diagnostics };
}

export function formatGrid(grid: GridModel): string {
  const out = [`grid ${grid.moves}`];
  if (grid.heuristic !== 'none') out.push(`heuristic ${grid.heuristic}`);
  out.push('');
  for (let y = 0; y < grid.height; y++) {
    let row = '';
    for (let x = 0; x < grid.width; x++) {
      const c = cost(grid, x, y);
      if (grid.start && grid.start[0] === x && grid.start[1] === y) row += 'S';
      else if (grid.goal && grid.goal[0] === x && grid.goal[1] === y) row += 'G';
      else row += c === 0 ? 'X' : c === 1 ? '.' : String(c);
    }
    out.push(row);
  }
  return out.join('\n') + '\n';
}

/** Changes the size, keeping the cells that still fit (new cells are free). */
export function resizeGrid(grid: GridModel, width: number, height: number): GridModel {
  const w = Math.max(2, Math.min(MAX_GRID_SIZE, Math.round(width)));
  const h = Math.max(2, Math.min(MAX_GRID_SIZE, Math.round(height)));
  const cells: number[] = [];
  for (let y = 0; y < h; y++) for (let x = 0; x < w; x++) cells.push(x < grid.width && y < grid.height ? cost(grid, x, y) : 1);
  const inside = (p?: [number, number]) => (p && p[0] < w && p[1] < h ? p : undefined);
  return { ...grid, width: w, height: h, cells, start: inside(grid.start), goal: inside(grid.goal) };
}

/** Sets a cell; the start and the goal are always free cells of cost 1. */
export function paintCell(grid: GridModel, x: number, y: number, tool: 'start' | 'goal' | number): GridModel {
  if (x < 0 || y < 0 || x >= grid.width || y >= grid.height) return grid;
  const g = { ...grid, cells: grid.cells.slice() };
  const i = y * grid.width + x;
  const same = (p?: [number, number]) => p !== undefined && p[0] === x && p[1] === y;
  if (tool === 'start' || tool === 'goal') {
    g[tool] = [x, y];
    g.cells[i] = 1;
    if (tool === 'start' && same(g.goal)) g.goal = undefined;
    if (tool === 'goal' && same(g.start)) g.start = undefined;
  } else {
    if (same(g.start) || same(g.goal)) return grid;
    g.cells[i] = tool;
  }
  return g;
}

/**
 * Random maze (depth-first carving on the cells with even coordinates), with the start in the top
 * left corner and the goal in the bottom right one. random() returns numbers in [0, 1).
 */
export function randomMaze(grid: GridModel, random: () => number = Math.random): GridModel {
  const { width, height } = grid;
  const cells = Array(width * height).fill(0);
  const stack: [number, number][] = [[0, 0]];
  cells[0] = 1;
  while (stack.length) {
    const [x, y] = stack[stack.length - 1];
    const options = MOVES.slice(0, 4)
      .map(([mx, my]) => [x + 2 * mx, y + 2 * my, x + mx, y + my])
      .filter(([nx, ny]) => nx >= 0 && ny >= 0 && nx < width && ny < height && cells[ny * width + nx] === 0);
    if (!options.length) {
      stack.pop();
      continue;
    }
    const [nx, ny, wx, wy] = options[Math.floor(random() * options.length)];
    cells[wy * width + wx] = 1;
    cells[ny * width + nx] = 1;
    stack.push([nx, ny]);
  }
  // Remove a few walls, so there is more than one way
  for (let i = 0; i < (width * height) / 25; i++) {
    const x = Math.floor(random() * width);
    const y = Math.floor(random() * height);
    if ((x + y) % 2 === 1) cells[y * width + x] = 1;
  }
  const gx = width % 2 === 1 ? width - 1 : width - 2;
  const gy = height % 2 === 1 ? height - 1 : height - 2;
  return { ...grid, cells, start: [0, 0], goal: [gx, gy] };
}
