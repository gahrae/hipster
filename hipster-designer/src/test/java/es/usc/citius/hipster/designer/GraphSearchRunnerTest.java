/*
 * Copyright 2014 CITIUS <http://citius.usc.es>, University of Santiago de Compostela.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package es.usc.citius.hipster.designer;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphEdge;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterGraph;
import es.usc.citius.hipster.model.CostNode;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GraphSearchRunnerTest {

    static final String[] ALGORITHMS = {"bfs", "dfs", "dls", "iddfs", "dijkstra", "bellmanford", "bidirectional",
            "astar", "wastar", "gbfs", "beam", "idastar", "rbfs", "smastar", "fringe", "arastar", "adstar", "lpastar", "dstarlite"};

    static final List<String> OPTIMAL = Arrays.asList("dijkstra", "bellmanford", "bidirectional", "astar", "idastar",
            "rbfs", "smastar", "fringe", "arastar", "adstar", "lpastar", "dstarlite");

    static final List<String> ROMANIA_OPTIMAL_PATH = Arrays.asList("Arad", "Sibiu", "Rimnicu_Vilcea", "Pitesti",
            "Bucharest");

    /**
     * Romania map from Arad to Bucharest, with the straight-line distance as heuristic.
     */
    static String romania(String algorithm) {
        StringBuilder spec = new StringBuilder("graph undirected\n");
        // edges() lists each undirected edge once per vertex
        java.util.Set<GraphEdge<City, Double>> edges = new java.util.LinkedHashSet<GraphEdge<City, Double>>();
        for (GraphEdge<City, Double> edge : RomanianProblem.graph().edges()) edges.add(edge);
        for (GraphEdge<City, Double> edge : edges) {
            spec.append("edge ").append(edge.getVertex1()).append(' ').append(edge.getVertex2()).append(' ')
                    .append(edge.getEdgeValue()).append('\n');
        }
        for (City city : City.values()) {
            spec.append("h ").append(city).append(' ').append(RomanianProblem.heuristicFunction().estimate(city))
                    .append('\n');
        }
        spec.append("start Arad\ngoal Bucharest\nalgorithm ").append(algorithm).append('\n');
        return spec.toString();
    }

    static GraphSearchRunner run(String spec) {
        GraphSearchRunner runner = new GraphSearchRunner(GraphProblemSpec.parse(spec));
        runner.search();
        return runner;
    }

    static List<String> path(Node<?, String, ?> node) {
        List<String> path = new ArrayList<String>();
        for (Node<?, String, ?> n : node.path()) path.add(n.state());
        return path;
    }

    static double cost(Node<?, String, ?> node) {
        return (Double) ((CostNode<?, ?, ?, ?>) node).getCost();
    }

    @Test
    public void everyAlgorithmFindsAValidPathInRomania() {
        for (String algorithm : ALGORITHMS) {
            GraphSearchRunner runner = run(romania(algorithm));
            Node<?, String, ?> goal = runner.getGoalNode();
            if (algorithm.equals("beam") && goal == null) continue;
            assertTrue(algorithm, goal != null);
            List<String> path = path(goal);
            assertEquals(algorithm, "Arad", path.get(0));
            assertEquals(algorithm, "Bucharest", path.get(path.size() - 1));
            if (OPTIMAL.contains(algorithm)) {
                assertEquals(algorithm, 418d, cost(goal), 1e-9);
                assertEquals(algorithm, ROMANIA_OPTIMAL_PATH, path);
            }
        }
    }

    @Test
    public void stopsWhereSearchStops() {
        // A* stops at the goal, like Algorithm.search(goal)
        GraphSearchRunner runner = run(romania("astar"));
        HipsterGraph<String, Double> graph = runner.buildGraph();
        Algorithm<?, String, ?>.SearchResult expected = Hipster.createAStar(
                GraphSearchProblem.startingFrom("Arad").goalAt("Bucharest").in(graph).takeCostsFromEdges()
                        .useHeuristicFunction(new es.usc.citius.hipster.model.function.HeuristicFunction<String, Double>() {
                            @Override
                            public Double estimate(String state) {
                                return RomanianProblem.heuristicFunction().estimate(City.valueOf(state));
                            }
                        }).build()).search("Bucharest");
        assertEquals(expected.getIterations(), runner.getIterations());

        // Bellman-Ford goes on until its queue is empty, like BellmanFord.search(goal)
        runner = run(romania("bellmanford"));
        Algorithm<?, String, ?>.SearchResult bellmanFord = Hipster.createBellmanFord(
                GraphSearchProblem.startingFrom("Arad").goalAt("Bucharest").in(graph).takeCostsFromEdges().build())
                .search("Bucharest");
        assertEquals(bellmanFord.getIterations(), runner.getIterations());
        assertEquals(cost((Node) bellmanFord.getGoalNode()), cost(runner.getGoalNode()), 0d);
    }

    @Test
    public void araStarImprovesItsSolutionUntilOptimal() {
        GraphSearchRunner runner = run(romania("arastar") + "param epsilon 3\nparam decrement 1\n");
        assertTrue(runner.getSolutions().size() >= 1);
        assertEquals(418d, cost(runner.getGoalNode()), 1e-9);
    }

    @Test
    public void adStarImprovesItsSolutionUntilOptimal() {
        GraphSearchRunner runner = run(romania("adstar") + "param epsilon 3\nparam decrement 1\n");
        assertTrue(runner.getSolutions().size() >= 1);
        assertEquals(ROMANIA_OPTIMAL_PATH, path(runner.getGoalNode()));
        assertEquals(418d, cost(runner.getGoalNode()), 1e-9);
    }

    @Test
    public void adStarFindsNothingWhenTheGoalCantBeReached() {
        GraphSearchRunner runner = run("graph directed\nedge A B 1\nedge C D 1\nstart A\ngoal D\nalgorithm adstar\n");
        assertNull(runner.getGoalNode());
    }

    @Test
    public void bellmanFordHandlesNegativeWeights() {
        GraphSearchRunner runner = run("graph directed\nedge A B 4\nedge A C 2\nedge B C -3\nedge C D 1\n"
                + "start A\ngoal D\nalgorithm bellmanford\n");
        assertEquals(Arrays.asList("A", "B", "C", "D"), path(runner.getGoalNode()));
        assertEquals(2d, cost(runner.getGoalNode()), 0d);
    }

    @Test
    public void reportsNegativeCycles() {
        String json = GraphSearchRunner.run("graph directed\nedge A B 1\nedge B C -3\nedge C B 1\nedge C D 1\n"
                + "start A\ngoal D\nalgorithm bellmanford\n");
        assertTrue(json, json.startsWith("{\"ok\":false,\"error\":\"The graph has a negative cycle"));
    }

    @Test
    public void reportsInvalidProblems() {
        assertEquals("{\"ok\":false,\"error\":\"Line 2: invalid number in 'edge A B x'\"}",
                GraphSearchRunner.run("graph directed\nedge A B x\nstart A\ngoal B\nalgorithm astar"));
        assertEquals("{\"ok\":false,\"error\":\"Unknown algorithm 'foo'\"}",
                GraphSearchRunner.run("graph directed\nedge A B 1\nstart A\ngoal B\nalgorithm foo"));
        assertEquals("{\"ok\":false,\"error\":\"No goal state\"}",
                GraphSearchRunner.run("graph directed\nedge A B 1\nstart A\nalgorithm foo"));
    }

    @Test
    public void unreachableGoalIsNotFound() {
        GraphSearchRunner runner = run("graph directed\nedge A B 1\nedge C D 1\nstart A\ngoal D\nalgorithm dijkstra\n");
        assertEquals(null, runner.getGoalNode());
        assertFalse(runner.isLimitReached());
        assertEquals(2, runner.getIterations());
    }

    @Test
    public void stopsAtTheStepLimit() {
        GraphSearchRunner runner = run(romania("bfs") + "limit 3\n");
        assertTrue(runner.isLimitReached());
        assertEquals(3, runner.getIterations());
        assertEquals(null, runner.getGoalNode());
    }

    @Test
    public void jsonListsTheNodesOfTheTrace() {
        String json = GraphSearchRunner.run("graph directed\nedge A B 1.5\nstart A\ngoal B\nalgorithm dijkstra\n");
        assertTrue(json, json.matches("\\{\"ok\":true,\"found\":true,\"limitReached\":false,\"iterations\":2,"
                + "\"timeMs\":\\d+,\"goalNode\":1,\"states\":\\[\"A\",\"B\"\\],\"nodes\":\\[0,-1,0,0,1,0,1.5,0\\],"
                + "\"steps\":\\[0,1\\],\"solutions\":\\[1\\]}"));
    }
}
