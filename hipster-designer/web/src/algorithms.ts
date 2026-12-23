/** Algorithms the designer can run on a graph, with their parameters and requirements. */

export interface ParamDef {
  name: string;
  label: string;
  type: 'int' | 'number' | 'boolean';
  default: number | boolean;
  min?: number;
  step?: number;
  help: string;
}

export interface AlgorithmDef {
  id: string;
  name: string;
  /** Hipster factory method. */
  factory: string;
  group: 'Uninformed' | 'Shortest path' | 'Heuristic' | 'Low memory' | 'Anytime and incremental' | 'Real-time and multi-agent' | 'Local search' | 'Multiobjective';
  /** One-line description. */
  summary: string;
  /** Finds the cheapest path (with non-negative weights and, if it uses one, an admissible heuristic). */
  optimal: boolean;
  usesHeuristic: boolean;
  /** Works with negative weights. */
  negativeWeights: boolean;
  params: ParamDef[];
  /** How the search is run: 'search' stops at the goal, 'exhaust' runs until the iterator ends. */
  run: 'search' | 'exhaust';
  /** Uses SearchComponents instead of a SearchProblem. */
  components: boolean;
  /** For D* Lite: the heuristic estimates the cost between any two states. */
  pairHeuristic?: boolean;
  /** Local search: improves a solution (N-Queens) instead of finding a path. */
  local?: boolean;
  /** Finds the Pareto front of a graph with two costs per edge. */
  multi?: boolean;
  /** Uses the random numbers of the seed. */
  random?: boolean;
  /** Only for one kind of problem written as text (Conflict-Based Search: multi-agent paths). */
  only?: 'mapf';
}

