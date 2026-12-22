import cytoscape, { type Core, type ElementDefinition, type EventObject } from 'cytoscape';
import { useEffect, useRef } from 'preact/hooks';
import { formatNumber } from '../notation.ts';
import { type GraphModel } from '../model.ts';

export type Selection = { kind: 'node'; name: string } | { kind: 'edge'; index: number } | undefined;

export interface Overlay {
  /** Times each state has been returned by the algorithm so far. */
  counts: Map<string, number>;
  current?: string;
  /** Path of the current node (or the solution at the end). */
  path: string[];
  solution: boolean;
  /** Several paths drawn together, each in its colour (grids only). */
  paths?: { path: string[]; color: string }[];
}

interface Props {
  model: GraphModel;
  heuristic: Record<string, number>;
  selection: Selection;
  overlay?: Overlay;
  warnings: string[];
  connectMode: boolean;
  onSelect: (s: Selection) => void;
  onAddNode: (x: number, y: number) => void;
  onMoveNodes: (moves: { name: string; x: number; y: number }[]) => void;
  onConnect: (from: string, to: string) => void;
  onDelete: () => void;
  /** Called with the canvas API once it is ready (fit, layout). */
  onReady?: (api: CanvasApi | undefined) => void;
}

export interface CanvasApi {
  fit: () => void;
  /** Runs an automatic layout and returns the new positions. */
  layout: () => Promise<{ name: string; x: number; y: number }[]>;
}

const STYLE: cytoscape.StylesheetJson = [
  {
    selector: 'node',
    style: {
      label: 'data(label)', 'text-wrap': 'wrap', 'text-valign': 'center', 'text-halign': 'center',
      'font-size': 11, 'font-family': 'system-ui, sans-serif', color: '#1f2933',
      'background-color': '#e4e9f0', 'border-width': 2, 'border-color': '#7b8794',
      width: 'data(width)', height: 'data(height)', shape: 'round-rectangle',
    },
  },
  {
    selector: 'edge',
    style: {
      width: 2, 'line-color': '#9aa5b1', 'target-arrow-color': '#9aa5b1', 'curve-style': 'bezier',
      label: 'data(label)', 'font-size': 11, 'text-background-color': '#ffffff', 'text-background-opacity': 0.85,
      'text-background-padding': '2px', color: '#3e4c59',
    },
  },
  { selector: 'edge.directed', style: { 'target-arrow-shape': 'triangle' } },
  { selector: 'node.expanded', style: { 'background-color': '#fbd38d', 'border-color': '#d69e2e' } },
  { selector: 'node.revisited', style: { 'background-color': '#f6ad55' } },
  { selector: 'node.onpath', style: { 'background-color': '#90cdf4', 'border-color': '#2b6cb0' } },
  { selector: 'edge.onpath', style: { 'line-color': '#2b6cb0', 'target-arrow-color': '#2b6cb0', width: 4 } },
  { selector: 'node.solution', style: { 'background-color': '#9ae6b4', 'border-color': '#2f855a' } },
  { selector: 'edge.solution', style: { 'line-color': '#2f855a', 'target-arrow-color': '#2f855a', width: 5 } },
  { selector: 'node.current', style: { 'border-width': 5, 'border-color': '#c53030' } },
  { selector: 'node.start', style: { 'border-width': 4, 'border-color': '#2f855a', 'border-style': 'double' } },
  { selector: 'node.goal', style: { 'border-width': 4, 'border-color': '#9b2c2c', 'border-style': 'double' } },
  { selector: 'node.warn', style: { 'outline-width': 3, 'outline-color': '#dd6b20', 'outline-offset': 3 } },
  { selector: 'node.source', style: { 'border-color': '#805ad5', 'border-width': 5 } },
  { selector: ':selected', style: { 'overlay-color': '#4299e1', 'overlay-opacity': 0.25, 'overlay-padding': 6 } },
];

