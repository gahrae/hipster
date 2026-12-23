import { type AlgorithmDef, type ParamValues, cleanParams } from './algorithms.ts';
import { type CodeOptions, type ExpectedResult, describeParams, javaDouble, paramArgs, str } from './codegen.ts';
import { formatNumber } from './notation.ts';
import { KINDS, type TextProblem, admissibleHeuristic, hasHeuristic, option, parseAgents, parseCities, runtimeBody } from './textproblem.ts';

/**
 * Java code of the problems written as text: the problem is read by the class of hipster-core that the designer
 * runs (StateMachine, StripsProblem, Sokoban, Sudoku, TravellingSalesman, SequenceAlignment, AgentGrid), so the
 * generated code and the page search the same states in the same order.
 */

/** What the problem is, for the README and the comments. */
export function textDescription(p: TextProblem): string {
  switch (p.kind) {
    case 'machine': return 'a state machine problem (StateMachine)';
    case 'planning': return 'a STRIPS planning problem (StripsProblem)';
    case 'sokoban': return 'a Sokoban level';
    case 'sudoku': return 'a Sudoku';
    case 'tsp': return `a travelling salesman problem of ${parseCities(runtimeBody(p)).length} cities${option(p, 'formulation') === 'tour' ? ' (local search)' : ''}`;
    case 'alignment': return 'the alignment of two sequences';
    case 'mapf': return `a multi-agent path finding problem with ${parseAgents(runtimeBody(p)).starts.length} agents`;
  }
}

interface Shape {
  imports: string[];
  /** Fields and methods that build the problem. */
  members: string[];
  /** Statements that declare the problem object used by the others. */
  setup: string[];
  action: string;
  state: string;
  /** SearchProblem expression. */
  problem: string;
  /** Goal test: an expression of type Predicate<N>. */
  goal: string;
  /** Java boolean expression of a state "s" that is a goal. */
  isGoal: string;
}

function textLines(text: string): string[] {
  const lines = text.split('\n');
  return lines.map((l, i) => `            ${str(l)}${i < lines.length - 1 ? ',' : ''}`);
}

function textConstant(name: string, doc: string, text: string): string[] {
  return [`    /** ${doc} */`, `    public static final String ${name} = String.join("\\n",`, ...textLines(text).map((l, i, a) => i === a.length - 1 ? l + ');' : l), ''];
}