export const ALGORITHMS: AlgorithmDef[] = [
  {
    id: 'bfs', name: 'Breadth-first search', factory: 'createBreadthFirstSearch', group: 'Uninformed',
    summary: 'Expands states level by level. Finds the path with the fewest edges; ignores weights.',
    optimal: false, usesHeuristic: false, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'dfs', name: 'Depth-first search', factory: 'createDepthFirstSearch', group: 'Uninformed',
    summary: 'Follows one branch as deep as possible before backtracking. Uses little memory; the path can be long.',
    optimal: false, usesHeuristic: false, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'dls', name: 'Depth-limited search', factory: 'createDepthLimitedSearch', group: 'Uninformed',
    summary: 'Depth-first search that does not go deeper than a limit.',
    optimal: false, usesHeuristic: false, negativeWeights: true, run: 'search', components: false,
    params: [{ name: 'depth', label: 'Depth limit', type: 'int', default: 5, min: 0, help: 'Maximum number of edges in a path.' }],
  },
  {
    id: 'iddfs', name: 'Iterative deepening DFS', factory: 'createIterativeDeepeningSearch', group: 'Uninformed',
    summary: 'Depth-limited searches with limits 0, 1, 2... Finds the path with the fewest edges using little memory.',
    optimal: false, usesHeuristic: false, negativeWeights: true, run: 'search', components: false,
    params: [
      { name: 'maxDepth', label: 'Maximum depth', type: 'int', default: 50, min: 0, help: 'Depth limit of the last iteration.' },
      { name: 'prune', label: 'Prune revisited states', type: 'boolean', default: true, help: 'Skip states already reached at the same or a lower depth in an iteration. Much faster in graphs with many paths.' },
    ],
  },
  {
    id: 'dijkstra', name: 'Dijkstra', factory: 'createDijkstra', group: 'Shortest path',
    summary: 'Expands the cheapest state first. Finds the cheapest path; ignores the heuristic.',
    optimal: true, usesHeuristic: false, negativeWeights: false, params: [], run: 'search', components: false,
  },
  {
    id: 'bellmanford', name: 'Bellman-Ford', factory: 'createBellmanFord', group: 'Shortest path',
    summary: 'Finds the cheapest path even with negative weights, and detects negative cycles. Slower than Dijkstra.',
    optimal: true, usesHeuristic: false, negativeWeights: true, params: [], run: 'exhaust', components: false,
  },
  {
    id: 'bidirectional', name: 'Bidirectional Dijkstra', factory: 'createBidirectionalSearch', group: 'Shortest path',
    summary: 'Two Dijkstra searches, from the start and from the goal, that meet in the middle.',
    optimal: true, usesHeuristic: false, negativeWeights: false, params: [], run: 'search', components: true,
  },
  {
    id: 'astar', name: 'A*', factory: 'createAStar', group: 'Heuristic',
    summary: 'Expands the state with the lowest cost + estimate first. Optimal with an admissible heuristic.',
    optimal: true, usesHeuristic: true, negativeWeights: false, params: [], run: 'search', components: false,
  },
  {
    id: 'wastar', name: 'Weighted A*', factory: 'createWeightedAStar', group: 'Heuristic',
    summary: 'A* with the estimate multiplied by a weight. Faster; the cost is at most weight x optimal.',
    optimal: false, usesHeuristic: true, negativeWeights: false, run: 'search', components: false,
    params: [{ name: 'weight', label: 'Weight', type: 'number', default: 2, min: 1, step: 0.5, help: 'Factor of the heuristic (1 is A*).' }],
  },
  {
    id: 'gbfs', name: 'Greedy best-first search', factory: 'createGreedyBestFirstSearch', group: 'Heuristic',
    summary: 'Expands the state with the lowest estimate first. Fast, but the path may be expensive.',
    optimal: false, usesHeuristic: true, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'beam', name: 'Beam search', factory: 'createBeamSearch', group: 'Heuristic',
    summary: 'Keeps only the best states of each level. Little memory; may miss the goal.',
    optimal: false, usesHeuristic: true, negativeWeights: false, run: 'search', components: false,
    params: [{ name: 'width', label: 'Beam width', type: 'int', default: 3, min: 1, help: 'States kept per level.' }],
  },
  {
    id: 'idastar', name: 'IDA*', factory: 'createIDAStar', group: 'Low memory',
    summary: 'Depth-first searches with an increasing cost + estimate limit. Optimal with little memory.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'search', components: false,
    params: [{ name: 'prune', label: 'Prune revisited states', type: 'boolean', default: true, help: 'Skip states already reached with a lower or equal cost in an iteration.' }],
  },
  {
    id: 'rbfs', name: 'RBFS', factory: 'createRecursiveBestFirstSearch', group: 'Low memory',
    summary: 'Recursive best-first search: optimal, with memory proportional to the depth. Expands states many times.',
    optimal: true, usesHeuristic: true, negativeWeights: false, params: [], run: 'search', components: false,
  },
  {
    id: 'smastar', name: 'SMA*', factory: 'createSMAStar', group: 'Low memory',
    summary: 'A* with a memory limit: forgets the worst states when memory is full.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'search', components: false,
    params: [{ name: 'memory', label: 'Memory (nodes)', type: 'int', default: 100, min: 1, help: 'Maximum number of nodes kept.' }],
  },
  {
    id: 'fringe', name: 'Fringe search', factory: 'createFringeSearch', group: 'Low memory',
    summary: 'Like IDA*, but keeps the frontier between iterations so states are not expanded again.',
    optimal: true, usesHeuristic: true, negativeWeights: false, params: [], run: 'search', components: false,
  },
  {
    id: 'dfbnb', name: 'Depth-first branch and bound', factory: 'createDepthFirstBranchAndBound', group: 'Low memory',
    summary: 'Depth-first search that keeps the best solution so far and prunes paths whose cost + estimate reaches it. Optimal; finds better and better solutions.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'exhaust', components: false,
    params: [{ name: 'prune', label: 'Prune revisited states', type: 'boolean', default: true, help: 'Skip states already reached with a lower or equal cost. Much faster in graphs; off, it is a pure tree search.' }],
  },
  {
    id: 'arastar', name: 'ARA*', factory: 'createARAStar', group: 'Anytime and incremental',
    summary: 'Finds a quick solution with a high heuristic weight, then improves it until it is optimal.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'exhaust', components: true,
    params: [
      { name: 'epsilon', label: 'Initial epsilon', type: 'number', default: 3, min: 1, step: 0.5, help: 'Weight of the heuristic in the first search.' },
      { name: 'decrement', label: 'Epsilon decrement', type: 'number', default: 0.5, min: 0.1, step: 0.1, help: 'Subtracted from epsilon after each solution.' },
    ],
  },
  {
    id: 'adstar', name: 'AD*', factory: 'createADStar', group: 'Anytime and incremental',
    summary: 'Anytime Dynamic A*: improves its path like ARA* and, like LPA*, repairs it when edge costs change.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'exhaust', components: true,
    params: [
      { name: 'epsilon', label: 'Initial epsilon', type: 'number', default: 3, min: 1, step: 0.5, help: 'Weight of the heuristic in the first search.' },
      { name: 'decrement', label: 'Epsilon decrement', type: 'number', default: 0.5, min: 0.1, step: 0.1, help: 'Subtracted from epsilon after each search, down to 1.' },
    ],
  },
  {
    id: 'lpastar', name: 'LPA*', factory: 'createLPAStar', group: 'Anytime and incremental',
    summary: 'Lifelong Planning A*: replans quickly when edge costs change. The first search is like A*.',
    optimal: true, usesHeuristic: true, negativeWeights: false, params: [], run: 'search', components: true,
  },
  {
    id: 'dstarlite', name: 'D* Lite', factory: 'createDStarLite', group: 'Anytime and incremental',
    summary: 'Searches backwards from the goal and replans as an agent moves. Uses the straight-line heuristic between states.',
    optimal: true, usesHeuristic: true, negativeWeights: false, params: [], run: 'search', components: true,
    pairHeuristic: true,
  },
  {
    id: 'ksp', name: 'K shortest paths (Yen)', factory: 'createKShortestPaths', group: 'Shortest path',
    summary: 'The k cheapest paths without loops, cheapest first: alternative routes.',
    optimal: true, usesHeuristic: true, negativeWeights: false, run: 'exhaust', components: true,
    params: [{ name: 'k', label: 'Paths (k)', type: 'int', default: 3, min: 1, help: 'Number of paths to find.' }],
  },
  {
    id: 'lrtastar', name: 'LRTA*', factory: 'createLRTAStar', group: 'Real-time and multi-agent',
    summary: 'Real-time search: an agent moves to the best neighbour at once, learning better estimates; repeated trials converge to an optimal path.',
    optimal: false, usesHeuristic: true, negativeWeights: false, run: 'exhaust', components: true,
    params: [{ name: 'trials', label: 'Trials', type: 'int', default: 20, min: 1, help: 'Walks from the start to the goal; it stops earlier when a trial learns nothing new.' }],
  },
  {
    id: 'cbs', name: 'Conflict-Based Search', factory: 'createConflictBasedSearch', group: 'Real-time and multi-agent', only: 'mapf',
    summary: 'Multi-agent paths: plans each agent alone, then splits on the first conflict with a constraint for one agent or the other. Optimal (sum of the agents\' costs).',
    optimal: true, usesHeuristic: false, negativeWeights: false, params: [], run: 'search', components: false,
  },
  {
    id: 'hillclimbing', name: 'Hill climbing', factory: 'createHillClimbing', group: 'Local search', local: true,
    summary: 'Moves to the best neighbour while it improves the score; stops at the first local minimum.',
    optimal: false, usesHeuristic: true, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'enforcedhc', name: 'Enforced hill climbing', factory: 'createHillClimbing', group: 'Local search', local: true,
    summary: 'When no neighbour improves, searches breadth-first from the current solution for a better one.',
    optimal: false, usesHeuristic: true, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'stochastichc', name: 'Stochastic hill climbing', factory: 'createStochasticHillClimbing', group: 'Local search', local: true, random: true,
    summary: 'Moves to a random neighbour among the ones that improve the score; stops at a local minimum.',
    optimal: false, usesHeuristic: true, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'firstchoicehc', name: 'First-choice hill climbing', factory: 'createFirstChoiceHillClimbing', group: 'Local search', local: true, random: true,
    summary: 'Checks the neighbours in random order and moves to the first better one. Fast with many neighbours.',
    optimal: false, usesHeuristic: true, negativeWeights: true, params: [], run: 'search', components: false,
  },
  {
    id: 'randomrestart', name: 'Random-restart hill climbing', factory: 'createRandomRestartHillClimbing', group: 'Local search', local: true, random: true,
    summary: 'Climbs from the start, then from random solutions, until one has no conflicts.',
    optimal: false, usesHeuristic: true, negativeWeights: true, run: 'search', components: false,
    params: [{ name: 'restarts', label: 'Restarts', type: 'int', default: 20, min: 0, help: 'Climbs from a random solution after the first one.' }],
  },
  {
    id: 'tabu', name: 'Tabu search', factory: 'createTabuSearch', group: 'Local search', local: true,
    summary: 'Moves to the best neighbour that was not visited recently, even if it is worse, to escape local minima.',
    optimal: false, usesHeuristic: true, negativeWeights: true, run: 'search', components: false,
    params: [
      { name: 'tenure', label: 'Tenure', type: 'int', default: 10, min: 1, help: 'Number of recent solutions that are tabu.' },
      { name: 'maxIterations', label: 'Maximum iterations', type: 'int', default: 200, min: 1, help: 'Solutions visited before it stops.' },
    ],
  },
  {
    id: 'annealing', name: 'Simulated annealing', factory: 'createAnnealingSearch', group: 'Local search', local: true, random: true,
    summary: 'Tries random neighbours and accepts worse ones with a probability that falls as the temperature cools.',
    optimal: false, usesHeuristic: true, negativeWeights: true, run: 'search', components: false,
    params: [
      { name: 'alpha', label: 'Cooling factor', type: 'number', default: 0.95, min: 0.01, step: 0.01, help: 'The temperature is multiplied by it at each step (below 1).' },
      { name: 'minTemp', label: 'Final temperature', type: 'number', default: 0.001, min: 0.0001, step: 0.001, help: 'It stops when the temperature, starting at 1, gets below this.' },
    ],
  },
  {
    id: 'multiobjective', name: 'Multiobjective LS', factory: 'createMultiobjectiveLS', group: 'Multiobjective', multi: true,
    summary: 'Finds every path to the goal that no other path beats on both costs at once (the Pareto front).',
    optimal: true, usesHeuristic: false, negativeWeights: false, params: [], run: 'exhaust', components: false,
  },
];

export function algorithmById(id: string): AlgorithmDef | undefined {
  return ALGORITHMS.find((a) => a.id === id);
}

export type ParamValues = Record<string, number | boolean>;

export function defaultParams(def: AlgorithmDef): ParamValues {
  return Object.fromEntries(def.params.map((p) => [p.name, p.default]));
}

/** Parameters with missing or invalid values replaced by the defaults. */
export function cleanParams(def: AlgorithmDef, values: ParamValues): ParamValues {
  const out: ParamValues = {};
  for (const p of def.params) {
    const v = values[p.name];
    if (p.type === 'boolean') {
      out[p.name] = typeof v === 'boolean' ? v : p.default;
    } else {
      let n = typeof v === 'number' && Number.isFinite(v) ? v : (p.default as number);
      if (p.type === 'int') n = Math.round(n);
      if (p.min !== undefined && n < p.min) n = p.min;
      out[p.name] = n;
    }
  }
  return out;
}