function nodeLabel(name: string, model: GraphModel, heuristic: Record<string, number>): string {
  const tags = [name === model.start ? 'start' : '', name === model.goal ? 'goal' : ''].filter(Boolean).join(', ');
  const h = model.heuristic !== 'none' && name in heuristic ? `\nh ${formatNumber(heuristic[name])}` : '';
  return `${name}${tags ? ` (${tags})` : ''}${h}`;
}

/** Shows the whole graph, without zooming in more than 1.5x (a single state would fill the canvas). */
function fitView(cy: Core): void {
  cy.fit(undefined, 40);
  if (cy.zoom() > 1.5) {
    cy.zoom(1.5);
    cy.center();
  }
}

/** Size of a node, from its label (font size 11). */
function labelSize(label: string): { width: number; height: number } {
  const lines = label.split('\n');
  const longest = Math.max(...lines.map((l) => l.length));
  return { width: Math.max(36, Math.round(longest * 6.4 + 16)), height: 14 * lines.length + 14 };
}

export function GraphCanvas(props: Props) {
  const container = useRef<HTMLDivElement>(null);
  const cyRef = useRef<Core | undefined>(undefined);
  const propsRef = useRef(props);
  propsRef.current = props;
  const source = useRef<string | undefined>(undefined);

  useEffect(() => {
    const cy = cytoscape({
      container: container.current!,
      style: STYLE,
      minZoom: 0.1,
      maxZoom: 4,
      boxSelectionEnabled: false,
    });
    cyRef.current = cy;
    // For the browser tests and for debugging from the console
    (window as unknown as { hipsterCanvas?: Core }).hipsterCanvas = cy;

    // Fast clicks can produce several double taps: only the first one in 350 ms adds a state
    let lastAdd = 0;
    cy.on('dbltap', (e: EventObject) => {
      if (e.target !== cy || e.timeStamp - lastAdd < 350) return;
      lastAdd = e.timeStamp;
      propsRef.current.onAddNode(Math.round(e.position.x), Math.round(e.position.y));
    });
    cy.on('tap', (e: EventObject) => {
      const p = propsRef.current;
      if (e.target === cy) {
        source.current = undefined;
        cy.nodes().removeClass('source');
        p.onSelect(undefined);
        return;
      }
      if (e.target.isNode()) {
        const name = e.target.data('name') as string;
        const shift = (e.originalEvent as MouseEvent | undefined)?.shiftKey;
        const from = p.connectMode ? source.current : shift && p.selection?.kind === 'node' ? p.selection.name : undefined;
        if (from !== undefined && from !== name) {
          source.current = undefined;
          cy.nodes().removeClass('source');
          p.onConnect(from, name);
          return;
        }
        if (p.connectMode) {
          source.current = name;
          cy.nodes().removeClass('source');
          e.target.addClass('source');
        }
        p.onSelect({ kind: 'node', name });
      } else {
        p.onSelect({ kind: 'edge', index: e.target.data('index') as number });
      }
    });
    cy.on('dragfree', 'node', (e: EventObject) => {
      const n = e.target;
      propsRef.current.onMoveNodes([{
        name: n.data('name') as string, x: Math.round(n.position('x')), y: Math.round(n.position('y')),
      }]);
    });

    props.onReady?.({
      fit: () => fitView(cy),
      layout: () => new Promise((resolve) => {
        const layout = cy.layout({ name: 'cose', animate: false, randomize: false, nodeRepulsion: () => 40000, idealEdgeLength: () => 120 } as cytoscape.LayoutOptions);
        layout.one('layoutstop', () => {
          resolve(cy.nodes().map((n) => ({ name: n.data('name') as string, x: Math.round(n.position('x')), y: Math.round(n.position('y')) })));
          fitView(cy);
        });
        layout.run();
      }),
    });
    return () => {
      // The App may still hold the API after a switch to a grid
      propsRef.current.onReady?.(undefined);
      cy.destroy();
    };
  }, []);

  // Graph structure and labels
  useEffect(() => {
    const cy = cyRef.current!;
    const { model, heuristic } = props;
    const wasEmpty = cy.nodes().length === 0;
    cy.batch(() => {
      const names = new Set(model.nodes.map((n) => n.name));
      cy.nodes().forEach((n) => {
        if (!names.has(n.data('name'))) n.remove();
      });
      for (const n of model.nodes) {
        const id = 'n:' + n.name;
        const label = nodeLabel(n.name, model, heuristic);
        const size = labelSize(label);
        const existing = cy.getElementById(id);
        if (existing.nonempty()) {
          existing.data({ label, ...size });
          if (!existing.grabbed()) existing.position({ x: n.x ?? 0, y: n.y ?? 0 });
        } else {
          cy.add({ group: 'nodes', data: { id, name: n.name, label, ...size }, position: { x: n.x ?? 0, y: n.y ?? 0 } });
        }
      }
      cy.edges().remove();
      const edges: ElementDefinition[] = model.edges.map((e, index) => ({
        group: 'edges',
        data: { id: 'e:' + index, index, source: 'n:' + e.from, target: 'n:' + e.to, label: model.objectives ? `${formatNumber(e.weight)} / ${formatNumber(e.weight2 ?? 1)}` : formatNumber(e.weight) },
        classes: model.directed ? 'directed' : '',
      }));
      cy.add(edges);
      cy.nodes().removeClass('start goal');
      if (model.start) cy.getElementById('n:' + model.start).addClass('start');
      if (model.goal) cy.getElementById('n:' + model.goal).addClass('goal');
    });
    if (wasEmpty && model.nodes.length > 1) fitView(cy);
  }, [props.model, props.heuristic]);

  // The canvas changes size when a side panel is resized, moved or hidden
  useEffect(() => {
    const observer = new ResizeObserver(() => cyRef.current?.resize());
    observer.observe(container.current!);
    return () => observer.disconnect();
  }, []);

  // Selection
  useEffect(() => {
    const cy = cyRef.current!;
    cy.$(':selected').unselect();
    const s = props.selection;
    if (s?.kind === 'node') cy.getElementById('n:' + s.name).select();
    if (s?.kind === 'edge') cy.getElementById('e:' + s.index).select();
  }, [props.selection, props.model]);

  useEffect(() => {
    if (!props.connectMode) {
      source.current = undefined;
      cyRef.current!.nodes().removeClass('source');
    }
  }, [props.connectMode]);

  // Search playback and warnings
  useEffect(() => {
    const cy = cyRef.current!;
    const { overlay, warnings, model } = props;
    cy.batch(() => {
      cy.elements().removeClass('expanded revisited onpath solution current warn');
      for (const w of warnings) cy.getElementById('n:' + w).addClass('warn');
      if (!overlay) return;
      for (const [state, count] of overlay.counts) {
        cy.getElementById('n:' + state).addClass(count > 1 ? 'expanded revisited' : 'expanded');
      }
      const cls = overlay.solution ? 'solution' : 'onpath';
      overlay.path.forEach((state, i) => {
        cy.getElementById('n:' + state).addClass(cls);
        if (i === 0) return;
        const a = overlay.path[i - 1];
        model.edges.forEach((e, index) => {
          if ((e.from === a && e.to === state) || (e.from === state && e.to === a)) {
            cy.getElementById('e:' + index).addClass(cls);
          }
        });
      });
      if (overlay.current) cy.getElementById('n:' + overlay.current).addClass('current');
    });
  }, [props.overlay, props.warnings, props.model]);

  return (
    <div
      class="canvas"
      ref={container}
      tabIndex={0}
      aria-label="Graph canvas"
      data-testid="canvas"
      onKeyDown={(e) => {
        if (e.key === 'Delete' || e.key === 'Backspace') {
          e.preventDefault();
          props.onDelete();
        }
      }}
    />
  );
}
