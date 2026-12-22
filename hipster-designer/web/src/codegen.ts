import { type AlgorithmDef, type ParamValues, cleanParams } from './algorithms.ts';
import { distanceScale, heuristicValues } from './heuristic.ts';
import { type GraphModel } from './model.ts';

export interface CodeOptions {
  packageName: string;
  className: string;
}

/** Result of the run in the browser, checked by the generated test. */
export interface ExpectedResult {
  found: boolean;
  path?: string[];
  cost?: number;
}

export interface GeneratedFile {
  path: string;
  content: string;
}

export const HIPSTER_VERSION = '1.0.2-SNAPSHOT';
const JUNIT_VERSION = '5.11.4';
const NODE = 'WeightedNode<Double, String, Double>';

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

function str(value: string): string {
  return JSON.stringify(value);
}

function paramArgs(def: AlgorithmDef, params: ParamValues): string {
  const p = cleanParams(def, params);
  switch (def.id) {
    case 'dls': return `, ${p.depth}`;
    case 'iddfs': return `, ${p.maxDepth}, ${p.prune}`;
    case 'wastar': return `, ${javaDouble(p.weight as number)}`;
    case 'beam': return `, ${p.width}`;
    case 'idastar': return `, ${p.prune}`;
    case 'smastar': return `, ${p.memory}`;
    case 'arastar': return `, ${javaDouble(p.epsilon as number)}, ${javaDouble(p.decrement as number)}`;
    default: return '';
  }
}

function describeParams(def: AlgorithmDef, params: ParamValues): string {
  const p = cleanParams(def, params);
  const parts = def.params.map((d) => `${d.label.toLowerCase()} ${p[d.name]}`);
  return parts.length ? ` (${parts.join(', ')})` : '';
}

export function generateMain(model: GraphModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions): string {
  const { packageName, className } = options;
  const heuristic = def.usesHeuristic && !def.pairHeuristic ? heuristicValues(model) : {};
  const useHeuristic = def.usesHeuristic && !def.pairHeuristic && model.heuristic !== 'none';
  const scale = def.pairHeuristic && model.heuristic === 'distance' ? distanceScale(model) : 0;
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
  const create = `Hipster.${def.factory}(${input}${args})`;
  o.push('    /**');
  o.push(`     * Searches a path from START to GOAL with ${def.name}${describeParams(def, params)}.`);
  o.push('     *');
  o.push('     * @return the goal node (call path() for the path), or null if the goal can\'t be reached');
  o.push('     */');
  o.push(`    public static ${NODE} solve() {`);
  if (def.run === 'exhaust') {
    imports.add('java.util.Iterator');
    o.push(def.id === 'arastar'
      ? '        // ARA* returns the goal node once per search, each time with a cheaper path: keep the last one'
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
  o.push(`    public static List<String> statePath(${NODE} node) {`);
  o.push('        List<String> states = new ArrayList<>();');
  o.push(`        for (${NODE} n : node.path()) {`);
  o.push('            states.add(n.state());');
  o.push('        }');
  o.push('        return states;');
  o.push('    }');
  o.push('');
  o.push('    public static void main(String[] args) {');
  o.push(`        ${NODE} goal = solve();`);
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
    ` * ${def.name} from ${model.start} to ${model.goal} in a ${graphType} graph.`,
    ' * Generated by the Hipster problem designer.',
    ' */',
    `public class ${className} {`,
    '',
  ];
  return [...header, ...o, '}', ''].join('\n');
}

export function generateTest(def: AlgorithmDef, options: CodeOptions, expected: ExpectedResult): string {
  const { packageName, className } = options;
  const o = [
    `package ${packageName};`,
    '',
    'import es.usc.citius.hipster.model.impl.WeightedNode;',
    'import org.junit.jupiter.api.Test;',
    '',
  ];
  if (expected.found) {
    o.push('import java.util.Arrays;', '');
    o.push('import static org.junit.jupiter.api.Assertions.assertEquals;');
    o.push('import static org.junit.jupiter.api.Assertions.assertNotNull;');
  } else {
    o.push('import static org.junit.jupiter.api.Assertions.assertNull;');
  }
  o.push('', '/**', ` * Checks that ${def.name} finds the result seen in the Hipster problem designer.`, ' */');
  o.push(`class ${className}Test {`, '');
  o.push('    @Test');
  if (expected.found) {
    const cost = expected.cost ?? 0;
    o.push('    void findsThePathFoundInTheDesigner() {');
    o.push(`        ${NODE} goal = ${className}.solve();`);
    o.push('        assertNotNull(goal, "No path found");');
    o.push(`        assertEquals(Arrays.asList(${(expected.path ?? []).map(str).join(', ')}),`);
    o.push(`                ${className}.statePath(goal));`);
    o.push(`        assertEquals(${javaDouble(cost)}, goal.getCost(), 1e-6);`);
  } else {
    o.push('    void findsNoPath() {');
    o.push(`        assertNull(${className}.solve());`);
  }
  o.push('    }', '}', '');
  return o.join('\n');
}

export function generatePom(options: CodeOptions): string {
  const artifact = options.className.replace(/([a-z0-9])([A-Z])/g, '$1-$2').toLowerCase();
  return `<?xml version="1.0" encoding="UTF-8"?>
<!--
  Generated by the Hipster problem designer.

  hipster-core ${HIPSTER_VERSION} is not on Maven Central: install it first from a clone of
  https://github.com/gahrae/hipster with "mvn install". Then run "mvn test" here.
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

    <dependencies>
        <dependency>
            <groupId>es.usc.citius.hipster</groupId>
            <artifactId>hipster-core</artifactId>
            <version>${HIPSTER_VERSION}</version>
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
        </plugins>
    </build>
</project>
`;
}

/** Files of a Maven project with the problem and, after a complete run, its test. */
export function generateProject(model: GraphModel, def: AlgorithmDef, params: ParamValues, options: CodeOptions,
                                expected?: ExpectedResult): GeneratedFile[] {
  const dir = options.packageName.replace(/\./g, '/');
  const files: GeneratedFile[] = [
    { path: 'pom.xml', content: generatePom(options) },
    { path: `src/main/java/${dir}/${options.className}.java`, content: generateMain(model, def, params, options) },
  ];
  if (expected) {
    files.push({ path: `src/test/java/${dir}/${options.className}Test.java`, content: generateTest(def, options, expected) });
  }
  return files;
}
