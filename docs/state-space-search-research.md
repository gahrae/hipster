# State space search: problems, fit with Hipster, and designer roadmap

Research notes, 23 December 2026. They cover three questions:

1. Which general kinds of problem can be solved by state space search, and which of them Hipster can solve.
2. Where state space search is used in practice (a short list).
3. What the problem designer and the library would need to cover more of these problems.

## Summary

- **The library is more general than the designer.** \`hipster-core\` searches any state type: you give a
  transition function, a cost (any \`Comparable\` cost with its algebra) and a heuristic, and search until a predicate
  (\`search(Predicate)\`) is true. With code, it solves most *deterministic, fully observable, single-agent* problems:
  route finding, puzzles, classical planning, sequence alignment, CSPs solved by backtracking, and optimisation by local
  search.
- **The designer covers five fixed problem types**: drawn graphs, grids, sliding puzzles, N-Queens and graphs with two
  costs. Anything else needs Java. The gap between what the library can do and what the designer shows is the biggest
  opportunity.
- **The library can't solve problems outside that model**: games against an opponent (minimax, alpha-beta, MCTS),
  problems with uncertain outcomes (AND-OR search, MDPs), continuous motion planning (RRT, PRM), and large
  multi-agent path finding (CBS). Several of these were weighed and skipped on 21-22 December 2026 (NEXT_STEPS.md,
  section 4); they are listed here again only so the picture is complete.
- **Main recommendation:** add a *generic state machine* problem type to the designer: a small text language for
  state variables, actions with preconditions, effects and costs, and a goal condition. The Java facade interprets
  it (so the browser still runs Hipster's own code), and the code generator turns it into a plain Java class. One
  feature then covers water jugs, river crossings, the Towers of Hanoi, blocks world, logistics, Lights Out and many
  more, each as an example. Next in value: a view of the search tree for states that aren't drawn as a graph, a goal
  condition instead of a single goal state, and a few new built-in types with their own views (Sokoban, Sudoku,
  TSP, sequence alignment).
- **Library changes** that would widen what can be solved, in order of value for the effort: depth-first branch and
  bound, a step or time limit on \`search()\`, heuristic combinators (maximum, pattern databases), a small STRIPS
  planning model with domain-independent heuristics, k shortest paths, and LRTA*. Adversarial search is the largest
  gap but needs a new problem type and a new kind of result.

## 1. What state space search is, and Hipster's model

A problem is a state space search problem when it can be described by:

| Part | Meaning | In Hipster |
|---|---|---|
| States | Complete descriptions of a situation | Any type \`S\` with \`equals\` and \`hashCode\` |
| Initial state | Where the search starts | \`ProblemBuilder.create().initialState(s)\` (one state) |
| Actions / successors | What can be done in a state and what results | \`ActionFunction\` + \`ActionStateTransitionFunction\`, or a \`TransitionFunction\`; expanded lazily, so the space can be infinite |
| Cost | Cost of each step, added up along the path | \`CostFunction\` with a \`BinaryOperation\` (any \`Comparable\` cost: doubles, vectors for Pareto search...) |
| Goal test | Whether a state solves the problem | A goal state, or any \`Predicate\` passed to \`search\` |
| Heuristic | Estimate of the cost left to the goal | \`HeuristicFunction\`; for local search it is the score to minimise |

The answer is either a **path** (a sequence of actions: route, plan, move list) or a **state** (a configuration
where the path doesn't matter: a valid Sudoku, a timetable, an 8-queens board). Hipster's algorithms return
nodes, from which both are read.

The model assumes: one agent; actions with one known outcome; the state is fully known; a finite number of
successors per state; discrete actions. The problem classes below are grouped by whether they fit those assumptions.

## 2. Problem classes and what Hipster can do

Legend: ✅ supported, 🟡 possible with workarounds or user code, ❌ not supported.

Updated on 23 December 2026, after the recommendations of sections 5 and 6 were implemented. The column
"Designer" was "Designer today" in the first version. The "Before" column shows the first assessment
(library / designer) where it changed.

| # | Problem class | Typical examples | Library | Designer | Before | Notes |
|---|---|---|---|---|---|---|
| 1 | Shortest path in an explicit graph | Road maps, networks, Romania | ✅ | ✅ | | Every path algorithm, now including DFBnB, k shortest paths and LRTA*. |
| 2 | Grid and maze path finding | Game maps, robot occupancy grids, terrain costs | ✅ | ✅ | | 4/8 moves. Any-angle paths (Theta*) and JPS were skipped. |
| 3 | Negative weights | Currency arbitrage, cost/benefit edges | ✅ | ✅ | | Bellman-Ford, with negative cycle detection. |
| 4 | Multi-criteria routes | Time vs toll, distance vs risk | ✅ | ✅ (2 costs) | | `MultiobjectiveLS` handles any number of costs; the designer shows two. NAMOA* was skipped. |
| 5 | Changing graphs, replanning | Robots discovering obstacles, traffic | ✅ | ✅ | | LPA*, D* Lite, AD*. |
| 6 | Anytime / time-limited search | Games, robots with deadlines | ✅ | ✅ | | ARA*, AD*, weighted A*, DFBnB. `Algorithm.search(goal, maxIterations, maxMillis)` stops any algorithm at a budget and says whether it did. |
| 7 | Permutation puzzles | 8/15-puzzle, Rubik's cube, Towers of Hanoi, Top Spin, pancake sorting | ✅ | ✅ | ✅ / 🟡 | `PatternDatabase` builds additive heuristics from abstractions; `Heuristics` has max/sum/weight combinators. The designer has sliding puzzles plus Hanoi, pancakes and Top Spin as state machines. |
| 8 | Toy "formulation" problems | Water jugs, missionaries and cannibals, wolf-goat-cabbage, bridge and torch, Lights Out, peg solitaire | ✅ | ✅ | ✅ / ❌ | The **state machine** notation (`StateMachine`): integer variables and arrays, actions with parameters, conditions, effects and costs, and an optional heuristic expression. Examples for each of these, except peg solitaire. |
| 9 | Push and transport puzzles | Sokoban, Rush Hour, lunar lockout | ✅ | ✅ (Sokoban) | ✅ / ❌ | `Sokoban` with corner deadlock pruning and a matching-distance heuristic; two levels in the designer. Rush Hour fits the state machine notation. |
| 10 | Classical (STRIPS) planning | Blocks world, logistics, gripper, satellite | ✅ | ✅ | 🟡 / ❌ | `planning` package: grounded STRIPS with typed objects, a text format (`StripsProblem.parse`), and the goal count, h_max, h_add and h_FF heuristics. Full PDDL (conditional effects, quantifiers, numeric fluents) and landmarks are not supported. |
| 11 | Constraint satisfaction | Sudoku, map colouring, N-Queens, crosswords, timetabling | 🟡 | ✅ | 🟡 / 🟡 | `Sudoku` shows backtracking with MRV and forward checking; map colouring is a state machine example; N-Queens uses local search. General arc consistency and a CSP model are still user code. |
| 12 | Combinatorial optimisation | TSP, knapsack, scheduling, bin packing, graph colouring, MAX-SAT | ✅ | ✅ (TSP) | 🟡 / ❌ | **Depth-first branch and bound** (`createDepthFirstBranchAndBound`) for exact optimisation in little memory. `TravellingSalesman` as partial tours (A*/DFBnB with an MST bound) and as full tours (2-opt local search). Population methods (GA) were skipped. |
| 13 | Sequence alignment and edit distance | DNA/protein alignment, diff, spelling correction | ✅ | ✅ | ✅ / ❌ | `SequenceAlignment` with mismatch and gap costs and a gap-count heuristic; the designer draws the alignment matrix. |
| 14 | Reachability / bug finding | Model checking, protocol verification, deadlock finding | 🟡 | 🟡 | 🟡 / ❌ | A state machine with a "bad state" goal finds a counterexample with BFS. No state compression, partial-order reduction, or cycle detection for liveness (nested DFS). |
| 15 | Conformant (sensorless) planning | Robots without sensors, "reset" sequences | 🟡 | ❌ | | Search over belief states (sets of states) fits the model; there is no notation for it in the designer. |
| 16 | Multi-agent path finding (MAPF) | Warehouse robots, airport taxiing, game units | ✅ | ✅ | 🟡 / ❌ | **Conflict-Based Search** (`createConflictBasedSearch`, `mapf` package), optimal for the sum of costs, and `JointProblem` for A* on the joint state. Agents on a grid in the designer, with a time slider. |
| 17 | Real-time, agent-centred search | Game characters reacting each frame, unknown maps | ✅ | ✅ | 🟡 / ❌ | **LRTA*** (`createLRTAStar`): one-step lookahead, learned estimates, trials until it converges. RTAA* was not added. |
| 18 | k shortest / alternative routes | Navigation alternatives, robust routing | ✅ | ✅ | ❌ / ❌ | **Yen's algorithm** (`createKShortestPaths`): the k cheapest loopless paths, in order. |
| 19 | Two-player and multi-player games | Tic-tac-toe, Connect Four, chess, Go | ❌ | ❌ | | Needs minimax, alpha-beta, expectimax or MCTS: the answer is a move (a policy), not a path. Not implemented (section 6, item 8, was left out). |
| 20 | Nondeterministic actions | Contingency planning, retrosynthesis (AND-OR trees), diagnosis | ❌ | ❌ | | Needs AND-OR search (AO*, LAO*); skipped on 21 December 2026. |
| 21 | Stochastic actions (MDPs) | Robot navigation with slips, inventory control | ❌ | ❌ | | Value iteration, RTDP, LAO*: answers are policies. |
| 22 | Partial observability with sensing | POMDPs, contingent planning | ❌ | ❌ | | Out of scope for a path search library. |
| 23 | Continuous motion planning | Robot arms, drones, cars | 🟡 | ❌ | | Discretised (grids, state lattices) it is ordinary A*. Sampling planners (RRT, PRM) aren't in Hipster. |

What follows from the table:

- Classes 1-13, 16, 17 and 18 are now covered by both the library and the designer. Classes 7-13 and 16 have
  examples in the designer (the "Puzzles", "Planning", "Constraints", "Optimisation", "Sequences" and "Multi-agent"
  groups), each with its formulation, a view of its states, a search tree, and generated Java code that uses the
  same library classes.
- Classes 14 and 15 work through the state machine notation or user code, without dedicated support.
- Classes 19-23 still need **a different problem or result model** (games, policies, continuous spaces).

## 3. State space search in practice

A short list of real problems solved with state space search (mostly A* and its variants, or local search).

**Routing and navigation**
- **Car navigation** – shortest or fastest route on road networks (A*, bidirectional Dijkstra, with preprocessing such as contraction hierarchies).
- **Public transport journey planning** – earliest arrival with transfers, often with several criteria (time, changes, price).
- **Network packet routing** – link-state protocols (OSPF, IS-IS) run Dijkstra on the network graph.
- **Vehicle routing and delivery** – order of stops and routes for fleets; local search (tabu, annealing) on top of shortest paths.

**Games**
- **Unit path finding in video games** – A* on grids or navigation meshes, the standard in the industry.
- **Game AI decision making** – minimax / alpha-beta (chess), MCTS (Go, general game playing).
- **Puzzle solvers** – Rubik's cube (IDA* with pattern databases), Sokoban, sliding puzzles.

**Robotics and autonomy**
- **Mobile robot and rover navigation** – D* / D* Lite for replanning on partly known maps.
- **Autonomous driving** – lattice / hybrid A* for parking and low-speed manoeuvres; search over discretised trajectories.
- **Warehouse robots** – multi-agent path finding (CBS and variants) for hundreds of robots in fulfilment centres.
- **Robot task planning** – PDDL planners (Fast Downward, FF: heuristic search) sequence high-level actions.

**Planning and scheduling**
- **Logistics planning** – moving cargo with trucks and planes (PDDL logistics domains, military airlift).
- **Space mission operations** – planning and scheduling spacecraft and rover activities.
- **Timetabling and rostering** – school timetables, nurse rosters, crew scheduling: CSP search and local search.
- **Manufacturing scheduling** – job-shop scheduling with branch and bound or tabu search.

**Science and engineering**
- **Sequence alignment** – exact pairwise and multiple alignment of DNA/proteins with A* (e.g. A*PA, Sweep A*).
- **Retrosynthesis** – planning how to make a molecule backwards from available chemicals (Retro*: neural-guided A* on AND-OR trees; MCTS).
- **Protein folding on lattices** – search and local search over conformations (a classic benchmark).
- **Chip design** – wire routing on grids (Lee's maze routing algorithm is BFS); placement with simulated annealing.

**Software**
- **Model checking** – exhaustive search of a program's or protocol's states for bugs (SPIN, TLA+'s TLC); A* to find short counterexamples.
- **Program synthesis and superoptimisation** – search over candidate programs for the shortest equivalent one.
- **Automated test generation** – search for inputs or event sequences that reach a state or cover a branch.
- **Text decoding** – beam search in speech recognition, machine translation and language models.
- **Diff and spelling correction** – edit distance as a shortest path.

## 4. What Hipster lacks

Ordered by how many of the problems above each gap blocks, and how well it fits Hipster's design.

| Gap | Blocks | Fits the current model? | Previous decision |
|---|---|---|---|
| A designer problem type for arbitrary states and actions | Classes 7-15 in the designer | Yes (designer only) | – |
| A goal condition instead of one goal state (designer) | Planning, CSPs, puzzles with many goal states | Yes (\`search(Predicate)\` exists) | – |
| Depth-first branch and bound | Exact optimisation (TSP, knapsack, scheduling) | Yes | – |
| Step / time limits on \`search()\` | Every hard problem; the designer and guide work around it | Yes | – |
| Heuristic combinators and pattern databases | Large puzzles (15-puzzle, Rubik's cube) | Yes | – |
| STRIPS model and domain-independent heuristics | Classical planning without writing heuristics | Yes (as a module) | – |
| k shortest paths | Alternative routes | Yes | – |
| LRTA* / real-time search | Agent-centred search | Yes (iterator of moves) | – |
| Conflict-Based Search | Multi-agent path finding | Mostly (two-level search) | – |
| Any-angle / JPS on grids | Faster, smoother grid paths | Yes, grid-specific | Skipped 21 Dec |
| Local beam search, genetic algorithms | Optimisation | Partly | Skipped 21 Dec |
| Minimax, alpha-beta, MCTS | Games | No: new problem and result types | Skipped 21 Dec (MCTS) |
| AND-OR search, MDPs | Uncertain actions | No: results are policies | Skipped 21 Dec |
| Sampling motion planners | Continuous spaces | No | – |

## 5. Recommendations for the designer

The designer's strength is that the page runs Hipster's own Java (compiled by TeaVM) and that the generated code is
checked on the JVM. The recommendations keep that: new problem types are interpreted or built by Java in the facade,
never reimplemented in TypeScript, and each gets code generation and a place in \`npm run check:generated\`.

### 5.1 A generic state machine problem type (highest value)

A text notation for small state spaces, interpreted by the facade and turned into Java by the code generator:

\`\`\`
# Water jugs: measure 4 litres with a 3 l and a 5 l jug.
state small 0..3, big 0..5
start small=0 big=0
goal big=4

action fill_small:  small < 3          -> small=3
action fill_big:    big < 5            -> big=5
action empty_small: small > 0          -> small=0
action empty_big:   big > 0            -> big=0
action pour_s_b:    small > 0, big < 5 -> big=min(5, big+small), small=small-min(small, 5-big)
action pour_b_s:    big > 0, small < 3 -> small=min(3, small+big), big=big-min(big, 3-small)

cost 1                  # or an expression per action: "cost 2" at the end of an action line
heuristic abs(big-4)    # optional
\`\`\`

- **States** are tuples of integer or boolean variables with domains (later: small arrays and sets, for blocks world
  and logistics). **Actions** have a precondition, assignments evaluated on the old state, and an optional cost.
  **Goal** is a condition, not just a state. **Heuristic** is an expression, checked for admissibility on small spaces
  like the graph heuristic is today.
- **Parameterised actions** (\`action move(d in 1..3, from in pegs, to in pegs)\`) cover Hanoi, blocks world and
  logistics without writing every grounded action.
- **Runtime:** the facade parses the notation into an expression tree and evaluates it in a \`TransitionFunction\`,
  \`CostFunction\` and \`HeuristicFunction\`. The states are value objects with \`equals\`/\`hashCode\`.
- **Code generation:** a Java class with a \`State\` class (one field per variable), one method per action
  (precondition and effect), and the goal as a \`Predicate\`; the JUnit test checks that each step is a legal action and
  the last state satisfies the goal.
- **Why a notation and not JavaScript callbacks:** a user's JavaScript would run in the page but couldn't be turned into
  the generated Java, breaking "the page runs the same code as the Java program". A small notation can be both
  interpreted and translated.
- **Examples it unlocks:** water jugs, missionaries and cannibals, wolf-goat-cabbage, bridge and torch, Towers of Hanoi,
  Lights Out, blocks world, gripper, a small logistics problem, a vending machine / protocol to model-check (find a
  deadlock with BFS), and a conformant planning toy (belief states as sets).

### 5.2 A search tree / state graph view

Puzzles, local search and the state machine type have states that aren't drawn as nodes of a graph. Add a view that
draws the part of the space the algorithm has explored, growing step by step: nodes as states (with a short label or
a small picture), edges as actions, colours for frontier, expanded and solution path, and g, h and f on hover. A
"tree" layout shows tree searches (DFS, IDA*, RBFS) and their re-expansions; a "graph" layout merges duplicate states.
It would make the difference between tree and graph search, and the effect of a heuristic, visible in any problem
type. Cytoscape is already in the page, so this is mostly layout work and a size cap (for example the first 2,000
states).

### 5.3 Goal conditions, several goals, several starts

- Graph and grid problems: allow \`goal A, B, C\` (reach any) and a "goal is any cell of type G" on grids. Runs use
  \`search(Predicate)\`; algorithms that need one goal state (bidirectional, LPA*, D* Lite, AD*) are disabled with the reason.
- Several start states, as a virtual start state with zero-cost edges (shown as such in the generated code).

### 5.4 New built-in problem types with their own views

Each needs a board view, a notation, a facade class like \`PuzzleBoards\`/\`QueensBoards\`, code generation and examples.
In suggested order:

| Type | Shows | Algorithms | Notes |
|---|---|---|---|
| Sokoban | Path search with a huge space and dead ends | BFS, A*, weighted A*, greedy | Standard level text format; simple deadlock pruning (box in a corner) as an option, to show how pruning helps. |
| Sudoku (and map colouring) | CSP as search over partial assignments | DFS, with forward checking and MRV as options | States are partial grids; shows how propagation shrinks the tree. Local search variant (min-conflicts) reuses N-Queens' views. |
| Travelling salesman | Optimisation: local search vs exact search | Hill climbing (2-opt moves), annealing, tabu; A* with an MST heuristic for up to ~12 cities | Cities placed on the canvas like graph nodes; tour drawn on top. |
| Sequence alignment | A* beyond maps | Dijkstra, A* with a gap heuristic | Two strings; the explored cells of the DP matrix drawn as a grid, the alignment printed. |
| Small MAPF | Why joint-state search explodes | A* on the joint state (2-3 agents) | On the existing grid editor with several S/G pairs; a good lead-in to CBS if it's added later. |
| Rubik's 2×2 / Top Spin / pancakes | Permutation puzzles and heuristic strength | BFS, A*, IDA* | Pocket cube (3.7 M states) is solvable in the browser; a good place to show a pattern database. |

### 5.5 Teaching and analysis features

- **Problem formulation panel**: for every type, show states, initial state, actions, cost, goal and heuristic in the
  table of section 1. It explains why each example is a search problem, which is the point of the gallery.
- **More statistics**: nodes generated as well as expanded, largest frontier (memory), effective branching factor,
  and, for small spaces, the real distance h* next to h (heuristic quality). Compare mode can show them all.
- **Heuristic playground**: in the state machine type, try several heuristic expressions and compare states expanded.
- **Gallery by category** (route finding, puzzles, planning, constraints, optimisation, replanning, multi-criteria),
  each example with a one-line "what this shows" and the algorithm to try first. Today there are 8 examples in one
  list; with the types above there would be 25-30.
- **Algorithm guide**: add questions for the new kinds (is the answer a path or a state? are there constraints? is
  it an optimisation?) so it can recommend DFS with propagation, branch and bound or local search.

## 6. Recommended changes to the library

In order. The first six fit the current model and can each be one commit with tests, like the algorithms added
in December.

1. **Limits on \`search()\`**: \`search(predicate, maxIterations)\` or a time limit, returning a result that says
   whether it stopped early. The designer, the guide's snippets and the generated tests all need a limit today and
   build their own loops.
2. **Depth-first branch and bound** (\`createDepthFirstBranchAndBound\`): DFS that keeps the best solution found so
   far and prunes paths whose \`g + h\` reaches it; iterates over improving solutions like ARA*. It is the standard exact
   method for TSP, scheduling and knapsack-like problems and uses little memory.
3. **Heuristic helpers**: \`Heuristics.max(h1, h2, ...)\` (stays admissible), and a simple pattern database builder
   (BFS backwards from the goal on an abstraction, stored in a map). They make 15-puzzle-sized problems practical
   and are good teaching material.
4. **A small planning module** (for example \`hipster-planning\` or a package in core): STRIPS/SAS+ states and grounded
   actions, with goal count, h_max (admissible) and h_add / h_FF (fast) heuristics. The designer's state machine type
   (5.1) could compile to it, which gives it domain-independent heuristics for free. A PDDL parser could come later.
5. **k shortest paths** (Yen's algorithm on top of Dijkstra/A*): alternative routes; the designer draws them like
   the Pareto front's routes.
6. **LRTA\***: an iterator that returns the agent's moves, learning heuristic values as it goes; shown in the
   designer as an agent walking a grid, which fits the replanning view.
7. **Conflict-Based Search** for MAPF: a two-level search with A* per agent. Larger, but a well-known and
   much-used algorithm, and the grid editor already exists.
8. **Adversarial search** (minimax with alpha-beta, then MCTS): the largest gap (all games), but it needs a
   \`GameProblem\` (players, terminal test, utility) and returns a move, not a path. MCTS was skipped on
   21 December 2026; this note doesn't change that decision, but if games are wanted in the designer
   (tic-tac-toe, Connect Four, Nim), this is what it would take.
9. Left out unless needed: AND-OR search and MDP solvers (policies, not paths), sampling motion planners (continuous
   spaces), population-based search, JPS / Theta* (all previously skipped or outside the model).

## 7. Suggested order of work

1. **Goal conditions and search limits** (5.3, 6.1): small, and the base for everything else.
2. **State machine type** (5.1) with 6-8 classic examples, code generation and generated-code checks.
3. **Search tree view and problem formulation panel** (5.2, 5.5): makes the new examples readable.
4. **Sudoku and TSP** (5.4) together with **depth-first branch and bound** (6.2): constraints and optimisation.
5. **Sokoban, sequence alignment, pocket cube** (5.4) with **heuristic helpers** (6.3).
6. **Planning module** (6.4) behind the state machine type; blocks world and logistics examples.
7. Then, if wanted: k shortest paths, LRTA*, CBS, and adversarial search.

## Sources

- Russell and Norvig, *Artificial Intelligence: A Modern Approach*, chapters 3-6 (problem formulation, search,
  local search, CSPs, games), and Edelkamp and Schrödl, *Heuristic Search: Theory and Applications* (2012).
- Wikipedia, "A* search algorithm": https://en.wikipedia.org/wiki/A*_search_algorithm
- Groot Koerkamp and Ivanov, "Exact global alignment using A* with chaining seed heuristic and match pruning",
  *Bioinformatics* (2024): https://www.ncbi.nlm.nih.gov/pmc/articles/PMC10932610/
- University of Alberta GAMES group, sequence alignment with heuristic search: https://webdocs.cs.ualberta.ca/~games/alignment/
- Chen et al., "Retro*: Learning Retrosynthetic Planning with Neural Guided A* Search", ICML 2020: https://arxiv.org/abs/2006.15820
- Stern et al., "Multi-Agent Pathfinding: Definitions, Variants, and Benchmarks" (2019): https://arxiv.org/abs/1906.08291
- Li et al., "Lifelong Multi-Agent Path Finding in Large-Scale Warehouses" (AAAI 2021, with Amazon Robotics).
- Helmert, "The Fast Downward Planning System" (JAIR 2006): https://arxiv.org/abs/1109.6051
- Hoffmann and Nebel, "The FF Planning System: Fast Plan Generation Through Heuristic Search" (JAIR 2001): https://arxiv.org/abs/1106.0675
- Alur et al., "Search-based Program Synthesis", *Communications of the ACM* (2018): https://cacm.acm.org/research/search-based-program-synthesis
