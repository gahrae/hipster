import { type AlgorithmDef, type ParamValues, cleanParams } from './algorithms.ts';
import { distanceScale, heuristicValues } from './heuristic.ts';
import { type GridModel, formatGrid, minCost } from './grid.ts';
import { type GraphModel } from './model.ts';
import { formatNumber } from './notation.ts';
import { type PuzzleModel } from './puzzle.ts';
import { type QueensModel } from './queens.ts';
import { type Trace, bestLocal, frontCosts } from './trace.ts';
import { generateTextMain, generateTextTest, textClass, textDescription } from './codegen-text.ts';
import type { TextProblem } from './textproblem.ts';

export interface CodeOptions {
  packageName: string;
  className: string;
}

/** Result of the run in the browser, checked by the generated test. */
export interface ExpectedResult {
  found: boolean;
  path?: string[];
  cost?: number;
  /** Local search: the best board and its score (pairs of attacking queens). */
  board?: string;
  score?: number;
  /** Multiobjective search: the two costs of each route of the Pareto front, sorted by the first. */
  front?: [number, number][];
  /** Names of the two costs (fields of the generated Cost class). */
  objectives?: [string, string];
}

/** The result of a complete run that the generated test checks (the same in the page and in generate-check). */
export function expectedResult(model: GraphModel, def: AlgorithmDef, trace: Trace): ExpectedResult {
  const r = trace.result;
  if (model.queens) return { found: r.found, ...bestLocal(trace) };
  if (model.objectives) return { found: r.found, front: frontCosts(trace), objectives: model.objectives };
  if (model.text) {
    const g = trace.goalNode;
    return { found: r.found, path: trace.solutionPath, cost: g === undefined ? undefined : ((def.local ? trace.estimate(g) : trace.cost(g)) ?? undefined) };
  }
  return { found: r.found, path: trace.solutionPath, cost: trace.solutionCost };
}

export interface GeneratedFile {
  path: string;
  content: string;
}

/** The release of Hipster that generated projects use: a tag of github.com/gahrae/hipster, built by JitPack. */
export const HIPSTER_VERSION = 'v1.1.0';

/** Where generated projects get hipster-core from. */
export interface HipsterArtifact {
  groupId: string;
  version: string;
  /** Whether the JitPack repository is needed. */
  jitpack: boolean;
}

export const JITPACK_HIPSTER: HipsterArtifact = { groupId: 'com.github.gahrae.hipster', version: HIPSTER_VERSION, jitpack: true };
const JUNIT_VERSION = '5.11.4';
const NODE = 'WeightedNode<Double, String, Double>';
const ADSTAR_NODE = 'ADStarNodeImpl<Double, String, Double>';
const ADSTAR_PUZZLE_NODE = 'ADStarNodeImpl<Void, String, Double>';

/**
 * solve() for AD*: a search with each epsilon, from the initial one down to 1. Each search reuses
 * the previous one; the goal node with the lowest cost is the result.
 */
function adStarSolve(def: AlgorithmDef, params: ParamValues, create: string, action: string, node: string, imports: Set<string>, o: string[]) {
  const p = cleanParams(def, params);
  imports.add('es.usc.citius.hipster.algorithm.ADStarForward');
  imports.add('es.usc.citius.hipster.model.impl.ADStarNodeImpl');
  imports.add('java.util.Collections');
  o.push(`        ADStarForward<${action}, String, Double, ${node}>.Iterator it = ${create}.iterator();`);
  o.push(`        for (double epsilon = ${javaDouble(Math.max(1, p.epsilon as number))}; ; epsilon = Math.max(1, epsilon - ${javaDouble(p.decrement as number)})) {`);
  o.push('            // Searches again with the new epsilon, reusing what the previous search found');
  o.push('            it.setEpsilon(epsilon);');
  o.push('            while (it.hasNext()) {');
  o.push('                it.next();');
  o.push('            }');
  o.push('            if (epsilon <= 1) break;');
  o.push('        }');
  o.push(`        ${node} best = Collections.min(it.getGoalNodes());`);
  o.push("        // An infinite cost means that the goal can't be reached");
  o.push('        return best.getG().isInfinite() ? null : best;');
}

const JAVA_KEYWORDS = new Set(('abstract assert boolean break byte case catch char class const continue default do double else enum ' +
  'extends final finally float for goto if implements import instanceof int interface long native new package private ' +
  'protected public return short static strictfp super switch synchronized this throw throws transient try void volatile ' +
  'while true false null var record yield sealed permits').split(' '));

export function validClassName(name: string): boolean {
  return /^[A-Z][A-Za-z0-9_]*$/.test(name) && !JAVA_KEYWORDS.has(name);
}

export function validPackageName(name: string): boolean {
  return name.split('.').every((p) => /^[a-z_][a-z0-9_]*$/.test(p) && !JAVA_KEYWORDS.has(p));
}

export function javaDouble(value: number): string {
  return `${value}d`;
}

export function str(value: string): string {
  return JSON.stringify(value);
}

export function paramArgs(def: AlgorithmDef, params: ParamValues): string {
  const p = cleanParams(def, params);
  switch (def.id) {
    case 'dls': return `, ${p.depth}`;
    case 'iddfs': return `, ${p.maxDepth}, ${p.prune}`;
    case 'wastar': return `, ${javaDouble(p.weight as number)}`;
    case 'beam': return `, ${p.width}`;
    case 'idastar': return `, ${p.prune}`;
    case 'smastar': return `, ${p.memory}`;
    case 'arastar': return `, ${javaDouble(p.epsilon as number)}, ${javaDouble(p.decrement as number)}`;
    case 'ksp': return `, ${p.k}`;
    case 'lrtastar': return `, ${p.trials}`;
    default: return '';
  }
}

export function describeParams(def: AlgorithmDef, params: ParamValues): string {
  const p = cleanParams(def, params);
  const parts = def.params.map((d) => `${d.label.toLowerCase()} ${p[d.name]}`);
  return parts.length ? ` (${parts.join(', ')})` : '';
}

