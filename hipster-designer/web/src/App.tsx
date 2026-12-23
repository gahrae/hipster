import { useEffect, useMemo, useRef, useState } from 'preact/hooks';
import { ALGORITHMS, algorithmById, type ParamValues } from './algorithms.ts';
import { analyse, availability } from './analysis.ts';
import { type ExpectedResult, expectedResult } from './codegen.ts';
import { CodePanel } from './components/CodePanel.tsx';
import { type CompareProgress, ComparePanel } from './components/ComparePanel.tsx';
import { type Comparison, PATH_COLORS, defaultCompareIds } from './compare.ts';
import { type CanvasApi, GraphCanvas, type Overlay, type Selection } from './components/GraphCanvas.tsx';
import { ProblemPanel } from './components/ProblemPanel.tsx';
import { SidePanel } from './components/SidePanel.tsx';
import { RunPanel, type RunState } from './components/RunPanel.tsx';
import { TextEditor } from './components/TextEditor.tsx';
import { CATEGORIES, EXAMPLES } from './examples.ts';
import { SearchTreeView } from './components/SearchTreeView.tsx';
import { TextProblemView } from './components/TextProblemView.tsx';
import { kindOf } from './components/ProblemPanel.tsx';
import { KINDS, TEXT_KINDS, isTextKind } from './textproblem.ts';
import type { AlgorithmDef } from './algorithms.ts';
import { GridCanvas, type GridTool } from './components/GridCanvas.tsx';
import { PuzzleView } from './components/PuzzleView.tsx';
import { QueensView } from './components/QueensView.tsx';
import { type QueensModel, emptyQueens, formatQueens, queensToModel } from './queens.ts';
import { type PuzzleModel, emptyPuzzle, formatPuzzle, puzzleToModel } from './puzzle.ts';
import { type GridModel, emptyGrid, formatGrid, gridToGraph, randomMaze } from './grid.ts';
import { type Layout, defaultLayout, loadLayout, movePanel, saveLayout, setCollapsed, setWidth, sideOf } from './layout.ts';
import { type GraphModel, cloneModel, findNode, nextNodeName, placeNodes, removeNode, renameNode } from './model.ts';
import { type Diagnostic, formatNotation, parseNotation } from './notation.ts';
import { DEFAULT_LIMIT, type SavedState, autosave, exportJson, importFile, initialState } from './persistence.ts';
import { SearchRunner } from './runner.ts';
import { makeFragment, readFragment } from './share.ts';
import { toRuntimeSpec } from './spec.ts';
import { ExpansionCounter, Trace } from './trace.ts';

const HISTORY_LIMIT = 200;

function parse(text: string): { model?: GraphModel; diagnostics: Diagnostic[] } {
  const { model, diagnostics } = parseNotation(text);
  return { model: diagnostics.some((d) => d.severity === 'error') ? undefined : placeNodes(model), diagnostics };
}

/** Whether an algorithm can run on the problem of a text. */
function runsOn(def: AlgorithmDef | undefined, text: string): boolean {
  const m = parse(text).model;
  return def !== undefined && m !== undefined && availability(def, m, analyse(m)).enabled;
}

/** An example for an algorithm that can't run on the problem shown (from a link of the algorithm guide). */
function exampleFor(def: AlgorithmDef): string | undefined {
  const ex = EXAMPLES.find((x) => x.algorithm === def.id) ?? (def.local ? EXAMPLES.find((x) => x.id === 'queens') : undefined)
    ?? EXAMPLES.find((x) => runsOn(def, x.text));
  return ex?.text;
}

/** Algorithms tried, in order, when the one chosen can't run on a new problem. */
const PREFERRED = ['astar', 'cbs', 'hillclimbing', 'multiobjective', 'bfs'];

