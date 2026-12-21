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

package es.usc.citius.lab.hipster.algorithm;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.IterativeDeepeningSearch;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.UnweightedNode;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link IterativeDeepeningSearch}.
 */
public class IterativeDeepeningSearchTest {

    /**
     * Binary tree with depth 3:
     * A (0); B, C (1); D, E, F, G (2); H, I, J, K, L, M, N, O (3).
     */
    private static HipsterDirectedGraph<String, String> tree() {
        return GraphBuilder.<String, String>create()
                .connect("A").to("B").withEdge("1")
                .connect("A").to("C").withEdge("2")
                .connect("B").to("D").withEdge("3")
                .connect("B").to("E").withEdge("4")
                .connect("D").to("H").withEdge("5")
                .connect("D").to("I").withEdge("6")
                .connect("E").to("J").withEdge("7")
                .connect("E").to("K").withEdge("8")
                .connect("C").to("F").withEdge("9")
                .connect("C").to("G").withEdge("10")
                .connect("F").to("L").withEdge("11")
                .connect("F").to("M").withEdge("12")
                .connect("G").to("N").withEdge("13")
                .connect("G").to("O").withEdge("14")
                .createDirectedGraph();
    }

    private static IterativeDeepeningSearch<String, String, UnweightedNode<String, String>> iddfs(
            HipsterDirectedGraph<String, String> graph, String start) {
        return Hipster.createIterativeDeepeningSearch(GraphSearchProblem.startingFrom(start).in(graph).build());
    }

    private static <N extends es.usc.citius.hipster.model.Node<?, String, N>> List<String> visitedStates(Iterator<N> it) {
        List<String> states = new ArrayList<String>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        return states;
    }

    @Test
    public void testIterationsWithIncreasingDepth() {
        List<String> expected = new ArrayList<String>();
        expected.addAll(Arrays.asList("A"));
        expected.addAll(Arrays.asList("A", "B", "C"));
        expected.addAll(Arrays.asList("A", "B", "D", "E", "C", "F", "G"));
        expected.addAll(Arrays.asList("A", "B", "D", "H", "I", "E", "J", "K", "C", "F", "L", "M", "G", "N", "O"));
        // Limit 3 reaches the leaves (a cutoff), so a last iteration with limit 4 confirms there is nothing deeper
        expected.addAll(Arrays.asList("A", "B", "D", "H", "I", "E", "J", "K", "C", "F", "L", "M", "G", "N", "O"));
        assertEquals(expected, visitedStates(iddfs(tree(), "A").iterator()));
    }

    @Test
    public void testFindsShallowestGoal() {
        // DFS reaches G through A-B-C-G first; IDDFS finds the direct edge A-G
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("B").to("C").withEdge("2")
                        .connect("C").to("G").withEdge("3")
                        .connect("A").to("G").withEdge("4")
                        .createDirectedGraph();
        UnweightedNode<String, String> dfsGoal = Hipster.createDepthFirstSearch(
                GraphSearchProblem.startingFrom("A").in(graph).build()).search("G").getGoalNode();
        assertEquals(Arrays.asList("A", "B", "C", "G"), Algorithm.recoverStatePath(dfsGoal));

        UnweightedNode<String, String> goal = iddfs(graph, "A").search("G").getGoalNode();
        assertEquals(Arrays.asList("A", "G"), Algorithm.recoverStatePath(goal));
    }

    @Test
    public void testIterationLimitWhenGoalFound() {
        IterativeDeepeningSearch<String, String, UnweightedNode<String, String>>.Iterator it = iddfs(tree(), "A").iterator();
        while (it.hasNext()) {
            if (it.next().state().equals("F")) break;
        }
        assertEquals(2, it.getDepthLimit());
    }

    @Test
    public void testTerminatesInGraphWithCyclesWhenGoalIsUnreachable() {
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("B").to("A").withEdge("2")
                        .connect("B").to("C").withEdge("3")
                        .createDirectedGraph();
        // Limit 3: C (depth 2) has no successors and the cycle back to A is not followed,
        // so no node reaches the limit and the search ends
        assertEquals(Arrays.asList("A", "A", "B", "A", "B", "C", "A", "B", "C"),
                visitedStates(iddfs(graph, "A").iterator()));
        UnweightedNode<String, String> last = iddfs(graph, "A").search("Z").getGoalNode();
        assertFalse(last.state().equals("Z"));
    }

