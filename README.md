![Hipster](docs/images/hipster-logo.png)

[![CI](https://github.com/gahrae/hipster/actions/workflows/maven.yml/badge.svg?branch=1.0.X)](https://github.com/gahrae/hipster/actions/workflows/maven.yml)
[![Pages](https://github.com/gahrae/hipster/actions/workflows/pages.yml/badge.svg?branch=1.0.X)](https://github.com/gahrae/hipster/actions/workflows/pages.yml)
[![JitPack](https://jitpack.io/v/gahrae/hipster.svg)](https://jitpack.io/#gahrae/hipster)

A powerful and friendly heuristic search library implemented in Java.

## About this fork

This is a fork of [**Hipster4j**](https://github.com/citiususc/hipster), created by Pablo Rodríguez Mier, Adrián
González Sieira and their colleagues at [CITIUS](https://citius.gal), University of Santiago de Compostela. Its design
(the generic, type-safe model of problems and costs, and algorithms written as iterators) and most of its code are
theirs, and all credit for them goes to the original authors. The original project's last release was 1.0.1 (2016);
if you use Hipster in research, please [cite their paper](#citation).

The fork builds on that work, keeping the same packages and API:

- **More algorithms.** Iterative deepening DFS, uniform-cost search, greedy best-first search, weighted A*, beam
  search, stochastic, first-choice and random-restart hill climbing, tabu search, bidirectional search, ARA*, RBFS,
  SMA*, LPA*, D* Lite and fringe search: 16 algorithms, each with tests.
- **Bug fixes** in depth-limited search, Dijkstra, IDA*, hill climbing, multiobjective search (wrong Pareto fronts),
  AD* (crashes and wrong costs after edge changes), `GraphBuilder` and the predecessors of directed graphs. The
  multiobjective and AD* fixes are checked against brute force and Dijkstra on hundreds of random graphs.
- **An [algorithm selection guide](https://gahrae.github.io/hipster/algorithm-guide.html)** that asks a few questions
  about your problem and recommends an algorithm, with the reasons and the code to create it.
- **A [problem designer](https://gahrae.github.io/hipster/designer/)** in the browser: draw a graph or a grid (or a
  sliding puzzle, N-Queens, a graph with two costs), run any algorithm step by step on Hipster's own code compiled to
  JavaScript, compare algorithms, see LPA*, D* Lite and AD* repair a path, and download a Maven project with the Java
  code and a JUnit test.
- **A modern build.** The library targets Java 8 (it was Java 7) and builds with JDK 11 to 25. Releases are published
  through [JitPack](https://jitpack.io/#gahrae/hipster). The javadoc is on
  [GitHub Pages](https://gahrae.github.io/hipster/javadoc/).

The [change log](CHANGELOG.md) lists every change since 1.0.1, including the few that can affect code written for it.

## What's Hipster4j?

The aim of Hipster4j is to provide an easy to use yet powerful and flexible type-safe Java library for heuristic search.
Hipster relies on a flexible model with generic operators that allow you to reuse and change the behavior of the
algorithms very easily. Algorithms are also implemented in an iterative way, avoiding recursion. This has many
benefits: full control over the search, access to the internals at runtime or a better and clear scale-out for large
search spaces using the heap memory.

You can use Hipster4j to solve from simple graph search problems to more advanced state-space search problems where
the state space is complex and weights are not just double values but custom defined costs.

## Algorithms

**Not sure which one to use?** The [algorithm selection guide](https://gahrae.github.io/hipster/algorithm-guide.html)
recommends one from a few questions about your problem. It is also in this repository as
[`docs/algorithm-guide.html`](docs/algorithm-guide.html), which works offline. To try them, open the
[problem designer](https://gahrae.github.io/hipster/designer/) (see [`hipster-designer`](hipster-designer/README.md)
to build it).

* Uninformed search:
    * DFS: Depth-First Search.
    * BFS: Breadth-First Search.
    * DLS: Depth-Limited Search.
    * IDDFS: Iterative Deepening Depth-First Search. *(new in this fork)*
    * Dijkstra's algorithm, also known as Uniform-Cost Search (UCS *(new in this fork)*).
    * Bellman-Ford.
    * Bidirectional search (bidirectional Dijkstra). *(new in this fork)*
* Informed search:
    * Greedy Best-First Search. *(new in this fork)*
    * Beam Search. *(new in this fork)*
    * A* (A star).
    * Weighted A*: faster, with solutions at most `weight` times the optimal cost. *(new in this fork)*
    * IDA*: Iterative Deepening A*.
    * Fringe Search. *(new in this fork)*
    * RBFS: Recursive Best-First Search. *(new in this fork)*
    * SMA*: Simplified Memory-Bounded A*. *(new in this fork)*
    * DFBnB: Depth-First Branch and Bound, exact optimisation in little memory. *(new in this fork)*
* Alternative routes:
    * K shortest paths (Yen's algorithm): the k cheapest loopless paths, in order. *(new in this fork)*
* Real-time and multi-agent search:
    * LRTA*: Learning Real-Time A*. *(new in this fork)*
    * CBS: Conflict-Based Search, optimal multi-agent path finding (`algorithm.mapf`). *(new in this fork)*
* Anytime and incremental search:
    * ARA*: Anytime Repairing A*. *(new in this fork)*
    * AD*: Anytime Dynamic A*.
    * LPA*: Lifelong Planning A*. *(new in this fork)*
    * D* Lite. *(new in this fork)*
* Local search:
    * Hill climbing and enforced hill climbing.
    * Stochastic, first-choice and random-restart hill climbing. *(new in this fork)*
    * Simulated annealing.
    * Tabu search. *(new in this fork)*
* Multiobjective search:
    * Multiobjective LS. Original paper: Martins, E. D. Q. V., & Santos, J. L. E. (1999). *"The labeling algorithm for
      the multiobjective shortest path problem"*. Departamento de Matematica, Universidade de Coimbra, Portugal, Tech.
      Rep. TR-99/005 ([example](hipster-examples/src/main/java/es/usc/citius/hipster/examples/BlueprintsGraphMultiobjectiveSearch.java)).
* Heuristics and problems *(new in this fork)*:
    * `PatternDatabase` (additive pattern databases) and `Heuristics` (max, sum and weight combinators).
    * STRIPS planning (`planning` package): typed objects, a text format, and the goal count, h_max, h_add and h_FF
      heuristics.
    * Ready-made problems in `util.examples`: `StateMachine` (problems written as integer variables and actions),
      `Sokoban`, `Sudoku`, `TravellingSalesman`, `SequenceAlignment` and `AgentGrid`.
* Search limits: `Algorithm.search(goal, maxIterations, maxMillis)` stops any algorithm at a budget and says whether
  it found the goal or hit the limit. *(new in this fork)*
* Third-party adapters:
    * [Java Universal Network/Graph (JUNG)](https://jung.sourceforge.net/) and TinkerPop Blueprints graphs.

## Getting started

Releases of this fork are published through [JitPack](https://jitpack.io/#gahrae/hipster), which builds them from the
tags of this repository. Add the JitPack repository and the dependency to your `pom.xml`:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependencies>
  <!-- hipster-core has the algorithms; hipster-all adds the examples and the third-party graph adapters -->
  <dependency>
    <groupId>com.github.gahrae.hipster</groupId>
    <artifactId>hipster-core</artifactId>
    <version>v1.1.0</version>
  </dependency>
</dependencies>
```

With Gradle: `maven { url 'https://jitpack.io' }` in the repositories, and
`implementation 'com.github.gahrae.hipster:hipster-core:v1.1.0'`. The original project's last release,
`es.usc.citius.hipster:hipster-all:1.0.1`, is still on Maven Central.

### Quick example

Let's solve the graph used in [this Wikipedia article](http://en.wikipedia.org/wiki/Shortest_path_problem)
about Shortest paths.

![DirectedGraph](http://upload.wikimedia.org/wikipedia/commons/thumb/3/3b/Shortest_path_with_direct_weights.svg/512px-Shortest_path_with_direct_weights.svg.png)

Although Hipster is graph agnostic, we include some useful classes to create a graph or a
directed graph and the search problem. We create a graph using the GraphBuilder class and then
we use the GraphSearchProblem to create the required components to solve it using Dijkstra's algorithm:

```java
// Create a simple weighted directed graph with Hipster where
// vertices are Strings and edge values are just doubles
HipsterDirectedGraph<String,Double> graph = 
    GraphBuilder.<String,Double>create()
     .connect("A").to("B").withEdge(4d)
     .connect("A").to("C").withEdge(2d)
     .connect("B").to("C").withEdge(5d)
     .connect("B").to("D").withEdge(10d)
     .connect("C").to("E").withEdge(3d)
     .connect("D").to("F").withEdge(11d)
     .connect("E").to("D").withEdge(4d)
     .createDirectedGraph();

// Create the search problem. For graph problems, just use
// the GraphSearchProblem util class to generate the problem with ease.
SearchProblem p = GraphSearchProblem
                           .startingFrom("A")
                           .in(graph)
                           .takeCostsFromEdges()
                           .build();
                           
// Search the shortest path from "A" to "F"
System.out.println(Hipster.createDijkstra(p).search("F"));
```

Output result:
`Total solutions: 1
Total time: 6 ms
Total number of iterations: 6
+ Solution 1: 
 - States: 
	[A, C, E, D, F]
 - Actions: 
	[2.0, 3.0, 4.0, 11.0]
 - Search information: 
	WeightedNode{state=F, cost=20.0, estimation=0.0, score=20.0}`

The [examples module](hipster-examples/src/main/java/es/usc/citius/hipster/examples) shows how Hipster solves a wide
variety of problems, not only graph search: the 8-puzzle, N-Queens, mazes, multiobjective graphs and more.

## Building from source

Hipster runs on Java 8 or later. Building it needs JDK 11 or later (CI builds with JDK 11, 17, 21 and 25):

```
mvn install
```

The problem designer is built with `mvn install -Pdesigner`, which also needs Node.js: see
[`hipster-designer`](hipster-designer/README.md). To contribute, see [CONTRIBUTING.md](CONTRIBUTING.md).

### Maze visualizer

The examples include a small Swing application that shows step by step how the algorithms explore a maze.
Choose a maze (or edit it in the text area) and an algorithm, then press *Start*. Untick *Realtime printing*
to run the search at full speed. To launch it from the root of the repository:

```
mvn install -DskipTests
mvn -pl hipster-examples exec:java -Dexec.mainClass=es.usc.citius.hipster.examples.ASCIIMazeVisualizer
```

Iterative deepening (IDDFS) and IDA* run with the pruning of revisited states enabled, since the grid has an exponential
number of paths. They still need many more steps than the other algorithms (IDA* needs thousands of iterations, one per
distinct path cost), so they are best run without realtime printing. RBFS and SMA* use little memory but expand the
same cells many times, so they only finish in small mazes (like maze 6).

The visualizer shows the first search of the incremental algorithms (LPA* and D* Lite). To see how they replan when
obstacles appear, run the console example `IncrementalMazeSearchExample`; in it, D* Lite guides an agent that only
finds the walls when it is next to them:

```
mvn -pl hipster-examples exec:java -Dexec.mainClass=es.usc.citius.hipster.examples.IncrementalMazeSearchExample
```

## Learn more

- The [javadoc of hipster-core](https://gahrae.github.io/hipster/javadoc/).
- The [algorithm selection guide](https://gahrae.github.io/hipster/algorithm-guide.html) and the
  [problem designer](https://gahrae.github.io/hipster/designer/), whose downloaded projects are small, complete examples.
- [This presentation](https://speakerdeck.com/pablormier/hipster-an-open-source-java-library-for-heuristic-search) by
  Pablo Rodríguez Mier, a quick introduction to Hipster's model.
- The [original repository](https://github.com/citiususc/hipster), with the history and the issues of the project
  before this fork.

## License and citation

Hipster4j and this fork are licensed under the Apache 2 license, quoted below. The copyright of the original work
belongs to its authors at CITIUS; the changes in this fork are under the same license.

    Copyright 2013 Centro de Investigación en Tecnoloxías da Información (CITIUS),
    University of Santiago de Compostela (USC).

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

       http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.
    
    

### Citation

Hipster was presented at the 9th Iberian Conference on Information Systems and Technologies (CISTI), 2014. If you use
it in your research, please cite the original authors' paper:

> Rodriguez-Mier, P., Gonzalez-Sieira, A., Mucientes, M., Lama, M. & Bugarin, A. (2014). **Hipster: An Open Source Java Library for Heuristic Search**. _9th Iberian Conference on Information Systems and Technologies (CISTI)_.

```
@inproceedings{RodriguezMier2014,
  author = {Rodriguez-Mier, Pablo and Gonzalez-Sieira, Adrian and Mucientes, Manuel and and Lama, Manuel and Bugarin, Alberto},
  booktitle = {9th Iberian Conference on Information Systems and Technologies (CISTI 2014)},
  month = jun,
  volume = 1,
  title = {{Hipster: An Open Source Java Library for Heuristic Search}},
  pages = {481--486},
  isbn = "978-989-98434-2-4"
  address = "Barcelona",
  year = {2014}
}
```