function shape(p: TextProblem, def: AlgorithmDef): Shape {
  const useH = def.usesHeuristic && hasHeuristic(p);
  const body = runtimeBody(p);
  const N = (a: string, s: string) => `WeightedNode<${a}, ${s}, Double>`;
  switch (p.kind) {
    case 'machine': return {
      imports: ['es.usc.citius.hipster.util.examples.StateMachine'],
      members: [...textConstant('PROBLEM', 'The problem, in the notation of StateMachine.', body),
        '    public static StateMachine machine() {', '        return StateMachine.parse(PROBLEM);', '    }', ''],
      setup: ['        StateMachine machine = machine();'],
      action: 'StateMachine.Move', state: 'StateMachine.State',
      problem: `machine.searchProblem(${useH})`,
      goal: `machine.<${N('StateMachine.Move', 'StateMachine.State')}>goalTest()`,
      isGoal: 'machine.isGoal(s)',
    };
    case 'planning': {
      const h = def.usesHeuristic ? option(p, 'heuristic') : 'none';
      const enumName = { none: 'NONE', goalcount: 'GOAL_COUNT', max: 'MAX', add: 'ADD', ff: 'FF' }[h] ?? 'NONE';
      return {
        imports: ['es.usc.citius.hipster.planning.StripsAction', 'es.usc.citius.hipster.planning.StripsHeuristic',
          'es.usc.citius.hipster.planning.StripsProblem', 'es.usc.citius.hipster.planning.StripsState'],
        members: [...textConstant('PROBLEM', 'The problem, in the text notation of StripsProblem.', body),
          '    public static StripsProblem planning() {', '        return StripsProblem.parse(PROBLEM);', '    }', ''],
        setup: ['        StripsProblem planning = planning();'],
        action: 'StripsAction', state: 'StripsState',
        problem: `planning.searchProblem(StripsHeuristic.${enumName})`,
        goal: `planning.<${N('StripsAction', 'StripsState')}>goalTest()`,
        isGoal: 'planning.isGoal(s)',
      };
    }
    case 'sokoban': return {
      imports: ['es.usc.citius.hipster.util.examples.Sokoban'],
      members: [...textConstant('LEVEL', 'The level: # wall, @ player, $ box, . goal, * box on a goal, + player on a goal.', body),
        '    public static Sokoban sokoban() {', '        return Sokoban.parse(LEVEL);', '    }', ''],
      setup: ['        Sokoban sokoban = sokoban();'],
      action: 'String', state: 'String',
      problem: `sokoban.searchProblem(${useH}, ${option(p, 'deadlocks') === 'true'})`,
      goal: `sokoban.<${N('String', 'String')}>goalTest()`,
      isGoal: 'sokoban.isGoal(s)',
    };
    case 'sudoku': return {
      imports: ['es.usc.citius.hipster.util.examples.Sudoku'],
      members: [...textConstant('BOARD', 'The board, row by row, with . for the empty cells.', body),
        '    public static Sudoku sudoku() {', '        return Sudoku.parse(BOARD);', '    }', ''],
      setup: ['        Sudoku sudoku = sudoku();'],
      action: 'Void', state: 'String',
      problem: `sudoku.searchProblem(${useH}, ${option(p, 'mrv') === 'true'}, ${option(p, 'forward') === 'true'})`,
      goal: `sudoku.<${N('Void', 'String')}>goalTest()`,
      isGoal: 'sudoku.isGoal(s)',
    };
    case 'tsp': {
      const cities = parseCities(body);
      return {
        imports: ['es.usc.citius.hipster.util.examples.TravellingSalesman', 'java.util.Arrays'],
        members: [
          '    /** The cities, and their positions: the distances are straight lines. The tour starts at the first one. */',
          '    public static TravellingSalesman tsp() {',
          `        return new TravellingSalesman(Arrays.asList(${cities.map((c) => str(c.name)).join(', ')}),`,
          `                new double[]{${cities.map((c) => c.x).join(', ')}},`,
          `                new double[]{${cities.map((c) => c.y).join(', ')}});`,
          '    }', ''],
        setup: ['        TravellingSalesman tsp = tsp();'],
        action: 'Void', state: 'String',
        problem: `tsp.pathProblem(${useH})`,
        goal: `tsp.<${N('Void', 'String')}>closedTour()`,
        isGoal: 'tsp.isClosed(s)',
      };
    }
    case 'alignment': {
      const [a, b] = body.split('\n').map((l) => l.trim());
      return {
        imports: ['es.usc.citius.hipster.util.examples.SequenceAlignment'],
        members: [`    public static final String FIRST = ${str(a)};`, `    public static final String SECOND = ${str(b)};`, '',
          `    /** Mismatch cost ${option(p, 'mismatch')}, gap cost ${option(p, 'gap')}. */`,
          '    public static SequenceAlignment alignment() {',
          `        return new SequenceAlignment(FIRST, SECOND, ${javaDouble(Number(option(p, 'mismatch')))}, ${javaDouble(Number(option(p, 'gap')))});`,
          '    }', ''],
        setup: ['        SequenceAlignment alignment = alignment();'],
        action: 'String', state: 'String',
        problem: `alignment.searchProblem(${useH})`,
        goal: 'node -> node.state().equals(alignment.getGoal())',
        isGoal: 's.equals(alignment.getGoal())',
      };
    }
    case 'mapf': return {
      imports: ['es.usc.citius.hipster.algorithm.mapf.JointProblem', 'es.usc.citius.hipster.util.examples.AgentGrid'],
      members: [...textConstant('GRID', 'The grid: . free, # wall, a-h the starts of the agents, A-H their goals.', body),
        '    public static AgentGrid grid() {', '        return AgentGrid.parse(GRID);', '    }', '',
        '    /** The joint problem: a state holds the cells of all the agents. */',
        '    public static JointProblem<String> joint() {',
        '        AgentGrid grid = grid();',
        '        return new JointProblem<>(grid.getStarts(), grid.getGoals(), grid.moveFunction(), grid.moveFunction());',
        '    }', ''],
      setup: ['        JointProblem<String> joint = joint();'],
      action: 'Void', state: 'JointProblem.State<String>',
      problem: `joint.searchProblem(${useH})`,
      goal: `joint.<${N('Void', 'JointProblem.State<String>')}>goalTest()`,
      isGoal: 'joint.isGoal(s)',
    };
  }
}

