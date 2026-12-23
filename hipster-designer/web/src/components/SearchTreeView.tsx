import { useMemo } from 'preact/hooks';
import { formatNumber } from '../notation.ts';
import type { Trace } from '../trace.ts';

const MAX_NODES = 600;

interface Props {
  trace?: Trace;
  /** Steps applied (the node shown is the one of step position - 1). */
  position: number;
  onPosition: (p: number) => void;
}

interface Laid {
  id: number;
  x: number;
  depth: number;
  parent: number;
}

/**
 * The part of the search space an algorithm explored, as a tree: a node per search node (a state reached by
 * another path is another node), growing step by step. Tree searches (DFS, IDA*, RBFS) show their
 * re-expansions; graph searches show each state once.
 */
export function SearchTreeView({ trace, position, onPosition }: Props) {
  const data = useMemo(() => {
    if (!trace) return undefined;
    // The nodes returned up to the step shown, with their ancestors
    const included = new Set<number>();
    const stepOf = new Map<number, number>();
    let truncated = false;
    for (let s = 0; s < Math.min(position, trace.length); s++) {
      const node = trace.nodeAt(s);
      if (!stepOf.has(node)) stepOf.set(node, s);
      for (let n = node; n >= 0 && !included.has(n); n = trace.parent(n)) {
        if (included.size >= MAX_NODES) { truncated = true; break; }
        included.add(n);
      }
      if (truncated) break;
    }
    const children = new Map<number, number[]>();
    const roots: number[] = [];
    for (const n of [...included].sort((a, b) => a - b)) {
      const p = trace.parent(n);
      if (p >= 0 && included.has(p)) {
        if (!children.has(p)) children.set(p, []);
        children.get(p)!.push(n);
      } else {
        roots.push(n);
      }
    }
    // Leaves get consecutive columns; a parent is centred over its children
    const laid: Laid[] = [];
    let column = 0;
    let maxDepth = 0;
    const place = (n: number, depth: number, parent: number): number => {
      maxDepth = Math.max(maxDepth, depth);
      const kids = children.get(n) ?? [];
      let x: number;
      if (!kids.length) {
        x = column++;
      } else {
        const xs = kids.map((k) => place(k, depth + 1, n));
        x = (xs[0] + xs[xs.length - 1]) / 2;
      }
      laid.push({ id: n, x, depth, parent });
      return x;
    };
    // Iterative deepening and restarts can have very deep trees: recursion is fine up to the node cap
    for (const r of roots) place(r, 0, -1);
    return { laid, columns: Math.max(1, column), maxDepth, stepOf, truncated };
  }, [trace, position]);

  if (!trace || !data) return <p class="hint tree-hint">Run a search to see the tree of the nodes it explores, growing step by step.</p>;
  const current = position > 0 && position <= trace.length ? trace.nodeAt(position - 1) : undefined;
  const goal = position >= trace.length ? trace.goalNode : undefined;
  const onPath = new Set(goal !== undefined ? trace.pathNodes(goal) : current !== undefined ? trace.pathNodes(current) : []);
  const dx = Math.max(14, Math.min(40, 900 / data.columns));
  const dy = 46;
  const width = data.columns * dx + 40;
  const height = (data.maxDepth + 1) * dy + 40;
  const pos = new Map(data.laid.map((l) => [l.id, { x: 20 + l.x * dx + dx / 2, y: 20 + l.depth * dy }]));
  const r = Math.max(4, Math.min(9, dx / 3));
  const title = (n: number) => {
    const g = trace.cost(n);
    const h = trace.estimate(n);
    const label = trace.label(n);
    return [label ? `action: ${label}` : undefined, `state: ${trace.state(n)}`, g !== null ? `g = ${formatNumber(g)}` : undefined,
      h !== null ? `h = ${formatNumber(h)}` : undefined, g !== null && h !== null ? `f = ${formatNumber(g + h)}` : undefined,
      data.stepOf.has(n) ? `returned at step ${data.stepOf.get(n)! + 1}` : 'not returned yet (on the path of a node)'].filter(Boolean).join('\n');
  };
  return (
    <div class="tree-view" data-testid="search-tree">
      <p class="hint">
        {data.laid.length} nodes{data.truncated ? ` (the first ${MAX_NODES}: move the replay back to see the start)` : ''}.
        Blue: returned by the algorithm; orange: the current node; green: the solution. Hover a node for its state and g, h, f;
        click it to go to its step.
      </p>
      <svg width={width} height={height} role="img" aria-label="Search tree">
        {data.laid.map((l) => {
          if (l.parent < 0) return null;
          const a = pos.get(l.parent)!;
          const b = pos.get(l.id)!;
          return <line x1={a.x} y1={a.y} x2={b.x} y2={b.y} class={onPath.has(l.id) && onPath.has(l.parent) ? (goal !== undefined ? 'edge solution' : 'edge current') : 'edge'} />;
        })}
        {data.laid.map((l) => {
          const p = pos.get(l.id)!;
          const cls = l.id === current && goal === undefined ? 'current' : goal !== undefined && onPath.has(l.id) ? 'solution'
            : data.stepOf.has(l.id) ? 'expanded' : 'generated';
          return (
            <circle cx={p.x} cy={p.y} r={r} class={`node ${cls}`} onClick={() => data.stepOf.has(l.id) && onPosition(data.stepOf.get(l.id)! + 1)}>
              <title>{title(l.id)}</title>
            </circle>
          );
        })}
      </svg>
    </div>
  );
}
