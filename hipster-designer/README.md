# Hipster problem designer

A web page to design a graph search problem, run Hipster's algorithms on it step by step, and get the Java
code and a JUnit test. It is published at https://gahrae.github.io/hipster/designer/.

- **Problem**: draw the graph on the canvas or type it as text; both stay in sync. Directed or undirected,
  weighted edges, a start and a goal, and a heuristic (none, straight-line distance between the positions, or a
  table of values). The page checks the problem: missing start or goal, unreachable goal, negative weights,
  edges defined twice, and heuristics that overestimate the real cost.
- **Grids**: paint walls, terrain costs (2 to 9), the start and the goal on a grid of up to 100 × 100 cells, with
  4 or 8 moves and a Manhattan or octile distance heuristic, or generate a random maze. Hipster's ASCII mazes
  can be pasted as text.
- **Algorithms**: the 18 graph search algorithms of Hipster, with their parameters. The ones that can't be used
  (for example Dijkstra with negative weights) are disabled, with the reason.
- **Run**: the search runs in a Web Worker with a step limit and a Cancel button. The result can be replayed
  step by step: states returned by the algorithm, the path of the current state, and the solution.
- **Replanning**: after an LPA* or D* Lite run, change the problem (weights, edges, walls on a grid) and click
  Replan: the algorithm repairs its path instead of searching again, and the page shows how many steps the repair
  took against a new search (`ReplanningRunner`).
- **Compare**: run several algorithms on the same problem and compare the cost, the length of the path, the states
  explored and the time; click a row to see what that algorithm explored, draw every path on a grid, or replay one
  step by step.
- **Code**: a Java class with the problem and the algorithm (for a grid: the map, and the graph built from it
  in a loop), and, after a run, a JUnit 5 test that checks that the path is valid and, for optimal algorithms,
  has the cost found in the page. The Maven project download also has a README with how to run it and a link
  that opens the problem in the page again. Copy it, or download a Maven project.
- **Algorithm guide**: "Help me choose" opens the [algorithm guide](https://gahrae.github.io/hipster/algorithm-guide.html)
  with the answers the page can tell from the problem (costs, heuristic); the guide's recommendations and its table
  of algorithms open the page with that algorithm selected (`#a=astar`).
- **Layout**: the Problem and Search panels can be moved to either side of the canvas, resized and hidden.
- Undo and redo, autosave in the browser, export and import (JSON, CSV edge lists, text), links that contain
  the problem, and examples.

Nothing is sent to a server.

## How it works

The searches don't use a JavaScript copy of the algorithms: `hipster-core` and a small facade
(`src/main/java`) are compiled to JavaScript by [TeaVM](https://teavm.org). The facade
(`DesignerRuntime.runGraphSearch`) receives the problem as text, builds it with `GraphBuilder` and
`GraphSearchProblem` exactly like the generated code does, and returns every node the algorithm returns.
So the page runs the same code as the Java program. The build checks it: see below. One difference: TeaVM's
`PriorityQueue` breaks ties between equal elements in another order than the JDK's (both are correct), so with
many equal-cost paths, as on grids, the JVM can return another path of the same cost. The generated test allows
for that.

The page (`web/`) is TypeScript with Preact, Cytoscape.js (canvas) and CodeMirror (text), built with Vite.

## Building

The module is only built with the `designer` Maven profile, so the rest of Hipster needs neither a recent JDK
nor Node.js. It needs **JDK 17 or later** (for TeaVM) and **Node.js 22.18 or later** with npm.

```
mvn install -Pdesigner
```

This runs, in `hipster-designer`:

1. TeaVM: `target/teavm/hipster-runtime.js`.
2. The JUnit tests of the facade, then the unit tests of the page (`npm test`, Vitest).
3. The page, in `target/web` (open it with any static web server, for example `npx vite preview` in `web/`).
4. A check of the generated code: for every example and every algorithm, the problem is run with the
   JavaScript runtime and the Java class and test are generated with that result
   (`npm run check:generated`); Maven then compiles them and runs the tests on the JVM
   (`target/generated-check`). It fails if the code doesn't compile, or the JVM finds an invalid path or, with
   an optimal algorithm, another cost.

`-DskipTests` skips the tests and the check.

## Working on the page

After building the module once (for the runtime):

```
cd hipster-designer/web
npm run dev         # development server with hot reload
npm test            # unit tests
npm run build       # the page, in ../target/web
npx playwright install chromium   # once
npm run test:e2e    # browser tests of the built page (run npm run build first)
```

After changing the Java facade, run `mvn process-classes -Pdesigner -pl hipster-designer` to compile the
runtime again.

## Text notation

```
undirected            # or: directed
A -- B 4              # edge with weight 4 (default 1); "A -> B 2" in a directed graph
node D                # a state without edges
start A
goal C
heuristic distance    # none, distance or table
h A 5                 # heuristic value (table)
pos A 120 40          # position on the canvas
# comment
```

State names use letters, digits, `_` and `.`. Nodes without a position are placed automatically.

A grid starts with `grid 4` or `grid 8` (the moves):

```
grid 8                # 8 moves: diagonals cost 1.41 times the cell, and can't cut wall corners
heuristic distance    # Manhattan (4 moves) or octile (8 moves) distance times the lowest cost
S...X....             # one line per row: . or space free (cost 1), 2-9 cost of entering the cell,
..2.X..G.             # S start, G goal, any other character a wall
```

Its states are the free cells, named `x,y` (column, row, from 0 at the top left).

## Generated code

The Java code uses `hipster-core` 1.0.2-SNAPSHOT, which isn't published: install it with `mvn install` in a
clone of this repository. The downloaded Maven project then runs with `mvn test`.