function header(imports: Set<string>, packageName: string, comment: string[], className: string): string[] {
  return [
    `package ${packageName};`, '',
    ...[...imports].filter((i) => !i.startsWith('java.')).sort().map((i) => `import ${i};`), '',
    ...[...imports].filter((i) => i.startsWith('java.')).sort().map((i) => `import ${i};`), '',
    '/**', ...comment.map((c) => ` * ${c}`), ' * Generated by the Hipster problem designer.', ' */',
    `public class ${className} {`, '',
  ];
}

function nodeType(s: Shape): string {
  return `WeightedNode<${s.action}, ${s.state}, Double>`;
}

export function generateTextMain(p: TextProblem, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  if (p.kind === 'mapf' && def.id === 'cbs') return cbsMain(p, options);
  if (def.local) return tourMain(p, def, params, options);
  const { packageName, className } = options;
  const s = shape(p, def);
  const imports = new Set(['es.usc.citius.hipster.algorithm.Hipster', 'es.usc.citius.hipster.model.impl.WeightedNode', ...s.imports]);
  const NODE = nodeType(s);
  const o: string[] = [...s.members];
  const prune = cleanParams(def, params).prune;
  const create = def.id === 'dfbnb'
    ? `Hipster.createDepthFirstBranchAndBound(${s.problem}, goal, ${prune})`
    : `Hipster.${def.factory}(${s.problem}${paramArgs(def, params)})`;
  o.push('    /**');
  o.push(`     * Searches a goal state with ${def.name}${describeParams(def, params)}.`);
  o.push('     *');
  o.push("     * @return the goal node (call path() for the path), or null if no goal can be reached");
  o.push('     */');
  o.push(`    public static ${NODE} solve() {`);
  o.push(...s.setup);
  if (def.id === 'dfbnb') {
    imports.add('es.usc.citius.hipster.util.Predicate');
    o.push(`        Predicate<${NODE}> goal = ${s.goal};`);
    o.push('        // Iterates over better and better solutions until none is left: solve() returns the last (the best)');
    o.push(`        return ${create}.solve();`);
  } else if (def.run === 'exhaust') {
    imports.add('java.util.Iterator');
    o.push('        // The cost found by Bellman-Ford is only optimal when its iterator ends: keep the last goal node');
    o.push(`        ${NODE} best = null;`);
    o.push(`        Iterator<${NODE}> it = ${create}.iterator();`);
    o.push('        while (it.hasNext()) {');
    o.push(`            ${NODE} node = it.next();`);
    o.push(`            ${s.state} s = node.state();`);
    o.push(`            if (${s.isGoal}) best = node;`);
    o.push('        }');
    o.push('        return best;');
  } else {
    imports.add('es.usc.citius.hipster.algorithm.Algorithm');
    imports.add('es.usc.citius.hipster.util.Predicate');
    o.push(`        Predicate<${NODE}> goal = ${s.goal};`);
    o.push(`        Algorithm<${s.action}, ${s.state}, ${NODE}>.SearchResult result = ${create}.search(goal);`);
    o.push('        return result.isFound() ? result.getGoalNode() : null;');
  }
  o.push('    }', '');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${NODE} goal = solve();`);
  o.push('        if (goal == null) {');
  o.push('            System.out.println("No solution");');
  o.push('            return;');
  o.push('        }');
  o.push(`        for (${NODE} n : goal.path()) {`);
  o.push('            System.out.println((n.action() == null ? "start" : n.action()) + ": " + n.state());');
  o.push('        }');
  o.push('        System.out.println("Cost: " + goal.getCost());');
  o.push('    }');
  return [...header(imports, packageName, [`${def.name} on ${textDescription(p)}.`], className), ...o, '}', ''].join('\n');
}

/** Checks that each step of the path is a step of the problem. */
function stepChecks(p: TextProblem, s: Shape, cls: string): string[] {
  switch (p.kind) {
    case 'machine': return [
      '        StateMachine machine = ' + cls + '.machine();',
      '        for (int i = 1; i < path.size(); i++) {',
      `            ${s.state} from = path.get(i - 1).state();`,
      `            ${s.state} to = path.get(i).state();`,
      '            assertTrue(machine.transitionsFrom(from).stream().anyMatch(t -> t.getState().equals(to)), "No action from " + from + " to " + to);',
      '        }',
      '        assertTrue(machine.isGoal(goal.state()));'];
    case 'planning': return [
      '        StripsProblem planning = ' + cls + '.planning();',
      '        assertTrue(planning.isValidPlan(Algorithm.recoverActionPath(goal)), "The plan is not valid");'];
    case 'sokoban': return [
      '        Sokoban sokoban = ' + cls + '.sokoban();',
      '        for (int i = 1; i < path.size(); i++) {',
      '            String from = path.get(i - 1).state();',
      '            String to = path.get(i).state();',
      '            assertTrue(sokoban.transitionsFrom(from, false).stream().anyMatch(t -> t.getState().equals(to)), "No move from " + from + " to " + to);',
      '        }',
      '        assertTrue(sokoban.isGoal(goal.state()));'];
    case 'sudoku': return [
      '        Sudoku sudoku = ' + cls + '.sudoku();',
      '        String board = goal.state();',
      '        String given = path.get(0).state();',
      '        assertTrue(sudoku.isGoal(board), "The board is not full");',
      '        assertNull(sudoku.conflict(board));',
      '        for (int i = 0; i < given.length(); i++) {',
      "            assertTrue(given.charAt(i) == '.' || given.charAt(i) == board.charAt(i), \"A given cell changed\");",
      '        }'];
    case 'tsp': return [
      '        TravellingSalesman tsp = ' + cls + '.tsp();',
      '        String tour = goal.state();',
      '        assertTrue(tsp.isClosed(tour));',
      '        String open = tour.substring(0, tour.lastIndexOf(\',\'));',
      '        assertEquals(tsp.getCities().size(), new java.util.HashSet<>(java.util.Arrays.asList(open.split(","))).size(), "Every city once");',
      '        assertEquals(tsp.length(open), goal.getCost(), 1e-6);'];
    case 'alignment': return [
      '        java.util.List<String> actions = Algorithm.recoverActionPath(goal);',
      '        String[] aligned = SequenceAlignment.alignment(actions);',
      `        assertEquals(${cls}.FIRST, aligned[0].replace("-", ""));`,
      `        assertEquals(${cls}.SECOND, aligned[1].replace("-", ""));`,
      '        SequenceAlignment alignment = ' + cls + '.alignment();',
      '        double cost = 0;',
      '        for (String a : actions) cost += alignment.cost(a);',
      '        assertEquals(cost, goal.getCost(), 1e-6);'];
    case 'mapf': return [
      '        AgentGrid grid = ' + cls + '.grid();',
      '        JointProblem<String> joint = ' + cls + '.joint();',
      '        for (int i = 1; i < path.size(); i++) {',
      '            java.util.List<String> from = path.get(i - 1).state().getAgents();',
      '            java.util.List<String> to = path.get(i).state().getAgents();',
      '            for (int a = 0; a < from.size(); a++) {',
      '                assertTrue(from.get(a).equals(to.get(a)) || grid.moves(from.get(a)).contains(to.get(a)), "Agent " + a + " jumps");',
      '                for (int b = a + 1; b < from.size(); b++) {',
      '                    assertTrue(!to.get(a).equals(to.get(b)), "Agents " + a + " and " + b + " collide");',
      '                    assertTrue(!(to.get(a).equals(from.get(b)) && to.get(b).equals(from.get(a))), "Agents " + a + " and " + b + " swap");',
      '                }',
      '            }',
      '        }',
      '        assertTrue(joint.isGoal(goal.state()));'];
  }
}

export function generateTextTest(p: TextProblem, def: AlgorithmDef, options: CodeOptions, expected: ExpectedResult): string {
  if (p.kind === 'mapf' && def.id === 'cbs') return cbsTest(options, expected);
  if (def.local) return tourTest(def, options, expected);
  const { packageName, className } = options;
  const s = shape(p, def);
  const NODE = nodeType(s);
  // The cost is checked when the algorithm finds the cheapest solution (with a heuristic that doesn't overestimate);
  // a Sudoku solution always costs the number of empty cells
  const checkCost = p.kind === 'sudoku' || (def.optimal && (!def.usesHeuristic || admissibleHeuristic(p)));
  const imports = new Set(['org.junit.jupiter.api.Test', ...s.imports.filter((i) => !i.startsWith('java.'))]);
  const statics = new Set<string>();
  const o: string[] = [];
  if (expected.found) {
    imports.add('es.usc.citius.hipster.model.impl.WeightedNode');
    imports.add('es.usc.citius.hipster.algorithm.Algorithm');
    imports.add('java.util.List');
    statics.add('assertNotNull').add('assertTrue');
    if (checkCost || p.kind === 'tsp' || p.kind === 'alignment') statics.add('assertEquals');
    if (p.kind === 'sudoku') statics.add('assertNull');
    o.push('    @Test');
    o.push('    void findsAValidSolution() {');
    o.push(`        ${NODE} goal = ${className}.solve();`);
    o.push('        assertNotNull(goal, "No solution found");');
    o.push(`        List<${NODE}> path = goal.path();`);
    o.push(...stepChecks(p, s, className));
    if (checkCost) o.push(`        assertEquals(${javaDouble(expected.cost ?? 0)}, goal.getCost(), 1e-6);`);
    o.push('    }');
  } else {
    statics.add('assertNull');
    o.push('    @Test');
    o.push('    void findsNoSolution() {');
    o.push(`        assertNull(${className}.solve());`);
    o.push('    }');
  }
  return [
    `package ${packageName};`, '',
    ...[...imports].filter((i) => !i.startsWith('java.')).sort().map((i) => `import ${i};`), '',
    ...[...imports].filter((i) => i.startsWith('java.')).sort().map((i) => `import ${i};`), '',
    ...[...statics].sort().map((n) => `import static org.junit.jupiter.api.Assertions.${n};`), '',
    '/**',
    ` * Checks the result of ${def.name} seen in the Hipster problem designer${expected.found ? `: a solution of cost ${formatNumber(expected.cost ?? 0)}` : ': no solution'}.`,
    expected.found ? ` * The test checks that every step is valid and the last state is a goal${checkCost ? ', and the cost' : ''}.` : ' *',
    ' */',
    `class ${className}Test {`, '',
    ...o,
    '}', '',
  ].join('\n');
}

// ------------------------------------------------------------------------------------------------- CBS

function cbsMain(p: TextProblem, options: CodeOptions): string {
  const { packageName, className } = options;
  const imports = new Set(['es.usc.citius.hipster.algorithm.Hipster', 'es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch',
    'es.usc.citius.hipster.util.examples.AgentGrid']);
  const o = [...textConstant('GRID', 'The grid: . free, # wall, a-h the starts of the agents, A-H their goals.', runtimeBody(p)),
    '    public static AgentGrid grid() {', '        return AgentGrid.parse(GRID);', '    }', '',
    '    /**',
    '     * Conflict-Based Search: plans each agent alone, and splits on the first conflict with a constraint for one',
    "     * agent or the other. The result minimises the sum of the agents' costs (the time each takes to its goal).",
    '     *',
    '     * @return the node of the constraint tree with the paths of the agents, or null if there is no solution',
    '     */',
    '    public static ConflictBasedSearch<String>.TreeNode solve() {',
    '        AgentGrid grid = grid();',
    '        return Hipster.createConflictBasedSearch(grid.getStarts(), grid.getGoals(), grid.moveFunction()).solve();',
    '    }', '',
    '    public static void main(String[] args) {',
    '        ConflictBasedSearch<String>.TreeNode solution = solve();',
    '        if (solution == null) {',
    '            System.out.println("No solution");',
    '            return;',
    '        }',
    '        for (int a = 0; a < solution.getPaths().size(); a++) {',
    '            System.out.println("Agent " + (char) (\'a\' + a) + ": " + solution.getPaths().get(a));',
    '        }',
    '        System.out.println("Sum of costs: " + solution.getCost());',
    '    }'];
  return [...header(imports, packageName, [`Conflict-Based Search on ${textDescription(p)}.`], className), ...o, '}', ''].join('\n');
}

function cbsTest(options: CodeOptions, expected: ExpectedResult): string {
  const { packageName, className } = options;
  const o = [`package ${packageName};`, '', 'import es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch;',
    'import es.usc.citius.hipster.util.examples.AgentGrid;', 'import org.junit.jupiter.api.Test;', '', 'import java.util.List;', ''];
  if (!expected.found) {
    return [...o, 'import static org.junit.jupiter.api.Assertions.assertNull;', '', `class ${className}Test {`, '', '    @Test',
      '    void findsNoSolution() {', `        assertNull(${className}.solve());`, '    }', '}', ''].join('\n');
  }
  return [...o,
    'import static org.junit.jupiter.api.Assertions.assertEquals;',
    'import static org.junit.jupiter.api.Assertions.assertNotNull;',
    'import static org.junit.jupiter.api.Assertions.assertTrue;', '',
    '/**',
    ` * Checks the result of Conflict-Based Search seen in the Hipster problem designer: a sum of costs of ${formatNumber(expected.cost ?? 0)}.`,
    ' */',
    `class ${className}Test {`, '',
    '    @Test',
    '    void findsPathsWithoutCollisions() {',
    `        ConflictBasedSearch<String>.TreeNode solution = ${className}.solve();`,
    '        assertNotNull(solution, "No solution found");',
    `        AgentGrid grid = ${className}.grid();`,
    '        List<List<String>> paths = solution.getPaths();',
    '        int makespan = 0;',
    '        for (int a = 0; a < paths.size(); a++) {',
    '            List<String> path = paths.get(a);',
    '            assertEquals(grid.getStarts().get(a), path.get(0));',
    '            assertEquals(grid.getGoals().get(a), path.get(path.size() - 1));',
    '            for (int t = 1; t < path.size(); t++) {',
    '                assertTrue(path.get(t).equals(path.get(t - 1)) || grid.moves(path.get(t - 1)).contains(path.get(t)), "Agent " + a + " jumps");',
    '            }',
    '            makespan = Math.max(makespan, path.size());',
    '        }',
    '        // An agent stays at its goal after its path ends',
    '        for (int t = 0; t < makespan; t++) {',
    '            for (int a = 0; a < paths.size(); a++) {',
    '                for (int b = a + 1; b < paths.size(); b++) {',
    '                    assertTrue(!at(paths.get(a), t).equals(at(paths.get(b), t)), "Agents " + a + " and " + b + " collide at time " + t);',
    '                    assertTrue(t == 0 || !(at(paths.get(a), t).equals(at(paths.get(b), t - 1)) && at(paths.get(b), t).equals(at(paths.get(a), t - 1))),',
    '                            "Agents " + a + " and " + b + " swap at time " + t);',
    '                }',
    '            }',
    '        }',
    `        assertEquals(${javaDouble(expected.cost ?? 0)}, solution.getCost(), 1e-6);`,
    '    }', '',
    '    private static String at(List<String> path, int t) {',
    '        return path.get(Math.min(t, path.size() - 1));',
    '    }',
    '}', ''].join('\n');
}

// ------------------------------------------------------------------------------------------------- TSP local search

const TOUR_NODE = 'WeightedNode<Void, String, Double>';

function tourMain(p: TextProblem, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  const { packageName, className } = options;
  const pr = cleanParams(def, params);
  const s = shape({ ...p, options: { ...p.options, heuristic: 'none' } }, def);
  const imports = new Set(['es.usc.citius.hipster.algorithm.Hipster', 'es.usc.citius.hipster.model.impl.WeightedNode',
    'es.usc.citius.hipster.model.problem.SearchProblem', 'java.util.ArrayList', 'java.util.Iterator', 'java.util.List', ...s.imports]);
  const o: string[] = [...s.members];
  if (def.random) {
    imports.add('java.util.Random');
    o.push('    /** Seed of the random numbers: the same seed gives the same run. */');
    o.push(`    public static final long SEED = ${option(p, 'seed')}L;`, '');
  }
  const body: string[] = ['        TravellingSalesman tsp = tsp();', `        SearchProblem<Void, String, ${TOUR_NODE}> start = tsp.tourProblem(tsp.getInitialTour());`];
  if (def.random) body.push('        Random random = new Random(SEED);');
  let create: string;
  switch (def.id) {
    case 'hillclimbing': create = 'Hipster.createHillClimbing(start, false)'; break;
    case 'enforcedhc': create = 'Hipster.createHillClimbing(start, true)'; break;
    case 'stochastichc': create = 'Hipster.createStochasticHillClimbing(start, random)'; break;
    case 'firstchoicehc': create = 'Hipster.createFirstChoiceHillClimbing(start, random)'; break;
    case 'tabu': create = `Hipster.createTabuSearch(start, ${pr.tenure}, ${pr.maxIterations})`; break;
    case 'randomrestart':
      imports.add('es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing');
      body.push('        // The first climb starts from the cities in order, the others from random tours (same first city)');
      body.push(`        RandomRestartHillClimbing.ProblemGenerator<Void, String, ${TOUR_NODE}> generator =`);
      body.push(`                new RandomRestartHillClimbing.ProblemGenerator<Void, String, ${TOUR_NODE}>() {`);
      body.push('                    private boolean first = true;', '');
      body.push('                    @Override');
      body.push(`                    public SearchProblem<Void, String, ${TOUR_NODE}> generate() {`);
      body.push('                        String tour = first ? tsp.getInitialTour() : randomTour(tsp, random);');
      body.push('                        first = false;');
      body.push('                        return tsp.tourProblem(tour);');
      body.push('                    }');
      body.push('                };');
      create = `Hipster.createRandomRestartHillClimbing(generator, ${pr.restarts})`;
      o.push('    /** A random tour from the first city: Fisher-Yates on the others, with the seeded generator. */');
      o.push('    static String randomTour(TravellingSalesman tsp, Random random) {');
      o.push('        List<String> cities = tsp.getCities();');
      o.push('        List<String> tour = new ArrayList<>(cities.subList(1, cities.size()));');
      o.push('        for (int i = tour.size() - 1; i > 0; i--) {');
      o.push('            int j = random.nextInt(i + 1);');
      o.push('            String t = tour.get(i);');
      o.push('            tour.set(i, tour.get(j));');
      o.push('            tour.set(j, t);');
      o.push('        }');
      o.push('        return cities.get(0) + "," + String.join(",", tour);');
      o.push('    }', '');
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
      body.push(`        AnnealingSearch.SuccessorFinder<Void, String, ${TOUR_NODE}> successor = (node, expander) -> {`);
      body.push(`            List<${TOUR_NODE}> successors = new ArrayList<>();`);
      body.push(`            for (${TOUR_NODE} s : expander.expand(node)) successors.add(s);`);
      body.push('            return successors.get(random.nextInt(successors.size()));');
      body.push('        };');
      create = `Hipster.createAnnealingSearch(start, ${javaDouble(pr.alpha as number)}, ${javaDouble(pr.minTemp as number)}, acceptance, successor)`;
      break;
    default: throw new Error(`${def.id} is not a local search`);
  }
  o.push('    /**');
  o.push(`     * Runs ${def.name}${describeParams(def, params)} on full tours, with 2-opt moves (reverse a part of`);
  o.push('     * the tour). The score of a tour, its estimation, is its length.');
  o.push('     *');
  o.push('     * @return the node of the shortest tour seen (the first one, if several have the same length)');
  o.push('     */');
  o.push(`    public static ${TOUR_NODE} solve() {`);
  o.push(...body);
  o.push(`        Iterator<${TOUR_NODE}> it = ${create}.iterator();`);
  o.push(`        ${TOUR_NODE} best = null;`);
  o.push('        while (it.hasNext()) {');
  o.push(`            ${TOUR_NODE} node = it.next();`);
  o.push('            if (best == null || node.getEstimation() < best.getEstimation()) best = node;');
  o.push('        }');
  o.push('        return best;');
  o.push('    }', '');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${TOUR_NODE} best = solve();`);
  o.push('        System.out.println("Tour: " + best.state() + ", length " + best.getEstimation());');
  o.push('    }');
  return [...header(imports, packageName, [`${def.name} on ${textDescription(p)}.`], className), ...o, '}', ''].join('\n');
}

function tourTest(def: AlgorithmDef, options: CodeOptions, expected: ExpectedResult): string {
  const { packageName, className } = options;
  const tour = expected.path?.[expected.path.length - 1] ?? '';
  return [
    `package ${packageName};`, '',
    'import es.usc.citius.hipster.model.impl.WeightedNode;',
    'import org.junit.jupiter.api.Test;', '',
    'import static org.junit.jupiter.api.Assertions.assertEquals;', '',
    '/**',
    ` * Checks the result of ${def.name} seen in the Hipster problem designer: the shortest tour seen was`,
    ` * ${tour}, of length ${formatNumber(expected.cost ?? 0)}.`,
    def.random ? ' * The designer uses the same random numbers as java.util.Random with the same seed.' : ' * The algorithm makes no random choices, so it ends on the same tour.',
    ' */',
    `class ${className}Test {`, '',
    '    @Test',
    '    void reachesTheSameTour() {',
    `        ${TOUR_NODE} best = ${className}.solve();`,
    `        assertEquals(${str(tour)}, best.state());`,
    `        assertEquals(${javaDouble(expected.cost ?? 0)}, best.getEstimation(), 1e-6);`,
    '    }',
    '}', '',
  ].join('\n');
}

/** The kinds whose class reads the problem, for the README. */
export function textClass(p: TextProblem): string {
  return KINDS[p.kind].javaClass;
}