    @Test
    public void testMaximumDepth() {
        IterativeDeepeningSearch<String, String, UnweightedNode<String, String>> search =
                Hipster.createIterativeDeepeningSearch(GraphSearchProblem.startingFrom("A").in(tree()).build(), 1, false);
        assertEquals(1, search.getMaximumDepth());
        assertEquals(Arrays.asList("A", "A", "B", "C"), visitedStates(search.iterator()));
    }

    @Test
    public void testInitialStateIsGoal() {
        UnweightedNode<String, String> goal = iddfs(tree(), "A").search("A").getGoalNode();
        assertEquals(Arrays.asList("A"), Algorithm.recoverStatePath(goal));
    }

    @Test
    public void testRomaniaFewestSteps() {
        // The cheapest route (Arad-Sibiu-Rimnicu-Pitesti-Bucharest) has 4 steps;
        // IDDFS finds a route with the fewest steps (3) instead
        WeightedNode<Double, City, Double> goal = Hipster.createIterativeDeepeningSearch(
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges().build())
                .search(City.Bucharest).getGoalNode();
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), Algorithm.recoverStatePath(goal));
        assertEquals(450d, goal.getCost(), 0d);
    }

    /**
     * Chain of "diamonds": S -> a1|b1 -> c1 -> a2|b2 -> c2 -> ... -> cN.
     * There are 2^N paths from S to cN, but only 3N + 1 states.
     */
    private static HipsterDirectedGraph<String, String> diamonds(int n) {
        GraphBuilder<String, String> builder = GraphBuilder.<String, String>create();
        String previous = "S";
        for (int i = 1; i <= n; i++) {
            builder.connect(previous).to("a" + i).withEdge("e");
            builder.connect(previous).to("b" + i).withEdge("e");
            builder.connect("a" + i).to("c" + i).withEdge("e");
            builder.connect("b" + i).to("c" + i).withEdge("e");
            previous = "c" + i;
        }
        return builder.createDirectedGraph();
    }

    private static int stepsToGoal(Iterator<UnweightedNode<String, String>> it, String goal) {
        int steps = 0;
        while (it.hasNext()) {
            steps++;
            if (it.next().state().equals(goal)) return steps;
        }
        throw new AssertionError("Goal not found");
    }

    @Test
    public void testPruneRevisitedStatesAvoidsExponentialPaths() {
        HipsterDirectedGraph<String, String> graph = diamonds(10);
        int plain = stepsToGoal(Hipster.createIterativeDeepeningSearch(
                GraphSearchProblem.startingFrom("S").in(graph).build()).iterator(), "c10");
        IterativeDeepeningSearch<String, String, UnweightedNode<String, String>> pruning =
                Hipster.createIterativeDeepeningSearch(GraphSearchProblem.startingFrom("S").in(graph).build(),
                        Integer.MAX_VALUE, true);
        int pruned = stepsToGoal(pruning.iterator(), "c10");
        // Without pruning, the last iterations visit the 2^10 paths through the diamonds
        assertTrue("plain=" + plain, plain > 2000);
        // With pruning, each iteration visits each state once (at most 31 states, 21 iterations)
        assertTrue("pruned=" + pruned, pruned < 21 * 31);
        // Both find a path with the fewest steps (20)
        UnweightedNode<String, String> goal = pruning.search("c10").getGoalNode();
        assertEquals(21, goal.pathSize());
    }

    @Test
    public void testPruneRevisitedStatesFindsShallowestGoal() {
        // B is first reached at depth 2 (S-A-B) and later at depth 1 (S-B); the shallower
        // visit must be expanded again to reach G within the limit
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("S").to("A").withEdge("1")
                        .connect("A").to("B").withEdge("2")
                        .connect("S").to("B").withEdge("3")
                        .connect("B").to("G").withEdge("4")
                        .createDirectedGraph();
        UnweightedNode<String, String> goal = Hipster.createIterativeDeepeningSearch(
                GraphSearchProblem.startingFrom("S").in(graph).build(), Integer.MAX_VALUE, true)
                .search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "B", "G"), Algorithm.recoverStatePath(goal));
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeMaximumDepth() {
        Hipster.createIterativeDeepeningSearch(GraphSearchProblem.startingFrom("A").in(tree()).build(), -1, false);
    }
}