export function generateMain(model: GraphModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  if (model.text) return generateTextMain(model.text, def, params, options);
  if (model.puzzle) return generatePuzzleMain(model.puzzle, def, params, options);
  if (model.queens) return generateQueensMain(model.queens, def, params, options);
  if (model.objectives) return generateMultiMain(model, model.objectives, options);
  const { packageName, className } = options;
  const grid = model.grid;
  const heuristic = def.usesHeuristic && !def.pairHeuristic ? heuristicValues(model) : {};
  const useHeuristic = def.usesHeuristic && !def.pairHeuristic && model.heuristic !== 'none';
  const scale = !def.pairHeuristic ? 0 : grid ? (model.pairScale ?? 0) : model.heuristic === 'distance' ? distanceScale(model) : 0;
  const imports = new Set([
    'es.usc.citius.hipster.algorithm.Hipster',
    'es.usc.citius.hipster.graph.GraphBuilder',
    'es.usc.citius.hipster.graph.GraphSearchProblem',
    'es.usc.citius.hipster.graph.HipsterGraph',
    'es.usc.citius.hipster.model.impl.WeightedNode',
    'java.util.ArrayList',
    'java.util.List',
  ]);
  const o: string[] = [];
  const graphType = model.directed ? 'directed' : 'undirected';

  o.push(`    public static final String START = ${str(model.start!)};`);
  o.push(`    public static final String GOAL = ${str(model.goal!)};`);
  o.push('');

  if (grid) {
    gridSection(grid, model, useHeuristic, scale, imports, o);
  } else {
  if (useHeuristic) {
    imports.add('es.usc.citius.hipster.model.function.HeuristicFunction');
    imports.add('java.util.HashMap');
    imports.add('java.util.Map');
    o.push('    /** Estimated cost from each state to the goal. States not listed estimate 0. */');
    o.push('    private static final Map<String, Double> HEURISTIC = new HashMap<>();');
    o.push('');
    o.push('    static {');
    for (const [state, value] of Object.entries(heuristic)) o.push(`        HEURISTIC.put(${str(state)}, ${javaDouble(value)});`);
    o.push('    }');
    o.push('');
  }
  if (scale > 0) {
    imports.add('es.usc.citius.hipster.algorithm.DStarLite');
    imports.add('java.util.HashMap');
    imports.add('java.util.Map');
    o.push('    /** Position of each state, for the straight-line heuristic. */');
    o.push('    private static final Map<String, double[]> POSITIONS = new HashMap<>();');
    o.push('');
    o.push('    /** Lowest weight per unit of length of the edges, so the heuristic never overestimates. */');
    o.push(`    private static final double SCALE = ${scale};`);
    o.push('');
    o.push('    static {');
    for (const n of model.nodes) {
      if (n.x !== undefined && n.y !== undefined) o.push(`        POSITIONS.put(${str(n.name)}, new double[]{${n.x}, ${n.y}});`);
    }
    o.push('    }');
    o.push('');
  }

  o.push(`    /** The ${graphType} graph: ${model.nodes.length} states and ${model.edges.length} edges. */`);
  o.push('    public static HipsterGraph<String, Double> graph() {');
  o.push('        return GraphBuilder.<String, Double>create()');
  for (const e of model.edges) o.push(`                .connect(${str(e.from)}).to(${str(e.to)}).withEdge(${javaDouble(e.weight)})`);
  o.push(`                .create${model.directed ? 'Directed' : 'Undirected'}Graph();`);
  o.push('    }');
  o.push('');

  if (useHeuristic) {
    o.push('    public static HeuristicFunction<String, Double> heuristic() {');
    o.push('        return state -> HEURISTIC.getOrDefault(state, 0d);');
    o.push('    }');
    o.push('');
  }
  if (scale > 0) {
    o.push('    /** Straight-line distance between two states, times SCALE. */');
    o.push('    public static DStarLite.Heuristic<String, Double> heuristic() {');
    o.push('        return (from, to) -> {');
    o.push('            double[] a = POSITIONS.get(from);');
    o.push('            double[] b = POSITIONS.get(to);');
    o.push('            if (a == null || b == null) return 0d;');
    o.push('            double dx = a[0] - b[0];');
    o.push('            double dy = a[1] - b[1];');
    o.push('            return SCALE * Math.sqrt(dx * dx + dy * dy);');
    o.push('        };');
    o.push('    }');
    o.push('');
  }
  }

  const base = 'GraphSearchProblem.startingFrom(START).goalAt(GOAL).in(graph())\n                .takeCostsFromEdges()';
  const withH = useHeuristic ? '\n                .useHeuristicFunction(heuristic())' : '';
  if (def.components) {
    imports.add('es.usc.citius.hipster.model.problem.SearchComponents');
    o.push('    public static SearchComponents<Double, String, Double> components() {');
    o.push(`        return ${base}${withH}\n                .components();`);
  } else {
    imports.add('es.usc.citius.hipster.model.problem.SearchProblem');
    o.push(`    public static SearchProblem<Double, String, ${NODE}> problem() {`);
    o.push(`        return ${base}${withH}\n                .build();`);
  }
  o.push('    }');
  o.push('');

  const input = def.components ? 'components()' : 'problem()';
  let args = paramArgs(def, params);
  if (def.pairHeuristic) args = scale > 0 ? ', heuristic()' : ', null';
  if (def.id === 'dfbnb') args = `, GOAL, ${cleanParams(def, params).prune}`;
  const create = `Hipster.${def.factory}(${input}${args})`;
  o.push('    /**');
  o.push(`     * Searches a path from START to GOAL with ${def.name}${describeParams(def, params)}.`);
  o.push('     *');
  o.push('     * @return the goal node (call path() for the path), or null if the goal can\'t be reached');
  o.push('     */');
  const nodeT = def.id === 'adstar' ? ADSTAR_NODE : NODE;
  o.push(`    public static ${nodeT} solve() {`);
  if (def.id === 'adstar') {
    adStarSolve(def, params, create, 'Double', ADSTAR_NODE, imports, o);
  } else if (def.id === 'dfbnb') {
    o.push('        // Iterates over better and better solutions until none is left: solve() returns the last (the best)');
    o.push(`        return ${create}.solve();`);
  } else if (def.id === 'ksp') {
    imports.add('java.util.Iterator');
    o.push('        // The paths come cheapest first: take the first one (call next() again for the alternatives)');
    o.push(`        Iterator<${NODE}> it = ${create}.iterator();`);
    o.push('        return it.hasNext() ? it.next() : null;');
  } else if (def.run === 'exhaust') {
    imports.add('java.util.Iterator');
    o.push(def.id === 'arastar'
      ? '        // ARA* returns the goal node once per search, each time with a cheaper path: keep the last one'
      : def.id === 'lrtastar'
      ? '        // LRTA* returns each move of the agent; each trial ends at the goal. Keep the last trip, the best one learned'
      : '        // The cost found by Bellman-Ford is only optimal when its iterator ends: keep the last goal node');
    o.push(`        ${NODE} best = null;`);
    o.push(`        Iterator<${NODE}> it = ${create}.iterator();`);
    o.push('        while (it.hasNext()) {');
    o.push(`            ${NODE} node = it.next();`);
    o.push('            if (GOAL.equals(node.state())) best = node;');
    o.push('        }');
    o.push('        return best;');
  } else {
    o.push('        // search() returns the last node visited when the goal is not found');
    o.push(`        ${NODE} node = ${create}.search(GOAL).getGoalNode();`);
    o.push('        return node != null && GOAL.equals(node.state()) ? node : null;');
  }
  o.push('    }');
  o.push('');
  o.push('    /** States of the path to a node, from the start. */');
  o.push(`    public static List<String> statePath(${nodeT} node) {`);
  o.push('        List<String> states = new ArrayList<>();');
  o.push(`        for (${nodeT} n : node.path()) {`);
  o.push('            states.add(n.state());');
  o.push('        }');
  o.push('        return states;');
  o.push('    }');
  o.push('');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${nodeT} goal = solve();`);
  o.push('        if (goal == null) {');
  o.push('            System.out.println("No path from " + START + " to " + GOAL);');
  o.push('        } else {');
  o.push('            System.out.println("Path: " + statePath(goal) + ", cost " + goal.getCost());');
  o.push('        }');
  o.push('    }');

  const header = [
    `package ${packageName};`,
    '',
    ...[...imports].filter((i) => !i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    ...[...imports].filter((i) => i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    '/**',
    grid
      ? ` * ${def.name} from ${model.start} to ${model.goal} in a ${grid.width} x ${grid.height} grid with ${grid.moves} moves.`
      : ` * ${def.name} from ${model.start} to ${model.goal} in a ${graphType} graph.`,
    ' * Generated by the Hipster problem designer.',
    ' */',
    `public class ${className} {`,
    '',
  ];
  return [...header, ...o, '}', ''].join('\n');
}

/**
 * Grid problem: the map as text, and the graph built from it in a loop (in the same order as
 * gridToGraph, so the algorithms break ties the same way).
 */
function gridSection(grid: GridModel, model: GraphModel, useHeuristic: boolean, scale: number, imports: Set<string>, o: string[]): void {
  const rows = formatGrid(grid).split('\n').filter((l) => l && !l.startsWith('grid') && !l.startsWith('heuristic'));
  o.push("    /** The grid: '.' free (cost 1), '1'-'9' cost of entering the cell, 'X' wall, 'S' start, 'G' goal. */");
  o.push('    private static final String[] MAP = {');
  rows.forEach((r, i) => o.push(`            ${str(r)}${i < rows.length - 1 ? ',' : ''}`));
  o.push('    };');
  o.push('');
  o.push(`    /** Moves: ${grid.moves === 4 ? 'right, down, left and up' : 'the 4 orthogonal ones, then the diagonal ones'}. */`);
  o.push('    private static final int[][] MOVES = {');
  o.push(`            ${MOVES_JAVA.slice(0, grid.moves).join(', ')}`);
  o.push('    };');
  o.push('');
  if (useHeuristic || scale > 0) {
    o.push('    /** Lowest cost of a cell: the heuristic multiplies the distance by it, so it never overestimates. */');
    o.push(`    private static final double MIN_COST = ${minCost(grid)};`);
    o.push('');
  }
  o.push('    private static boolean free(int x, int y) {');
  o.push("        return y >= 0 && y < MAP.length && x >= 0 && x < MAP[y].length() && MAP[y].charAt(x) != 'X';");
  o.push('    }');
  o.push('');
  o.push('    /** Cost of entering a cell. */');
  o.push('    private static double cost(int x, int y) {');
  o.push('        char c = MAP[y].charAt(x);');
  o.push("        return c >= '1' && c <= '9' ? c - '0' : 1;");
  o.push('    }');
  o.push('');
  o.push('    /** Column and row of a state ("x,y"). */');
  o.push('    private static int[] cell(String state) {');
  o.push('        int comma = state.indexOf(\',\');');
  o.push('        return new int[]{Integer.parseInt(state.substring(0, comma)), Integer.parseInt(state.substring(comma + 1))};');
  o.push('    }');
  o.push('');
  o.push(`    /** The graph of the free cells: ${model.nodes.length} states and ${model.edges.length} moves. */`);
  o.push('    public static HipsterGraph<String, Double> graph() {');
  o.push('        GraphBuilder<String, Double> builder = GraphBuilder.create();');
  o.push('        for (int y = 0; y < MAP.length; y++) {');
  o.push('            for (int x = 0; x < MAP[y].length(); x++) {');
  o.push('                if (!free(x, y)) continue;');
  o.push('                for (int[] m : MOVES) {');
  o.push('                    int nx = x + m[0];');
  o.push('                    int ny = y + m[1];');
  o.push('                    if (!free(nx, ny)) continue;');
  o.push('                    boolean diagonal = m[0] != 0 && m[1] != 0;');
  o.push('                    // A diagonal move can\'t cut the corner of a wall');
  o.push('                    if (diagonal && !(free(x + m[0], y) && free(x, y + m[1]))) continue;');
  o.push('                    double cost = diagonal ? Math.sqrt(2) * cost(nx, ny) : cost(nx, ny);');
  o.push('                    builder.connect(x + "," + y).to(nx + "," + ny).withEdge(cost);');
  o.push('                }');
  o.push('            }');
  o.push('        }');
  o.push('        return builder.createDirectedGraph();');
  o.push('    }');
  o.push('');
  if (useHeuristic) {
    imports.add('es.usc.citius.hipster.model.function.HeuristicFunction');
    o.push(`    /** ${grid.moves === 4 ? 'Manhattan' : 'Octile'} distance to the goal, times MIN_COST. */`);
    o.push('    public static HeuristicFunction<String, Double> heuristic() {');
    o.push('        int[] goal = cell(GOAL);');
    o.push('        return state -> {');
    o.push('            int[] c = cell(state);');
    o.push('            double dx = Math.abs(c[0] - goal[0]);');
    o.push('            double dy = Math.abs(c[1] - goal[1]);');
    o.push(grid.moves === 4
      ? '            return MIN_COST * (dx + dy);'
      : '            return MIN_COST * (Math.max(dx, dy) + (Math.sqrt(2) - 1) * Math.min(dx, dy));');
    o.push('        };');
    o.push('    }');
    o.push('');
  }
  if (scale > 0) {
    imports.add('es.usc.citius.hipster.algorithm.DStarLite');
    o.push('    /** Straight-line distance between two cells, times MIN_COST. */');
    o.push('    public static DStarLite.Heuristic<String, Double> heuristic() {');
    o.push('        return (from, to) -> {');
    o.push('            int[] a = cell(from);');
    o.push('            int[] b = cell(to);');
    o.push('            double dx = a[0] - b[0];');
    o.push('            double dy = a[1] - b[1];');
    o.push('            return MIN_COST * Math.sqrt(dx * dx + dy * dy);');
    o.push('        };');
    o.push('    }');
    o.push('');
  }
}

const MOVES_JAVA = ['{1, 0}', '{0, 1}', '{-1, 0}', '{0, -1}', '{1, 1}', '{-1, 1}', '{-1, -1}', '{1, -1}'];

/** With puzzle, each step of the path must be a move of the puzzle instead of an edge of the graph. */
export function generateTest(def: AlgorithmDef, options: CodeOptions, expected: ExpectedResult, puzzle = false, text?: TextProblem): string {
  if (text) return generateTextTest(text, def, options, expected);
  if (expected.board !== undefined) return generateQueensTest(def, options, expected);
  if (expected.front !== undefined) return generateMultiTest(options, expected);
  const { packageName, className } = options;
  const adstar = def.id === 'adstar';
  const node = adstar ? (puzzle ? ADSTAR_PUZZLE_NODE : ADSTAR_NODE) : puzzle ? PUZZLE_NODE : NODE;
  const o = [`package ${packageName};`, ''];
  if (expected.found) {
    o.push(
      ...(puzzle ? [] : ['import es.usc.citius.hipster.graph.GraphEdge;', 'import es.usc.citius.hipster.graph.HipsterGraph;']),
      adstar ? 'import es.usc.citius.hipster.model.impl.ADStarNodeImpl;' : 'import es.usc.citius.hipster.model.impl.WeightedNode;',
      'import org.junit.jupiter.api.Test;',
      '',
      'import java.util.List;',
      '',
    );
    if (def.optimal) o.push('import static org.junit.jupiter.api.Assertions.assertEquals;');
    o.push('import static org.junit.jupiter.api.Assertions.assertNotNull;');
    o.push('import static org.junit.jupiter.api.Assertions.assertTrue;');
  } else {
    o.push('import org.junit.jupiter.api.Test;', '');
    o.push('import static org.junit.jupiter.api.Assertions.assertNull;');
  }
  o.push('', '/**', ` * Checks the result of ${def.name} seen in the Hipster problem designer.`);
  if (expected.found) {
    const path = expected.path ?? [];
    const shown = path.length > 12 ? [...path.slice(0, 6), '...', ...path.slice(-3)] : path;
    o.push(
      ' * <p>',
      ` * The designer found the path ${shown.join(', ')} (cost ${formatNumber(expected.cost ?? 0)}).`,
      " * Nodes of equal priority can leave a priority queue in another order on the JVM than in the",
      " * designer, so the test accepts any path from START to GOAL${def.optimal ? ' with the same cost' : ''}.",
    );
  }
  o.push(' */', `class ${className}Test {`, '');
  o.push('    @Test');
  if (expected.found) {
    o.push(`    void findsAPath${def.optimal ? 'OfTheSameCost' : ''}() {`);
    o.push(`        ${node} goal = ${className}.solve();`);
    o.push('        assertNotNull(goal, "No path found");');
    o.push(`        List<String> path = ${className}.statePath(goal);`);
    o.push(`        assertTrue(path.get(0).equals(${className}.START) && path.get(path.size() - 1).equals(${className}.GOAL), "Path from START to GOAL");`);
    if (puzzle) {
      o.push('        for (int i = 1; i < path.size(); i++) {');
      o.push(`            assertTrue(${className}.moves(path.get(i - 1)).contains(path.get(i)), "No move from " + path.get(i - 1) + " to " + path.get(i));`);
      o.push('        }');
    } else {
      o.push(`        HipsterGraph<String, Double> graph = ${className}.graph();`);
      o.push('        for (int i = 1; i < path.size(); i++) {');
      o.push('            assertTrue(connected(graph, path.get(i - 1), path.get(i)), "No edge from " + path.get(i - 1) + " to " + path.get(i));');
      o.push('        }');
    }
    if (def.optimal) o.push(`        assertEquals(${javaDouble(expected.cost ?? 0)}, goal.getCost(), 1e-6);`);
    o.push('    }');
    if (puzzle) {
      o.push('}', '');
      return o.join('\n');
    }
    o.push('');
    o.push('    private static boolean connected(HipsterGraph<String, Double> graph, String from, String to) {');
    o.push('        for (GraphEdge<String, Double> e : graph.edgesOf(from)) {');
    o.push('            if (e.getVertex1().equals(from) && e.getVertex2().equals(to)) return true;');
    o.push('            if (e.getType() == GraphEdge.Type.UNDIRECTED && e.getVertex2().equals(from) && e.getVertex1().equals(to)) return true;');
    o.push('        }');
    o.push('        return false;');
  } else {
    o.push('    void findsNoPath() {');
    o.push(`        assertNull(${className}.solve());`);
  }
  o.push('    }', '}', '');
  return o.join('\n');
}

export function generatePom(options: CodeOptions, hipster: HipsterArtifact = JITPACK_HIPSTER): string {
  const artifact = options.className.replace(/([a-z0-9])([A-Z])/g, '$1-$2').toLowerCase();
  const repositories = hipster.jitpack ? `
    <!-- hipster-core comes from JitPack, which builds it from github.com/gahrae/hipster; the rest from Maven Central -->
    <repositories>
        <repository>
            <id>central</id>
            <url>https://repo.maven.apache.org/maven2</url>
        </repository>
        <repository>
            <id>jitpack.io</id>
            <url>https://jitpack.io</url>
        </repository>
    </repositories>
` : '';
  return `<?xml version="1.0" encoding="UTF-8"?>
<!--
  Generated by the Hipster problem designer. "mvn test" runs the test, "mvn compile exec:java" the search.
-->
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <groupId>${options.packageName}</groupId>
    <artifactId>${artifact}</artifactId>
    <version>1.0-SNAPSHOT</version>

    <properties>
        <maven.compiler.release>11</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    </properties>
${repositories}
    <dependencies>
        <dependency>
            <groupId>${hipster.groupId}</groupId>
            <artifactId>hipster-core</artifactId>
            <version>${hipster.version}</version>
        </dependency>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <version>${JUNIT_VERSION}</version>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <plugin>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
            </plugin>
            <plugin>
                <artifactId>maven-surefire-plugin</artifactId>
                <version>3.5.2</version>
            </plugin>
            <plugin>
                <!-- mvn compile exec:java runs the search -->
                <groupId>org.codehaus.mojo</groupId>
                <artifactId>exec-maven-plugin</artifactId>
                <version>3.5.0</version>
                <configuration>
                    <mainClass>${options.packageName}.${options.className}</mainClass>
                </configuration>
            </plugin>
        </plugins>
    </build>
</project>
`;
}

/** Where the README links to: the designer, and the problem in it. */
export interface ProjectLinks {
  designer: string;
  /** The designer with this problem and algorithm (a share link). */
  problem?: string;
}

const DESIGNER_URL = 'https://gahrae.github.io/hipster/designer/';

/** README.md of the Maven project: what it is and how to run it. */
export function generateReadme(model: GraphModel, def: AlgorithmDef, options: CodeOptions, expected?: ExpectedResult,
                               links: ProjectLinks = { designer: DESIGNER_URL }): string {
  const dir = options.packageName.replace(/\./g, '/');
  const grid = model.grid;
  const what = model.text
    ? textDescription(model.text)
    : model.objectives
    ? `a graph whose edges have two costs (${model.objectives.join(' and ')})`
    : model.queens
    ? `the ${model.queens.size}-queens problem (local search)`
    : model.puzzle
    ? `the ${model.puzzle.size * model.puzzle.size - 1}-puzzle`
    : grid
    ? `a ${grid.width} × ${grid.height} grid with ${grid.moves} moves`
    : `a ${model.directed ? 'directed' : 'undirected'} graph of ${model.nodes.length} states and ${model.edges.length} edges`;
  const o = [
    `# ${options.className}`,
    '',
    model.text
      ? `${def.name} (\`Hipster.${def.factory}\`) on ${what}, with`
      : `${def.name} (\`Hipster.${def.factory}\`) from \`${model.start}\` to \`${model.goal}\` in ${what}, with`,
    `[Hipster4j](https://github.com/gahrae/hipster). Generated by the [Hipster problem designer](${links.designer}).`,
  ];
  if (links.problem) o.push('', `[Open this problem in the designer](${links.problem}) to change it, run it step by step or try other algorithms.`);
  o.push(
    '',
    '## Requirements',
    '',
    '- JDK 11 or later, and Maven.',
    `- Maven downloads hipster-core ${HIPSTER_VERSION} from [JitPack](https://jitpack.io/#gahrae/hipster), which builds it`,
    '  from the Hipster repository.',
    '',
    '## Run',
    '',
    '```',
    'mvn compile exec:java   # runs the search and prints the path and its cost',
  );
  if (expected) o.push('mvn test                # runs the JUnit test');
  o.push('```', '', '## Files', '');
  o.push(`- \`src/main/java/${dir}/${options.className}.java\`: the problem (${model.text ? `the text read by ${textClass(model.text)} of hipster-core` : model.queens ? 'the moves and the score of the boards' : model.puzzle ? 'the moves of the puzzle' : grid ? 'the map and the graph built from it' : 'the graph'}, the start, the goal${def.usesHeuristic ? ', the heuristic' : ''}) and \`solve()\`, which runs ${def.name}.`);
  if (expected) {
    const checks = expected.found
      ? `checks that \`solve()\` finds a path from the start to the goal${def.optimal ? ' with the cost found in the designer' : ''}`
      : 'checks that `solve()` finds no path, as in the designer';
    o.push(`- \`src/test/java/${dir}/${options.className}Test.java\`: ${checks}.`);
  }
  o.push('- `pom.xml`: the dependencies (hipster-core, JUnit 5) and the plugins.', '');
  o.push(
    '## Next steps',
    '',
    model.text
      ? `- Change the problem in the class, or try another algorithm: they all take the same \`SearchProblem\`.`
      : model.queens
      ? '- Change `START` or `SEED`, or the score in `conflicts()`.'
      : model.puzzle
      ? '- Change `START` or `GOAL`, or the heuristic in `distance()`.'
      : `- Change the problem in \`${grid ? 'MAP' : 'graph()'}\`, or build your own \`SearchProblem\` with \`ProblemBuilder\` for states that aren't in a graph.`,
    '- [Which algorithm should I use?](https://gahrae.github.io/hipster/algorithm-guide.html)',
    '',
  );
  return o.join('\n');
}

/** Files of a Maven project with the problem and, after a complete run, its test. */
export function generateProject(model: GraphModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions,
                                expected?: ExpectedResult, links?: ProjectLinks): GeneratedFile[] {
  const dir = options.packageName.replace(/\./g, '/');
  const files: GeneratedFile[] = [
    { path: 'pom.xml', content: generatePom(options) },
    { path: `src/main/java/${dir}/${options.className}.java`, content: generateMain(model, def, params, options) },
  ];
  if (expected) {
    files.push({ path: `src/test/java/${dir}/${options.className}Test.java`, content: generateTest(def, options, expected, model.puzzle !== undefined, model.text) });
  }
  files.push({ path: 'README.md', content: generateReadme(model, def, options, expected, links) });
  return files;
}

const PUZZLE_NODE = 'WeightedNode<Void, String, Double>';

const PUZZLE_HEURISTICS = {
  misplaced: 'Number of tiles out of place (the blank isn\'t counted)',
  manhattan: 'Sum of the distances of the tiles to their place in the other board (the blank isn\'t counted)',
};

/**
 * Sliding puzzle: the states are boards like "123/4_6/758" and the successors are computed by
 * moves(), the same code as PuzzleBoards.java in the designer runtime.
 */
function generatePuzzleMain(p: PuzzleModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  const { packageName, className } = options;
  const heuristic = def.usesHeuristic ? p.heuristic : 'none';
  const imports = new Set([
    'es.usc.citius.hipster.algorithm.Hipster',
    'es.usc.citius.hipster.model.impl.WeightedNode',
    'java.util.ArrayList',
    'java.util.List',
  ]);
  const o: string[] = [];
  o.push(`    /** Boards are written row by row, rows separated by '/', with '_' for the blank. */`);
  o.push(`    public static final String START = ${str(p.start)};`);
  o.push(`    public static final String GOAL = ${str(p.goal)};`);
  o.push(`    public static final int SIZE = ${p.size};`);
  o.push('');
  o.push('    private static final int[][] DIRECTIONS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};');
  o.push('');
  o.push('    /** Boards reached in one move: the blank moves up, down, left or right (the tile there slides into it). */');
  o.push('    public static List<String> moves(String board) {');
  o.push('        char[] cells = board.replace("/", "").toCharArray();');
  o.push("        int blank = new String(cells).indexOf('_');");
  o.push('        List<String> result = new ArrayList<>();');
  o.push('        for (int[] d : DIRECTIONS) {');
  o.push('            int row = blank / SIZE + d[0];');
  o.push('            int col = blank % SIZE + d[1];');
  o.push('            if (row < 0 || col < 0 || row >= SIZE || col >= SIZE) continue;');
  o.push('            char[] next = cells.clone();');
  o.push('            next[blank] = next[row * SIZE + col];');
  o.push("            next[row * SIZE + col] = '_';");
  o.push('            StringBuilder sb = new StringBuilder();');
  o.push('            for (int i = 0; i < next.length; i++) {');
  o.push("                if (i > 0 && i % SIZE == 0) sb.append('/');");
  o.push('                sb.append(next[i]);');
  o.push('            }');
  o.push('            result.add(sb.toString());');
  o.push('        }');
  o.push('        return result;');
  o.push('    }');
  o.push('');
  if (heuristic !== 'none') {
    o.push(`    /** ${PUZZLE_HEURISTICS[heuristic]}: never more than the number of moves left. */`);
    o.push('    public static double distance(String a, String b) {');
    o.push('        String x = a.replace("/", "");');
    o.push('        String y = b.replace("/", "");');
    o.push('        double d = 0;');
    o.push('        for (int i = 0; i < x.length(); i++) {');
    o.push("            if (x.charAt(i) == '_') continue;");
    o.push('            int j = y.indexOf(x.charAt(i));');
    o.push(heuristic === 'misplaced'
      ? '            if (i != j) d++;'
      : '            d += Math.abs(i / SIZE - j / SIZE) + Math.abs(i % SIZE - j % SIZE);');
    o.push('        }');
    o.push('        return d;');
    o.push('    }');
    o.push('');
  }
  const h = heuristic !== 'none' && !def.pairHeuristic ? 'state -> distance(state, GOAL)' : 'state -> 0d';
  if (def.components) {
    imports.add('es.usc.citius.hipster.model.Transition');
    imports.add('es.usc.citius.hipster.model.function.TransitionFunction');
    imports.add('es.usc.citius.hipster.model.function.impl.BinaryOperation');
    imports.add('es.usc.citius.hipster.model.function.impl.ScalarOperation');
    imports.add('es.usc.citius.hipster.model.problem.SearchComponents');
    o.push('    /** Every move costs 1. Moves can be undone, so the predecessors of a board are its successors. */');
    o.push('    public static SearchComponents<Void, String, Double> components() {');
    o.push('        TransitionFunction<Void, String> transitions = state -> {');
    o.push('            List<Transition<Void, String>> result = new ArrayList<>();');
    o.push('            for (String next : moves(state)) result.add(Transition.create(state, next));');
    o.push('            return result;');
    o.push('        };');
    o.push(`        return new SearchComponents<>(START, GOAL, transition -> 1d, ${h}, transitions, transitions,`);
    o.push('                BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());');
  } else {
    imports.add('es.usc.citius.hipster.model.function.impl.StateTransitionFunction');
    imports.add('es.usc.citius.hipster.model.problem.ProblemBuilder');
    imports.add('es.usc.citius.hipster.model.problem.SearchProblem');
    o.push('    /** Every move costs 1. */');
    o.push(`    public static SearchProblem<Void, String, ${PUZZLE_NODE}> problem() {`);
    o.push('        return ProblemBuilder.create()');
    o.push('                .initialState(START)');
    o.push('                .defineProblemWithoutActions()');
    o.push('                .useTransitionFunction(new StateTransitionFunction<String>() {');
    o.push('                    @Override');
    o.push('                    public Iterable<String> successorsOf(String board) {');
    o.push('                        return moves(board);');
    o.push('                    }');
    o.push('                })');
    o.push('                .useCostFunction(transition -> 1d)');
    if (heuristic !== 'none') o.push(`                .useHeuristicFunction(${h})`);
    o.push('                .build();');
  }
  o.push('    }');
  o.push('');
  const input = def.components ? 'components()' : 'problem()';
  let args = paramArgs(def, params);
  if (def.pairHeuristic) {
    args = heuristic !== 'none' ? ', (from, to) -> distance(from, to)' : ', null';
  }
  if (def.id === 'dfbnb') args = `, GOAL, ${cleanParams(def, params).prune}`;
  const create = `Hipster.${def.factory}(${input}${args})`;
  o.push('    /**');
  o.push(`     * Solves the puzzle from START to GOAL with ${def.name}${describeParams(def, params)}.`);
  o.push('     *');
  o.push("     * @return the goal node (call path() for the moves), or null if the goal can't be reached");
  o.push('     */');
  const nodeT = def.id === 'adstar' ? ADSTAR_PUZZLE_NODE : PUZZLE_NODE;
  o.push(`    public static ${nodeT} solve() {`);
  if (def.id === 'adstar') {
    adStarSolve(def, params, create, 'Void', ADSTAR_PUZZLE_NODE, imports, o);
  } else if (def.id === 'dfbnb') {
    o.push('        // Iterates over better and better solutions until none is left: solve() returns the last (the best)');
    o.push(`        return ${create}.solve();`);
  } else if (def.id === 'ksp') {
    imports.add('java.util.Iterator');
    o.push('        // The paths come cheapest first: take the first one (call next() again for the alternatives)');
    o.push(`        Iterator<${PUZZLE_NODE}> it = ${create}.iterator();`);
    o.push('        return it.hasNext() ? it.next() : null;');
  } else if (def.run === 'exhaust') {
    imports.add('java.util.Iterator');
    o.push(def.id === 'arastar'
      ? '        // ARA* returns the goal node once per search, each time with a cheaper path: keep the last one'
      : '        // The cost found by Bellman-Ford is only optimal when its iterator ends: keep the last goal node');
    o.push(`        ${PUZZLE_NODE} best = null;`);
    o.push(`        Iterator<${PUZZLE_NODE}> it = ${create}.iterator();`);
    o.push('        while (it.hasNext()) {');
    o.push(`            ${PUZZLE_NODE} node = it.next();`);
    o.push('            if (GOAL.equals(node.state())) best = node;');
    o.push('        }');
    o.push('        return best;');
  } else {
    o.push('        // search() returns the last node visited when the goal is not found');
    o.push(`        ${PUZZLE_NODE} node = ${create}.search(GOAL).getGoalNode();`);
    o.push('        return node != null && GOAL.equals(node.state()) ? node : null;');
  }
  o.push('    }');
  o.push('');
  o.push('    /** Boards of the path to a node, from the start. */');
  o.push(`    public static List<String> statePath(${nodeT} node) {`);
  o.push('        List<String> states = new ArrayList<>();');
  o.push(`        for (${nodeT} n : node.path()) {`);
  o.push('            states.add(n.state());');
  o.push('        }');
  o.push('        return states;');
  o.push('    }');
  o.push('');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${nodeT} goal = solve();`);
  o.push('        if (goal == null) {');
  o.push('            System.out.println("No solution from " + START + " to " + GOAL);');
  o.push('            return;');
  o.push('        }');
  o.push('        List<String> path = statePath(goal);');
  o.push('        System.out.println((path.size() - 1) + " moves:");');
  o.push('        for (String board : path) {');
  o.push('            System.out.println(board.replace("/", "\\n").replace(\'_\', \' \') + "\\n");');
  o.push('        }');
  o.push('    }');

  const header = [
    `package ${packageName};`,
    '',
    ...[...imports].filter((i) => !i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    ...[...imports].filter((i) => i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    '/**',
    ` * ${def.name} solves the ${p.size * p.size - 1}-puzzle from START to GOAL.`,
    ' * Generated by the Hipster problem designer.',
    ' */',
    `public class ${className} {`,
    '',
  ];
  return [...header, ...o, '}', ''].join('\n');
}

const QUEENS_NODE = 'WeightedNode<Void, String, Double>';

/**
 * N-Queens with local search: the boards are strings like "1,3,0,2" (the column of each row's
 * queen), as in QueensBoards.java, and the score is the estimation of the nodes (the cost is 0).
 * The random numbers come from java.util.Random with the seed, like in the designer.
 */
function generateQueensMain(q: QueensModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  const { packageName, className } = options;
  const p = cleanParams(def, params);
  const imports = new Set([
    'es.usc.citius.hipster.algorithm.Hipster',
    'es.usc.citius.hipster.model.function.impl.StateTransitionFunction',
    'es.usc.citius.hipster.model.impl.WeightedNode',
    'es.usc.citius.hipster.model.problem.ProblemBuilder',
    'es.usc.citius.hipster.model.problem.SearchProblem',
    'java.util.ArrayList',
    'java.util.Iterator',
    'java.util.List',
  ]);
  const o: string[] = [];
  o.push('    /** Column of the queen of each row, from 0. */');
  o.push(`    public static final String START = ${str(q.start.join(','))};`);
  o.push(`    public static final int SIZE = ${q.size};`);
  if (def.random) {
    imports.add('java.util.Random');
    o.push('    /** Seed of the random numbers: the same seed gives the same run. */');
    o.push(`    public static final long SEED = ${q.seed}L;`);
  }
  o.push('');
  o.push('    static int[] parse(String board) {');
  o.push('        String[] parts = board.split(",");');
  o.push('        int[] queens = new int[parts.length];');
  o.push('        for (int i = 0; i < parts.length; i++) queens[i] = Integer.parseInt(parts[i]);');
  o.push('        return queens;');
  o.push('    }');
  o.push('');
  o.push('    static String format(int[] queens) {');
  o.push('        StringBuilder sb = new StringBuilder();');
  o.push('        for (int i = 0; i < queens.length; i++) {');
  o.push("            if (i > 0) sb.append(',');");
  o.push('            sb.append(queens[i]);');
  o.push('        }');
  o.push('        return sb.toString();');
  o.push('    }');
  o.push('');
  o.push('    /** Boards where one queen moved to another column of its row. */');
  o.push('    public static List<String> moves(String board) {');
  o.push('        int[] queens = parse(board);');
  o.push('        List<String> result = new ArrayList<>();');
  o.push('        for (int row = 0; row < SIZE; row++) {');
  o.push('            for (int col = 0; col < SIZE; col++) {');
  o.push('                if (col == queens[row]) continue;');
  o.push('                int[] next = queens.clone();');
  o.push('                next[row] = col;');
  o.push('                result.add(format(next));');
  o.push('            }');
  o.push('        }');
  o.push('        return result;');
  o.push('    }');
  o.push('');
  o.push('    /** Score to minimize: pairs of queens in the same column or diagonal. 0 is a solution. */');
  o.push('    public static double conflicts(String board) {');
  o.push('        int[] queens = parse(board);');
  o.push('        int pairs = 0;');
  o.push('        for (int i = 0; i < SIZE; i++) {');
  o.push('            for (int j = i + 1; j < SIZE; j++) {');
  o.push('                if (queens[i] == queens[j] || Math.abs(queens[i] - queens[j]) == j - i) pairs++;');
  o.push('            }');
  o.push('        }');
  o.push('        return pairs;');
  o.push('    }');
  o.push('');
  o.push('    /** Local search: the cost of a move is 0 and the score is the estimation of each board. */');
  o.push(`    public static SearchProblem<Void, String, ${QUEENS_NODE}> problem(String start) {`);
  o.push('        return ProblemBuilder.create()');
  o.push('                .initialState(start)');
  o.push('                .defineProblemWithoutActions()');
  o.push('                .useTransitionFunction(new StateTransitionFunction<String>() {');
  o.push('                    @Override');
  o.push('                    public Iterable<String> successorsOf(String board) {');
  o.push('                        return moves(board);');
  o.push('                    }');
  o.push('                })');
  o.push('                .useCostFunction(transition -> 0d)');
  o.push(`                .useHeuristicFunction(${className}::conflicts)`);
  o.push('                .build();');
  o.push('    }');
  o.push('');
  const body: string[] = [];
  if (def.random) body.push('        Random random = new Random(SEED);');
  let create: string;
  switch (def.id) {
    case 'hillclimbing': create = 'Hipster.createHillClimbing(problem(START), false)'; break;
    case 'enforcedhc': create = 'Hipster.createHillClimbing(problem(START), true)'; break;
    case 'stochastichc': create = 'Hipster.createStochasticHillClimbing(problem(START), random)'; break;
    case 'firstchoicehc': create = 'Hipster.createFirstChoiceHillClimbing(problem(START), random)'; break;
    case 'tabu': create = `Hipster.createTabuSearch(problem(START), ${p.tenure}, ${p.maxIterations})`; break;
    case 'randomrestart':
      imports.add('es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing');
      body.push('        // The first climb starts from START, the others from random boards');
      body.push(`        RandomRestartHillClimbing.ProblemGenerator<Void, String, ${QUEENS_NODE}> generator =`);
      body.push(`                new RandomRestartHillClimbing.ProblemGenerator<Void, String, ${QUEENS_NODE}>() {`);
      body.push('                    private boolean first = true;');
      body.push('');
      body.push('                    @Override');
      body.push(`                    public SearchProblem<Void, String, ${QUEENS_NODE}> generate() {`);
      body.push('                        String board = first ? START : randomBoard(random);');
      body.push('                        first = false;');
      body.push('                        return problem(board);');
      body.push('                    }');
      body.push('                };');
      create = `Hipster.createRandomRestartHillClimbing(generator, ${p.restarts})`;
      break;
    case 'annealing':
      imports.add('es.usc.citius.hipster.algorithm.localsearch.AnnealingSearch');
      body.push('        // Decided with the seeded generator so a run can be repeated: the algorithm accepts a');
      body.push('        // neighbour when the returned value is more than Math.random(), always for 1, never for 0');
      body.push('        AnnealingSearch.AcceptanceProbability acceptance = (oldScore, newScore, temp) -> {');
      body.push('            double p = newScore < oldScore ? 1 : Math.exp((oldScore - newScore) / temp);');
      body.push('            return random.nextDouble() < p ? 1d : 0d;');
      body.push('        };');
      body.push('        // A random neighbour');
      body.push(`        AnnealingSearch.SuccessorFinder<Void, String, ${QUEENS_NODE}> successor = (node, expander) -> {`);
      body.push(`            List<${QUEENS_NODE}> successors = new ArrayList<>();`);
      body.push(`            for (${QUEENS_NODE} s : expander.expand(node)) successors.add(s);`);
      body.push('            return successors.get(random.nextInt(successors.size()));');
      body.push('        };');
      create = `Hipster.createAnnealingSearch(problem(START), ${javaDouble(p.alpha as number)}, ${javaDouble(p.minTemp as number)}, acceptance, successor)`;
      break;
    default: throw new Error(`${def.id} is not a local search`);
  }
  if (def.id === 'randomrestart') {
    o.push('    static String randomBoard(Random random) {');
    o.push('        int[] queens = new int[SIZE];');
    o.push('        for (int i = 0; i < SIZE; i++) queens[i] = random.nextInt(SIZE);');
    o.push('        return format(queens);');
    o.push('    }');
    o.push('');
  }
  o.push('    /**');
  o.push(`     * Runs ${def.name}${describeParams(def, params)} until a board has no conflicts or the`);
  o.push('     * algorithm stops.');
  o.push('     *');
  o.push('     * @return the node of the best board found (the first one with the lowest score)');
  o.push('     */');
  o.push(`    public static ${QUEENS_NODE} solve() {`);
  o.push(...body);
  o.push(`        Iterator<${QUEENS_NODE}> it = ${create}.iterator();`);
  o.push(`        ${QUEENS_NODE} best = null;`);
  o.push('        while (it.hasNext()) {');
  o.push(`            ${QUEENS_NODE} node = it.next();`);
  o.push('            if (best == null || node.getEstimation() < best.getEstimation()) best = node;');
  o.push('            if (node.getEstimation() == 0) break;');
  o.push('        }');
  o.push('        return best;');
  o.push('    }');
  o.push('');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${QUEENS_NODE} best = solve();`);
  o.push('        int[] queens = parse(best.state());');
  o.push('        for (int row = 0; row < SIZE; row++) {');
  o.push('            StringBuilder line = new StringBuilder();');
  o.push('            for (int col = 0; col < SIZE; col++) line.append(queens[row] == col ? " Q" : " .");');
  o.push('            System.out.println(line);');
  o.push('        }');
  o.push('        System.out.println("Pairs of queens attacking each other: " + conflicts(best.state()));');
  o.push('    }');
  const header = [
    `package ${packageName};`,
    '',
    ...[...imports].filter((i) => !i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    ...[...imports].filter((i) => i.startsWith('java.')).sort().map((i) => `import ${i};`),
    '',
    '/**',
    ` * ${def.name} on the ${q.size}-queens problem: place the queens so that none attacks another.`,
    ' * Generated by the Hipster problem designer.',
    ' */',
    `public class ${className} {`,
    '',
  ];
  return [...header, ...o, '}', ''].join('\n');
}

function generateQueensTest(def: AlgorithmDef, options: CodeOptions, expected: ExpectedResult): string {
  const { packageName, className } = options;
  return [
    `package ${packageName};`,
    '',
    'import es.usc.citius.hipster.model.impl.WeightedNode;',
    'import org.junit.jupiter.api.Test;',
    '',
    'import static org.junit.jupiter.api.Assertions.assertEquals;',
    '',
    '/**',
    ` * Checks the result of ${def.name} seen in the Hipster problem designer: the best board was`,
    ` * ${expected.board}, with ${expected.score} pairs of queens attacking each other.`,
    def.random ? ' * The designer uses the same random numbers as java.util.Random with the same seed.' : ' * The algorithm makes no random choices, so it ends on the same board.',
    ' */',
    `class ${className}Test {`,
    '',
    '    @Test',
    '    void reachesTheSameBoard() {',
    `        ${QUEENS_NODE} best = ${className}.solve();`,
    `        assertEquals(${str(expected.board!)}, best.state());`,
    `        assertEquals(${javaDouble(expected.score ?? 0)}, ${className}.conflicts(best.state()));`,
    '    }',
    '}',
    '',
  ].join('\n');
}

/**
 * Multiobjective search on a graph whose edges have two costs: the cost type adds them up
 * separately and compares them by dominance, like ParetoCost.java in the designer runtime.
 */
function generateMultiMain(model: GraphModel, names: [string, string], options: CodeOptions): string {
  const { packageName, className } = options;
  const [a, b] = names;
  const node = 'WeightedNode<Cost, String, Cost>';
  const o: string[] = [];
  o.push(`    public static final String START = ${str(model.start!)};`);
  o.push(`    public static final String GOAL = ${str(model.goal!)};`);
  o.push('');
  o.push(`    /** The two costs of an edge or a path: ${a} and ${b}. */`);
  o.push('    public static final class Cost implements Comparable<Cost> {');
  o.push(`        public final double ${a};`);
  o.push(`        public final double ${b};`);
  o.push('');
  o.push(`        public Cost(double ${a}, double ${b}) {`);
  o.push(`            this.${a} = ${a};`);
  o.push(`            this.${b} = ${b};`);
  o.push('        }');
  o.push('');
  o.push('        /** No worse in both costs, and better in one. */');
  o.push('        public boolean dominates(Cost o) {');
  o.push(`            return ${a} <= o.${a} && ${b} <= o.${b} && (${a} < o.${a} || ${b} < o.${b});`);
  o.push('        }');
  o.push('');
  o.push('        /** Multiobjective LS compares costs by dominance: less when this one dominates, 0 when neither does. */');
  o.push('        @Override');
  o.push('        public int compareTo(Cost o) {');
  o.push('            if (dominates(o)) return -1;');
  o.push('            if (o.dominates(this)) return 1;');
  o.push('            return 0;');
  o.push('        }');
  o.push('');
  o.push('        @Override');
  o.push('        public boolean equals(Object o) {');
  o.push(`            return o instanceof Cost && ((Cost) o).${a} == ${a} && ((Cost) o).${b} == ${b};`);
  o.push('        }');
  o.push('');
  o.push('        @Override');
  o.push('        public int hashCode() {');
  o.push(`            return Double.hashCode(${a}) * 31 + Double.hashCode(${b});`);
  o.push('        }');
  o.push('');
  o.push('        @Override');
  o.push('        public String toString() {');
  o.push(`            return "${a} " + ${a} + ", ${b} " + ${b};`);
  o.push('        }');
  o.push('    }');
  o.push('');
  o.push('    /** How costs add up along a path: each one separately, from (0, 0). */');
  o.push('    public static final BinaryOperation<Cost> COSTS = new BinaryOperation<>(');
  o.push(`            (x, y) -> new Cost(x.${a} + y.${a}, x.${b} + y.${b}),`);
  o.push('            new Cost(0, 0), new Cost(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY));');
  o.push('');
  o.push(`    /** The ${model.directed ? 'directed' : 'undirected'} graph: ${model.nodes.length} states and ${model.edges.length} edges, each with its ${a} and ${b}. */`);
  o.push('    public static HipsterGraph<String, Cost> graph() {');
  o.push('        return GraphBuilder.<String, Cost>create()');
  for (const e of model.edges) {
    o.push(`                .connect(${str(e.from)}).to(${str(e.to)}).withEdge(new Cost(${javaDouble(e.weight)}, ${javaDouble(e.weight2 ?? 1)}))`);
  }
  o.push(`                .create${model.directed ? 'Directed' : 'Undirected'}Graph();`);
  o.push('    }');
  o.push('');
  o.push(`    public static SearchProblem<Cost, String, ${node}> problem() {`);
  o.push('        return GraphSearchProblem.startingFrom(START).in(graph()).useGenericCosts(COSTS).build();');
  o.push('    }');
  o.push('');
  o.push('    /**');
  o.push(`     * The paths from START to GOAL that no other path beats on both ${a} and ${b} (the Pareto`);
  o.push('     * front), found with Multiobjective LS. Empty if the goal can\'t be reached.');
  o.push('     */');
  o.push(`    public static Collection<${node}> solve() {`);
  o.push('        return Hipster.createMultiobjectiveLS(problem()).search(GOAL).getGoalNodes();');
  o.push('    }');
  o.push('');
  o.push(`    /** States of the path to a node, from the start. */`);
  o.push(`    public static List<String> statePath(${node} node) {`);
  o.push('        List<String> states = new ArrayList<>();');
  o.push(`        for (${node} n : node.path()) {`);
  o.push('            states.add(n.state());');
  o.push('        }');
  o.push('        return states;');
  o.push('    }');
  o.push('');
  o.push('    public static void main(String[] args) {');
  o.push(`        for (${node} goal : solve()) {`);
  o.push('            System.out.println(statePath(goal) + ": " + goal.getCost());');
  o.push('        }');
  o.push('    }');
  const header = [
    `package ${packageName};`,
    '',
    'import es.usc.citius.hipster.algorithm.Hipster;',
    'import es.usc.citius.hipster.graph.GraphBuilder;',
    'import es.usc.citius.hipster.graph.GraphSearchProblem;',
    'import es.usc.citius.hipster.graph.HipsterGraph;',
    'import es.usc.citius.hipster.model.function.impl.BinaryOperation;',
    'import es.usc.citius.hipster.model.impl.WeightedNode;',
    'import es.usc.citius.hipster.model.problem.SearchProblem;',
    '',
    'import java.util.ArrayList;',
    'import java.util.Collection;',
    'import java.util.List;',
    '',
    '/**',
    ` * Multiobjective LS from ${model.start} to ${model.goal} in a ${model.directed ? 'directed' : 'undirected'} graph with two costs: ${a} and ${b}.`,
    ' * Generated by the Hipster problem designer.',
    ' */',
    `public class ${className} {`,
    '',
  ];
  return [...header, ...o, '}', ''].join('\n');
}

function generateMultiTest(options: CodeOptions, expected: ExpectedResult): string {
  const { packageName, className } = options;
  const front = expected.front ?? [];
  const node = `WeightedNode<${className}.Cost, String, ${className}.Cost>`;
  return [
    `package ${packageName};`,
    '',
    'import es.usc.citius.hipster.model.impl.WeightedNode;',
    'import org.junit.jupiter.api.Test;',
    '',
    'import java.util.ArrayList;',
    'import java.util.Comparator;',
    'import java.util.List;',
    '',
    'import static org.junit.jupiter.api.Assertions.assertEquals;',
    '',
    '/**',
    ` * Checks the Pareto front seen in the Hipster problem designer: ${front.length} ${front.length === 1 ? 'route' : 'routes'}.`,
    ' */',
    `class ${className}Test {`,
    '',
    '    /** The two costs of each route, sorted by the first cost, then the second. */',
    '    private static final double[][] FRONT = {',
    ...front.map(([x, y], i) => `            {${javaDouble(x)}, ${javaDouble(y)}}${i < front.length - 1 ? ',' : ''}`),
    '    };',
    '',
    '    @Test',
    '    void findsTheSameRoutes() {',
    `        List<double[]> found = new ArrayList<>();`,
    `        for (${node} goal : ${className}.solve()) {`,
    `            ${className}.Cost c = goal.getCost();`,
    `            found.add(new double[]{c.${expectedNames(expected)[0]}, c.${expectedNames(expected)[1]}});`,
    '        }',
    '        found.sort(Comparator.<double[]>comparingDouble(c -> c[0]).thenComparingDouble(c -> c[1]));',
    '        assertEquals(FRONT.length, found.size(), "Number of routes");',
    '        for (int i = 0; i < FRONT.length; i++) {',
    '            assertEquals(FRONT[i][0], found.get(i)[0], 1e-6);',
    '            assertEquals(FRONT[i][1], found.get(i)[1], 1e-6);',
    '        }',
    '    }',
    '}',
    '',
  ].join('\n');
}

function expectedNames(expected: ExpectedResult): [string, string] {
  return expected.objectives ?? ['first', 'second'];
}