export function App() {
  const initial = useMemo(() => {
    const s = initialState();
    // A link to an algorithm (from the guide) that can't run on the saved problem opens an example for it
    const def = algorithmById(s.algorithm);
    if (def && !runsOn(def, s.text)) {
      const text = exampleFor(def);
      if (text) return { ...s, text };
    }
    return s;
  }, []);
  const first = useMemo(() => parse(initial.text), []);
  const [text, setText] = useState(initial.text);
  const [model, setModel] = useState<GraphModel>(first.model ?? placeNodes(parseNotation('').model));
  const [diagnostics, setDiagnostics] = useState<Diagnostic[]>(first.diagnostics);
  const [algorithmId, setAlgorithmId] = useState(initial.algorithm);
  const [allParams, setAllParams] = useState<Record<string, ParamValues>>(initial.params);
  const [limit, setLimit] = useState(initial.limit);
  const [options, setOptions] = useState(initial.options);
  const [selection, setSelection] = useState<Selection>();
  const [connectMode, setConnectMode] = useState(false);
  const [gridTool, setGridTool] = useState<GridTool>(0);
  const [costBrush, setCostBrush] = useState(3);
  const [tab, setTab] = useState<'run' | 'compare' | 'code'>('run');
  const [centerView, setCenterView] = useState<'problem' | 'tree'>('problem');
  const [compareIds, setCompareIds] = useState<string[]>();
  const [comparison, setComparison] = useState<Comparison>();
  const [compareProgress, setCompareProgress] = useState<CompareProgress>();
  const [compareSelected, setCompareSelected] = useState<string>();
  const [allPaths, setAllPaths] = useState(false);
  const compareCancelled = useRef(false);
  const [run, setRun] = useState<RunState>();
  const [running, setRunning] = useState(false);
  const [position, setPosition] = useState(0);
  const [frontIndex, setFrontIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [speed, setSpeed] = useState(10);
  const [toast, setToast] = useState<string>();
  const [help, setHelp] = useState(false);
  const [layout, setLayout] = useState<Layout>(loadLayout);
  const history = useRef<{ past: string[]; future: string[]; last: string }>({ past: [], future: [], last: initial.text });
  const typingTimer = useRef<number | undefined>(undefined);
  // Text typed in the editor and not parsed yet
  const pendingText = useRef<string | undefined>(undefined);
  const runner = useRef(new SearchRunner());
  const canvas = useRef<CanvasApi | undefined>(undefined);
  const counter = useRef<ExpansionCounter | undefined>(undefined);
  const fileInput = useRef<HTMLInputElement>(null);

  const algorithm = algorithmById(algorithmId) ?? algorithmById('astar')!;
  const params = allParams[algorithm.id] ?? {};
  const analysis = useMemo(() => analyse(model), [model]);
  const spec = useMemo(
    () => (analysis.blocking ? '' : toRuntimeSpec(model, algorithm, params, limit)),
    [model, algorithm, params, limit, analysis],
  );
  const textHasErrors = diagnostics.some((d) => d.severity === 'error');
  const stale = run !== undefined && (run.spec !== spec || textHasErrors);

  const notify = (message: string) => {
    setToast(message);
    setTimeout(() => setToast(undefined), 2500);
  };

  // History of the text, for undo and redo
  const commit = (newText: string) => {
    const h = history.current;
    if (newText === h.last) return;
    h.past.push(h.last);
    if (h.past.length > HISTORY_LIMIT) h.past.shift();
    h.future = [];
    h.last = newText;
  };

  /** Replaces the whole text (and the model, if it parses). */
  const loadText = (newText: string, record = true) => {
    clearTimeout(typingTimer.current);
    pendingText.current = undefined;
    if (record) commit(newText);
    setText(newText);
    const r = parse(newText);
    setDiagnostics(r.diagnostics);
    if (r.model) setModel(r.model);
    setSelection(undefined);
  };

  /** Applies an edit made on the canvas or in the panels: the text is rewritten from the model. */
  const applyModel = (m: GraphModel) => {
    const newText = formatNotation(m);
    clearTimeout(typingTimer.current);
    pendingText.current = undefined;
    commit(newText);
    setModel(m);
    setText(newText);
    setDiagnostics([]);
  };

  /** Parses the text typed and not parsed yet; returns the current model and whether the text is valid. */
  const flushText = (): { model: GraphModel; valid: boolean } => {
    clearTimeout(typingTimer.current);
    const t = pendingText.current;
    if (t === undefined) return { model, valid: !diagnostics.some((d) => d.severity === 'error') };
    pendingText.current = undefined;
    const r = parse(t);
    setDiagnostics(r.diagnostics);
    if (r.model) {
      setModel(r.model);
      setSelection((s) => (s?.kind === 'node' && !findNode(r.model!, s.name)) || (s?.kind === 'edge' && s.index >= r.model!.edges.length) ? undefined : s);
    }
    commit(t);
    return { model: r.model ?? model, valid: r.model !== undefined };
  };

  const applyGrid = (g: GridModel) => applyModel(gridToGraph(g));
  const applyPuzzle = (p: PuzzleModel) => applyModel(puzzleToModel(p));
  const applyQueens = (q: QueensModel) => applyModel(queensToModel(q));

  const onTextChange = (newText: string) => {
    setText(newText);
    pendingText.current = newText;
    clearTimeout(typingTimer.current);
    typingTimer.current = window.setTimeout(flushText, 300);
  };

  const undo = () => {
    const h = history.current;
    const previous = h.past.pop();
    if (previous === undefined) return;
    h.future.push(h.last);
    h.last = previous;
    loadText(previous, false);
  };

  const redo = () => {
    const h = history.current;
    const next = h.future.pop();
    if (next === undefined) return;
    h.past.push(h.last);
    h.last = next;
    loadText(next, false);
  };

  const deleteSelection = () => {
    if (selection?.kind === 'node') applyModel(removeNode(model, selection.name));
    if (selection?.kind === 'edge') {
      const m = cloneModel(model);
      m.edges.splice(selection.index, 1);
      applyModel(m);
    }
    setSelection(undefined);
  };

  // When the kind of problem changes, an algorithm that can't run on it is replaced by one that can
  const family = kindOf(model) + (model.text?.options.formulation ?? '');
  useEffect(() => {
    if (textHasErrors || availability(algorithm, model, analysis).enabled) return;
    const next = [...PREFERRED.map((id) => algorithmById(id)!), ...ALGORITHMS].find((d) => availability(d, model, analysis).enabled);
    if (next) setAlgorithmId(next.id);
  }, [family]);

  /** A link to an algorithm (from the guide) opens an example for it when it can't run on the problem shown. */
  const queensFor = (algorithmId: string | undefined) => {
    const def = algorithmById(algorithmId ?? '');
    if (!def || availability(def, model, analysis).enabled) return;
    const text = exampleFor(def);
    if (text) loadText(text);
  };

  // A shared link opened in a page that is already open
  useEffect(() => {
    const onHash = () => {
      const shared = readFragment(location.hash);
      if (shared.text === undefined) {
        if (shared.algorithm && algorithmById(shared.algorithm)) {
          queensFor(shared.algorithm);
          setAlgorithmId(shared.algorithm);
          setTab('run');
          setLayout((l) => setCollapsed(l, 'search', false));
        }
        return;
      }
      loadText(shared.text);
      if (shared.algorithm && algorithmById(shared.algorithm)) setAlgorithmId(shared.algorithm);
      setRun(undefined);
      setTimeout(() => canvas.current?.fit(), 0);
    };
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  });

  // Autosave
  useEffect(() => {
    const state: SavedState = { text, algorithm: algorithmId, params: allParams, options, limit };
    const t = setTimeout(() => autosave(state), 500);
    return () => clearTimeout(t);
  }, [text, algorithmId, allParams, options, limit]);

  useEffect(() => {
    const t = setTimeout(() => saveLayout(layout), 300);
    return () => clearTimeout(t);
  }, [layout]);

  // Keyboard shortcuts
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement;
      const editing = target.closest('.editor, input, select, textarea');
      if ((e.ctrlKey || e.metaKey) && !editing && e.key.toLowerCase() === 'z') {
        e.preventDefault();
        if (e.shiftKey) redo(); else undo();
      } else if ((e.ctrlKey || e.metaKey) && !editing && e.key.toLowerCase() === 'y') {
        e.preventDefault();
        redo();
      } else if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
        e.preventDefault();
        if (tab === 'compare') startCompare(); else startRun();
      } else if (e.key === 'Escape') {
        setConnectMode(false);
        setHelp(false);
      }
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  const startRun = async () => {
    if (running || compareProgress) return;
    // Run what is on the screen, even if the text was typed a moment ago
    const current = flushText();
    if (!current.valid || analyse(current.model).blocking) return;
    const spec = toRuntimeSpec(current.model, algorithm, params, limit);
    setPlaying(false);
    setRunning(true);
    setLayout((l) => setCollapsed(l, 'search', false));
    const result = await runner.current.run(spec);
    setRunning(false);
    if (!result) {
      notify('Search cancelled');
      return;
    }
    const trace = result.ok ? new Trace(result) : undefined;
    counter.current = trace ? new ExpansionCounter(trace) : undefined;
    setRun({ spec, result, trace, algorithm: algorithm.id });
    setPosition(trace ? trace.length : 0);
  };

  /** LPA*, D* Lite and AD*: plans on the problem of the last run, then repairs the path for the problem shown. */
  const replan = async () => {
    if (running || compareProgress || !run) return;
    const current = flushText();
    if (!current.valid || analyse(current.model).blocking) return;
    const spec = toRuntimeSpec(current.model, algorithm, params, limit);
    setPlaying(false);
    setRunning(true);
    const result = await runner.current.run(spec, run.spec);
    setRunning(false);
    if (!result) {
      notify('Search cancelled');
      return;
    }
    const trace = result.ok ? new Trace(result) : undefined;
    counter.current = trace ? new ExpansionCounter(trace) : undefined;
    setRun({ spec, result, trace, algorithm: algorithm.id });
    // Start the replay at the beginning: the repair is the interesting part
    setPosition(0);
  };

  /** Runs the chosen algorithms one after the other on the problem shown. */
  const startCompare = async () => {
    if (running || compareProgress) return;
    const current = flushText();
    const currentAnalysis = analyse(current.model);
    if (!current.valid || currentAnalysis.blocking) return;
    const ids = ALGORITHMS.filter((a) => (compareIds ?? defaultCompareIds(current.model, currentAnalysis)).includes(a.id)
      && availability(a, current.model, currentAnalysis).enabled);
    const problemText = text;
    compareCancelled.current = false;
    setPlaying(false);
    setCompareSelected(undefined);
    const rows: Comparison['rows'] = [];
    setComparison({ text: problemText, rows });
    for (let i = 0; i < ids.length; i++) {
      const def = ids[i];
      setCompareProgress({ index: i + 1, total: ids.length, name: def.name });
      const spec = toRuntimeSpec(current.model, def, allParams[def.id] ?? {}, limit);
      const result = await runner.current.run(spec);
      if (!result || compareCancelled.current) break;
      rows.push({ spec, result, trace: result.ok ? new Trace(result) : undefined, algorithm: def.id });
      setComparison({ text: problemText, rows: rows.slice() });
      if (rows.length === 1) setCompareSelected(def.id);
    }
    setCompareProgress(undefined);
    if (compareCancelled.current) notify('Comparison cancelled');
  };

  const replayCompared = (id: string) => {
    const row = comparison?.rows.find((r) => r.algorithm === id);
    if (!row?.trace) return;
    counter.current = new ExpansionCounter(row.trace);
    setAlgorithmId(id);
    setRun(row);
    setPosition(row.trace.length);
    setPlaying(false);
    setTab('run');
  };

  // Playback
  useEffect(() => {
    if (!playing || !run?.trace) return;
    const n = run.trace.length;
    const perTick = Math.max(1, Math.round(speed / 20));
    const interval = Math.max(1000 / speed, 50);
    const t = setInterval(() => {
      setPosition((p) => {
        const next = Math.min(n, p + perTick);
        if (next >= n) setPlaying(false);
        return next;
      });
    }, interval);
    return () => clearInterval(t);
  }, [playing, speed, run]);

  const overlay: Overlay | undefined = useMemo(() => {
    const trace = run?.trace;
    const c = counter.current;
    if (!trace || !c || stale) return undefined;
    c.moveTo(position);
    const atEnd = position >= trace.length;
    if (atEnd && trace.goalNode !== undefined) {
      const front = trace.result.front;
      const path = front?.length ? trace.path(front[Math.min(frontIndex, front.length - 1)]) : trace.solutionPath!;
      return { counts: new Map(c.counts), path, solution: true };
    }
    const node = position > 0 ? trace.nodeAt(position - 1) : undefined;
    return {
      counts: new Map(c.counts),
      current: node !== undefined ? trace.state(node) : undefined,
      path: node !== undefined ? trace.path(node) : [],
      solution: false,
    };
  }, [run, position, stale, frontIndex]);

  // A new run shows its first route of the front
  useEffect(() => setFrontIndex(0), [run]);

  const compareStale = comparison !== undefined && (comparison.text !== text || textHasErrors);

  // In the Compare tab, the canvas shows the selected algorithm's search, or every path on a grid
  const compareOverlay: Overlay | undefined = useMemo(() => {
    if (tab !== 'compare' || !comparison || compareStale) return undefined;
    if (allPaths && model.grid) {
      const paths = comparison.rows
        .map((r, i) => ({ path: r.trace?.solutionPath ?? [], color: PATH_COLORS[i % PATH_COLORS.length] }))
        .filter((p) => p.path.length > 0);
      return { counts: new Map(), path: [], solution: true, paths };
    }
    const row = comparison.rows.find((r) => r.algorithm === compareSelected);
    if (!row?.trace) return undefined;
    const c = new ExpansionCounter(row.trace);
    c.moveTo(row.trace.length);
    const path = row.trace.solutionPath;
    return { counts: c.counts, path: path ?? [], solution: path !== undefined };
  }, [tab, comparison, compareStale, compareSelected, allPaths, model]);
  const shownOverlay = tab === 'compare' ? compareOverlay : overlay;

  const expected: ExpectedResult | undefined = useMemo(() => {
    const r = run?.result;
    if (!r || !r.ok || stale || r.limitReached || !run?.trace) return undefined;
    return expectedResult(model, algorithmById(run.algorithm) ?? algorithm, run.trace);
  }, [run, stale]);

  const warnings = useMemo(() => [...new Set(analysis.problems.flatMap((p) => p.nodes ?? []))], [analysis]);

  const share = async () => {
    const url = location.href.replace(/#.*$/, '') + makeFragment(text, algorithmId);
    window.history.replaceState(null, '', url);
    try {
      await navigator.clipboard.writeText(url);
      notify('Link copied to the clipboard');
    } catch {
      notify('Copy the link from the address bar');
    }
  };

  const doExport = () => {
    const data = exportJson({ text, algorithm: algorithmId, params: allParams, options, limit });
    const url = URL.createObjectURL(new Blob([data], { type: 'application/json' }));
    const a = document.createElement('a');
    a.href = url;
    a.download = 'hipster-problem.json';
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  const doImport = async (file: File) => {
    const content = await file.text();
    const r = importFile(file.name, content, model.directed);
    if (r.error) {
      notify(r.error);
      return;
    }
    if (r.state) {
      if (r.state.algorithm) setAlgorithmId(r.state.algorithm);
      if (r.state.params) setAllParams(r.state.params);
      if (r.state.options) setOptions(r.state.options);
      if (r.state.limit) setLimit(r.state.limit);
      if (r.state.text !== undefined) loadText(r.state.text);
    } else if (r.text !== undefined) {
      loadText(r.text);
    }
    notify(`Imported ${file.name}`);
  };

  const problemPanel = (
    <>
          <ProblemPanel
            model={model}
            analysis={analysis}
            selection={selection}
            onChange={applyModel}
            onRename={(from, to) => {
              applyModel(renameNode(model, from, to));
              setSelection({ kind: 'node', name: to });
            }}
            onDelete={deleteSelection}
            onKind={(kind) => {
              if (kind === kindOf(model)) return;
              loadText(isTextKind(kind) ? KINDS[kind].template : kind === 'multi' ? EXAMPLES.find((x) => x.id === 'tradeoffs')!.text : kind === 'grid' ? formatGrid(emptyGrid(20, 12)) : kind === 'puzzle' ? formatPuzzle(emptyPuzzle())
                : kind === 'queens' ? formatQueens(emptyQueens()) : 'undirected\n');
              setRun(undefined);
              setTimeout(() => canvas.current?.fit(), 0);
            }}
            onGrid={applyGrid}
            onPuzzle={applyPuzzle}
            onQueens={applyQueens}
          />
          <h2>Text</h2>
          {textHasErrors && <p class="error small">The text has errors; the canvas shows the last valid graph.</p>}
          <TextEditor text={text} diagnostics={diagnostics} onChange={onTextChange} />
    </>
  );

  const searchPanel = (
    <>
          <div class="tabs" role="tablist">
            <button type="button" role="tab" aria-selected={tab === 'run'} class={tab === 'run' ? 'active' : ''} onClick={() => setTab('run')}>Run</button>
            <button type="button" role="tab" aria-selected={tab === 'compare'} class={tab === 'compare' ? 'active' : ''} onClick={() => setTab('compare')} data-testid="compare-tab">Compare</button>
            <button type="button" role="tab" aria-selected={tab === 'code'} class={tab === 'code' ? 'active' : ''} onClick={() => setTab('code')} data-testid="code-tab">Java code</button>
          </div>
          {tab === 'run' ? (
            <RunPanel
              model={model}
              analysis={analysis}
              algorithm={algorithm}
              params={params}
              limit={limit}
              running={running}
              textHasErrors={textHasErrors}
              run={run}
              stale={stale}
              position={position}
              playing={playing}
              speed={speed}
              onAlgorithm={setAlgorithmId}
              onParams={(p) => setAllParams({ ...allParams, [algorithm.id]: p })}
              onLimit={(n) => setLimit(n || DEFAULT_LIMIT)}
              onRun={startRun}
              onReplan={replan}
              frontIndex={frontIndex}
              onFrontIndex={(i) => {
                setFrontIndex(i);
                // The route is drawn at the end of the replay
                if (run?.trace) { setPlaying(false); setPosition(run.trace.length); }
              }}
              onCancel={() => runner.current.cancel()}
              onPosition={(p) => { setPlaying(false); setPosition(p); }}
              onPlay={setPlaying}
              onSpeed={setSpeed}
            />
          ) : tab === 'compare' ? (
            <ComparePanel
              model={model}
              analysis={analysis}
              textHasErrors={textHasErrors}
              busy={running || compareProgress !== undefined}
              ids={compareIds ?? defaultCompareIds(model, analysis)}
              comparison={comparison}
              stale={compareStale}
              progress={compareProgress}
              selected={compareSelected}
              allPaths={allPaths}
              onIds={setCompareIds}
              onRun={startCompare}
              onCancel={() => {
                compareCancelled.current = true;
                runner.current.cancel();
              }}
              onSelect={setCompareSelected}
              onReplay={replayCompared}
              onAllPaths={setAllPaths}
            />
          ) : (
            <CodePanel
              model={model}
              algorithm={algorithm}
              params={params}
              options={options}
              expected={expected}
              blocking={analysis.blocking}
              links={{ designer: location.href.replace(/#.*$/, ''), problem: location.href.replace(/#.*$/, '') + makeFragment(text, algorithmId) }}
              onOptions={setOptions}
            />
          )}
    </>
  );

  const centerSection = (
        <section class="center" key="canvas">
          <div class="view-switch" role="tablist" aria-label="View">
            <button type="button" role="tab" aria-selected={centerView === 'problem'} class={centerView === 'problem' ? 'active' : ''} onClick={() => setCenterView('problem')}>Problem</button>
            <button type="button" role="tab" aria-selected={centerView === 'tree'} class={centerView === 'tree' ? 'active' : ''} onClick={() => setCenterView('tree')} data-testid="tree-tab">Search tree</button>
          </div>
          {centerView === 'tree' ? (
            <SearchTreeView
              trace={tab === 'run' && !stale ? run?.trace : undefined}
              position={position}
              onPosition={(p) => { setPlaying(false); setPosition(p); }}
            />
          ) : model.text ? (
            <TextProblemView problem={model.text} trace={tab === 'run' && !stale ? run?.trace : undefined} position={position} />
          ) : model.queens ? (
            <QueensView
              queens={model.queens}
              trace={tab === 'run' && !stale ? run?.trace : undefined}
              position={position}
              current={shownOverlay?.current ?? (shownOverlay?.solution ? shownOverlay.path[shownOverlay.path.length - 1] : undefined)}
              onPosition={(p) => { setPlaying(false); setPosition(p); }}
              onChange={applyQueens}
            />
          ) : model.puzzle ? (
            <PuzzleView puzzle={model.puzzle} overlay={shownOverlay} onChange={applyPuzzle} />
          ) : model.grid ? (
            <>
              <div class="toolbar" role="toolbar" aria-label="Grid tools">
                {([[0, 'Wall'], [1, 'Erase'], ['start', 'Start'], ['goal', 'Goal']] as const).map(([t, label]) => (
                  <button type="button" class={gridTool === t ? 'active' : ''} aria-pressed={gridTool === t} onClick={() => setGridTool(t)}>
                    {label}
                  </button>
                ))}
                <button
                  type="button"
                  class={typeof gridTool === 'number' && gridTool > 1 ? 'active' : ''}
                  aria-pressed={typeof gridTool === 'number' && gridTool > 1}
                  onClick={() => setGridTool(costBrush)}
                >
                  Cost
                </button>
                <select
                  aria-label="Cost to paint"
                  value={costBrush}
                  onChange={(e) => {
                    const c = Number((e.target as HTMLSelectElement).value);
                    setCostBrush(c);
                    setGridTool(c);
                  }}
                >
                  {[2, 3, 4, 5, 6, 7, 8, 9].map((c) => <option value={c}>{c}</option>)}
                </select>
                <span class="separator" />
                <button type="button" onClick={() => applyGrid(randomMaze(model.grid!))}>Random maze</button>
                <button type="button" onClick={() => applyGrid({ ...model.grid!, cells: model.grid!.cells.map(() => 1) })}>Clear</button>
              </div>
              <GridCanvas grid={model.grid} tool={gridTool} overlay={shownOverlay} onChange={applyGrid} />
            </>
          ) : (
          <>
          <div class="toolbar">
            <button type="button" class={connectMode ? 'active' : ''} onClick={() => setConnectMode(!connectMode)} title="Click a state, then another one, to connect them">
              {connectMode ? 'Connecting: click two states' : 'Connect'}
            </button>
            <button
              type="button"
              onClick={() => {
                const name = nextNodeName(model);
                const m = cloneModel(model);
                const xs = m.nodes.map((n) => n.x ?? 0);
                const ys = m.nodes.map((n) => n.y ?? 0);
                m.nodes.push({ name, x: xs.length ? Math.max(...xs) + 100 : 100, y: ys.length ? Math.min(...ys) : 100 });
                applyModel(m);
                setSelection({ kind: 'node', name });
              }}
            >
              Add state
            </button>
            <button type="button" disabled={!selection} onClick={deleteSelection}>Delete</button>
            <button type="button" onClick={() => canvas.current?.fit()}>Fit</button>
            <button
              type="button"
              onClick={async () => {
                const moves = await canvas.current?.layout();
                if (!moves) return;
                const m = cloneModel(model);
                for (const mv of moves) {
                  const n = findNode(m, mv.name);
                  if (n) { n.x = mv.x; n.y = mv.y; }
                }
                applyModel(m);
              }}
            >
              Auto layout
            </button>
          </div>
          <GraphCanvas
            model={model}
            heuristic={analysis.heuristic}
            selection={selection}
            overlay={shownOverlay}
            warnings={warnings}
            connectMode={connectMode}
            onSelect={setSelection}
            onReady={(api) => { canvas.current = api; }}
            onAddNode={(x, y) => {
              const name = nextNodeName(model);
              const m = cloneModel(model);
              m.nodes.push({ name, x, y });
              if (!m.start) m.start = name;
              else if (!m.goal) m.goal = name;
              applyModel(m);
              setSelection({ kind: 'node', name });
            }}
            onMoveNodes={(moves) => {
              const m = cloneModel(model);
              let changed = false;
              for (const mv of moves) {
                const n = findNode(m, mv.name);
                if (n && (n.x !== mv.x || n.y !== mv.y)) { n.x = mv.x; n.y = mv.y; changed = true; }
              }
              if (changed) applyModel(m);
            }}
            onConnect={(from, to) => {
              const m = cloneModel(model);
              m.edges.push(m.objectives ? { from, to, weight: 1, weight2: 1 } : { from, to, weight: 1 });
              applyModel(m);
              setSelection({ kind: 'edge', index: m.edges.length - 1 });
            }}
            onDelete={deleteSelection}
          />
          </>
          )}
        </section>
  );

  return (
    <div class="app">
      <header>
        <h1>Hipster problem designer</h1>
        <select
          aria-label="Examples"
          data-testid="examples"
          value=""
          onChange={(e) => {
            const value = (e.target as HTMLSelectElement).value;
            if (value === 'new') {
              loadText('undirected\n');
            } else if (value === 'new-grid') {
              loadText(formatGrid(emptyGrid(20, 12)));
            } else if (value === 'new-puzzle') {
              loadText(formatPuzzle(emptyPuzzle()));
            } else if (value === 'new-queens') {
              loadText(formatQueens(emptyQueens()));
            } else if (value.startsWith('new-') && isTextKind(value.slice(4))) {
              loadText(KINDS[value.slice(4) as keyof typeof KINDS].template);
            } else {
              const ex = EXAMPLES.find((x) => x.id === value);
              if (ex) {
                loadText(ex.text);
                setAlgorithmId(ex.algorithm);
              }
            }
            setRun(undefined);
            setTimeout(() => canvas.current?.fit(), 0);
            (e.target as HTMLSelectElement).value = '';
          }}
        >
          <option value="">Examples…</option>
          <option value="new">New empty graph</option>
          <option value="new-grid">New empty grid</option>
          <option value="new-puzzle">New 8-puzzle</option>
          <option value="new-queens">New N-Queens</option>
          {TEXT_KINDS.map((k) => <option value={`new-${k}`}>New {KINDS[k].label}</option>)}
          {CATEGORIES.map((c) => (
            <optgroup label={c}>
              {EXAMPLES.filter((x) => x.category === c).map((x) => <option value={x.id} title={x.description}>{x.name}</option>)}
            </optgroup>
          ))}
        </select>
        <button type="button" onClick={undo} title="Undo (Ctrl+Z)">Undo</button>
        <button type="button" onClick={redo} title="Redo (Ctrl+Shift+Z)">Redo</button>
        <button type="button" onClick={() => fileInput.current?.click()} title="Import a designer export (.json), an edge list (.csv) or text">Import</button>
        <input
          ref={fileInput}
          type="file"
          accept=".json,.csv,.txt"
          hidden
          onChange={(e) => {
            const f = (e.target as HTMLInputElement).files?.[0];
            if (f) doImport(f);
            (e.target as HTMLInputElement).value = '';
          }}
        />
        <button type="button" onClick={doExport}>Export</button>
        <button type="button" onClick={share} data-testid="share">Share link</button>
        <span class="spacer" />
        <a href="https://github.com/gahrae/hipster" target="_blank" rel="noopener">Hipster on GitHub</a>
        <button type="button" onClick={() => setHelp(!help)} aria-expanded={help}>Help</button>
      </header>

      {help && <Help onClose={() => setHelp(false)} onResetLayout={() => setLayout(defaultLayout())} />}

      <main>
        {layout.order.map((slot, i) => {
          if (slot === 'canvas') return centerSection;
          return (
            <SidePanel
              key={slot}
              id={slot}
              title={slot === 'problem' ? 'Problem' : 'Search'}
              side={sideOf(layout, slot)}
              width={layout.widths[slot]}
              collapsed={layout.collapsed[slot]}
              canMoveLeft={i > 0}
              canMoveRight={i < layout.order.length - 1}
              onMove={(d) => setLayout(movePanel(layout, slot, d))}
              onCollapse={(c) => setLayout(setCollapsed(layout, slot, c))}
              onWidth={(w) => setLayout(setWidth(layout, slot, w))}
            >
              {slot === 'problem' ? problemPanel : searchPanel}
            </SidePanel>
          );
        })}
      </main>
      {toast && <div class="toast" role="status">{toast}</div>}
    </div>
  );
}

function Help({ onClose, onResetLayout }: { onClose: () => void; onResetLayout: () => void }) {
  return (
    <div class="help" role="dialog" aria-label="Help">
      <button type="button" class="close" onClick={onClose} aria-label="Close help">×</button>
      <h2>How to use the designer</h2>
      <ol>
        <li>Draw a graph on the canvas or type it as text. Both stay in sync.</li>
        <li>Choose the start and the goal: select a state and click Start or Goal.</li>
        <li>Choose an algorithm and click Run (Ctrl+Enter). Replay the search step by step.</li>
        <li>Or open Compare to run several algorithms on the same problem and see which one explores less.</li>
        <li>After an LPA*, D* Lite or AD* run, change the problem and click Replan: the algorithm repairs its path.</li>
        <li>Open "Java code" to copy the code, or download a Maven project with a JUnit test that checks the result.</li>
      </ol>
      <h3>Canvas</h3>
      <ul>
        <li>Double-click an empty spot: add a state. The first two become the start and the goal.</li>
        <li>Shift-click a state: connect the selected state to it. Or use Connect and click two states.</li>
        <li>Drag states to move them. Delete or Backspace removes the selection.</li>
        <li>Ctrl+Z and Ctrl+Shift+Z: undo and redo.</li>
      </ul>
      <h3>Panels</h3>
      <ul>
        <li>← and → move a panel to the other side of the canvas or past the other panel; « or » hides it. Click a hidden panel to show it.</li>
        <li>Drag the inner edge of a panel to resize it (or focus it and use the arrow keys).</li>
      </ul>
      <p><button type="button" onClick={onResetLayout}>Reset layout</button></p>
      <h3>Grids</h3>
      <ul>
        <li>Choose Problem: grid (or New empty grid in Examples). Each free cell is a state.</li>
        <li>Pick a tool and click or drag: Wall, Erase, Cost (2 to 9: the cost of entering the cell), Start, Goal. The right button erases.</li>
        <li>4 moves, or 8 with diagonals (×1.41, no cutting corners of walls). The distance heuristic is the Manhattan or octile distance times the lowest cell cost.</li>
      </ul>
      <h3>Sliding puzzles</h3>
      <ul>
        <li>Choose Problem: sliding puzzle (or New 8-puzzle in Examples). Each board is a state and each move costs 1.</li>
        <li>Click a tile next to the blank to slide it, in the start or the goal board, or shuffle the start board.</li>
        <li>Heuristics: misplaced tiles, or the Manhattan distance of the tiles to their place (better informed). Neither overestimates.</li>
        <li>The replay shows the board expanded at each step and the moves that reach it.</li>
      </ul>
      <h3>N-Queens (local search)</h3>
      <ul>
        <li>Choose Problem: N-Queens, or the 8 queens example. Local search improves a board instead of finding a path: it stops when no queens attack each other, or when it gets stuck.</li>
        <li>Click a square of the start board to move a queen. The seed fixes the random choices, so a run can be repeated (the generated Java code finds the same board).</li>
        <li>The chart shows the score at each step: click it to replay from there.</li>
      </ul>
      <h3>Two costs (multiobjective)</h3>
      <ul>
        <li>Choose Problem: graph with two costs, or the "Fast or cheap" example. Each edge has two costs, such as time and toll.</li>
        <li>Multiobjective LS finds the Pareto front: every route that no other route beats on both costs. Select a route in the chart or the table to show it on the graph.</li>
      </ul>
      <h3>Problems written as text</h3>
      <ul>
        <li>Choose Problem: state machine, planning, Sokoban, Sudoku, travelling salesman, sequence alignment or agents on a grid (or an example of the Planning, Puzzles, Constraints, Optimisation, Sequences or Multi-agent groups). The problem is the text: its first word is the kind, option lines follow, then the problem.</li>
        <li>The goal is a condition (a solved board, a plan that reaches the goal facts), not one state, so the searches that start from the goal are not offered.</li>
        <li>The Formulation section shows the states, actions, costs, goal test and heuristic of the problem. The Search tree tab shows the nodes the search created; click one to replay up to it.</li>
      </ul>
      <pre>{`machine               # integer variables, conditions and effects
var a 0..8            # or: var p[1..5] 0..5 (an array)
var b 0..3
start a=0 b=0         # p=[3,1,5,2,4] for an array
goal a == 4 || b == 4
action fill_a cost 1: a < 8 -> a = 8
action pour(n in 1..3): a >= n && b + n <= 3 -> a = a - n, b = b + n
heuristic 0           # optional: an estimate of the cost left, never too high
# effects read the values before the action; sum/count/all/any(i in 1..5: ...)`}</pre>
      <pre>{`planning              # STRIPS
option heuristic ff   # none, goalcount, max (admissible), add, ff
objects block: a b c  # or untyped: objects a b
init on(a,b) clear(a) handempty
goal on(b,a)
action pickup(?x - block)
  pre clear(?x) ontable(?x) handempty
  add holding(?x)
  del clear(?x) ontable(?x) handempty
  cost 1`}</pre>
      <pre>{`sokoban               # # wall, @ player, $ box, . goal, * box on goal
option deadlocks true # skip boxes pushed into a corner
#####
#@$.#
#####`}</pre>
      <pre>{`sudoku                # 4 or 9 rows, . for an empty cell
option mrv true       # fill the cell with the fewest values first
option forward true   # skip values that leave a cell without values
1.../..2./.3../...4`}</pre>
      <pre>{`tsp                   # a city per line: name x y
option formulation path   # path: build the tour city by city; tour: local search on full tours
A 0 0
B 40 10
C 20 30`}</pre>
      <pre>{`alignment             # two sequences, one per line
option mismatch 1
option gap 2
GATTACA
GCATGCU`}</pre>
      <pre>{`mapf                  # a-h agents, A-H their goals, # wall
a.#B
b..A`}</pre>
      <h3>Text notation</h3>
      <pre>{`undirected            # or: directed
A -- B 4              # edge with weight 4 (default 1)
B -> C 2              # directed edge (in a directed graph)
node D                # a state without edges
start A
goal C
heuristic distance    # none, distance or table
h A 5                 # heuristic value (table)
pos A 120 40          # position on the canvas
objectives time toll  # two costs per edge: A -- B 7 1`}</pre>
      <pre>{`grid 8                # or: grid 4 (moves)
heuristic distance    # or: none
S...X....             # . free, X wall, 2-9 cost,
..2.X..G.             # S start, G goal`}</pre>
      <pre>{`puzzle 3              # or: puzzle 4 (15-puzzle), puzzle 2
heuristic manhattan   # none, misplaced or manhattan
start _52/481/763     # rows separated by /, _ blank
goal 123/456/78_      # optional: tiles in order`}</pre>
      <pre>{`queens 8
start 0 0 0 0 0 0 0 0 # column of each row's queen
seed 1                # random numbers`}</pre>
      <p>
        Editing on the canvas rewrites the text (comments are lost). The straight-line heuristic is the distance
        between positions, scaled down so it never overestimates the cost of an edge.
      </p>
      <p>
        Searches run in the browser with Hipster's own code, compiled to JavaScript with TeaVM, so they behave like
        the generated Java code. When states tie, the JVM's priority queue can pick another path of the same cost. Nothing is sent to a server; the problem is saved in this browser.
      </p>
    </div>
  );
}
