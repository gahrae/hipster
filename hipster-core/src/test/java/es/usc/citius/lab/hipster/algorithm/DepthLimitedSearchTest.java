/*
 * Copyright 2015 Centro de Investigación en Tecnoloxías da Información (CITIUS),
 * University of Santiago de Compostela (USC).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package es.usc.citius.lab.hipster.algorithm;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.DepthLimitedSearch;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.UnweightedNode;
import es.usc.citius.hipster.model.impl.WeightedNode;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link DepthLimitedSearch}.
 *
 * @author Gabriella Zekany
 */
public class DepthLimitedSearchTest {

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

    private static DepthLimitedSearch<String, String, UnweightedNode<String, String>> dls(
            HipsterDirectedGraph<String, String> graph, String start, String goal, int depth) {
        return Hipster.createDepthLimitedSearch(
                GraphSearchProblem.startingFrom(start).goalAt(goal).in(graph).build(), depth);
    }

    private static <N extends es.usc.citius.hipster.model.Node<?, String, N>> List<String> visitedStates(Iterator<N> it) {
        List<String> states = new ArrayList<String>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        return states;
    }

    @Test
    public void testIteratorRespectsDepthLimit() {
        HipsterDirectedGraph<String, String> tree = tree();
        assertEquals(Arrays.asList("A"),
                visitedStates(dls(tree, "A", "O", 0).iterator()));
        assertEquals(Arrays.asList("A", "B", "C"),
                visitedStates(dls(tree, "A", "O", 1).iterator()));
        assertEquals(Arrays.asList("A", "B", "D", "E", "C", "F", "G"),
                visitedStates(dls(tree, "A", "O", 2).iterator()));
        // With a limit equal to the depth of the tree, the order is the same as DFS
        assertEquals(Arrays.asList("A", "B", "D", "H", "I", "E", "J", "K", "C", "F", "L", "M", "G", "N", "O"),
                visitedStates(dls(tree, "A", "O", 3).iterator()));
        assertEquals(Arrays.asList("A", "B", "D", "H", "I", "E", "J", "K", "C", "F", "L", "M", "G", "N", "O"),
                visitedStates(dls(tree, "A", "O", 10).iterator()));
    }

    @Test
    public void testSearchListenerReceivesVisitedNodes() {
        final List<String> states = new ArrayList<String>();
        dls(tree(), "A", "O", 2).search(new Algorithm.SearchListener<UnweightedNode<String, String>>() {
            @Override
            public void handle(UnweightedNode<String, String> node) {
                states.add(node.state());
            }
        });
        assertEquals(Arrays.asList("A", "B", "D", "E", "C", "F", "G"), states);
    }

    @Test
    public void testSearchByGoalState() {
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "A", "O", 3);
        Algorithm<String, String, UnweightedNode<String, String>>.SearchResult result = search.search("O");
        assertEquals("O", result.getGoalNode().state());
        assertEquals(Arrays.asList("A", "C", "G", "O"), result.getOptimalPaths().get(0));
    }

    @Test
    public void testExecuteFindsGoalAtMaximumDepth() {
        // The goal is the last node visited, after many nodes have been expanded:
        // the limit must apply to the depth, not to the number of expanded nodes.
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "A", "O", 3);
        assertTrue(search.execute());
        assertEquals(Arrays.asList("A", "C", "G", "O"), search.getPath());
        assertEquals("O", search.getGoalNode().state());
        assertEquals(3, search.getMaximumDepth());
    }

    @Test
    public void testExecuteGoalBeyondDepthLimit() {
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "A", "O", 2);
        assertFalse(search.execute());
        assertNull(search.getGoalNode());
        assertEquals(Collections.emptyList(), search.getPath());
        assertTrue(search.isCutoff());
    }

    @Test
    public void testExecuteNoCutoffWhenSearchSpaceIsExhausted() {
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "A", "Z", 4);
        assertFalse(search.execute());
        assertFalse(search.isCutoff());
    }

    @Test
    public void testExecuteSubtree() {
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "C", "N", 2);
        assertTrue(search.execute());
        assertEquals(Arrays.asList("C", "G", "N"), search.getPath());
    }

    @Test
    public void testInitialStateIsGoal() {
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(tree(), "A", "A", 0);
        assertTrue(search.execute());
        assertEquals(Arrays.asList("A"), search.getPath());
    }

    @Test
    public void testGraphWithCycles() {
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("A").to("C").withEdge("2")
                        .connect("B").to("D").withEdge("3")
                        .connect("B").to("E").withEdge("4")
                        .connect("E").to("C").withEdge("5")
                        .connect("C").to("A").withEdge("6")
                        .createDirectedGraph();
        // C is reached twice (A-B-E-C and A-C), but the cycle back to A is never followed
        assertEquals(Arrays.asList("A", "B", "D", "E", "C", "C"),
                visitedStates(dls(graph, "A", "E", 10).iterator()));

        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(graph, "A", "E", 10);
        assertTrue(search.execute());
        assertEquals(Arrays.asList("A", "B", "E"), search.getPath());
    }

    @Test
    public void testStateReachedLaterThroughShallowerPath() {
        // C is first reached at depth 2 (A-B-C), where it cannot be expanded,
        // and then at depth 1 (A-C), from where D is reachable within the limit.
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("B").to("C").withEdge("2")
                        .connect("A").to("C").withEdge("3")
                        .connect("C").to("D").withEdge("4")
                        .createDirectedGraph();
        assertEquals(Arrays.asList("A", "B", "C", "C", "D"),
                visitedStates(dls(graph, "A", "D", 2).iterator()));

        DepthLimitedSearch<String, String, UnweightedNode<String, String>> search = dls(graph, "A", "D", 2);
        assertTrue(search.execute());
        assertEquals(Arrays.asList("A", "C", "D"), search.getPath());
    }

    @Test
    public void testPruneRevisitedStates() {
        // D is reachable through B and C; with pruning it is only visited once
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("A").to("C").withEdge("2")
                        .connect("B").to("D").withEdge("3")
                        .connect("C").to("D").withEdge("4")
                        .createDirectedGraph();
        assertEquals(Arrays.asList("A", "B", "D", "C", "D"),
                visitedStates(dls(graph, "A", "D", 5).iterator()));
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> pruning =
                new DepthLimitedSearch<String, String, UnweightedNode<String, String>>(
                        GraphSearchProblem.startingFrom("A").in(graph).build().getInitialNode(), null,
                        GraphSearchProblem.startingFrom("A").in(graph).build().getExpander(), 5, true);
        assertTrue(pruning.isPruneRevisitedStates());
        assertEquals(Arrays.asList("A", "B", "D", "C"), visitedStates(pruning.iterator()));
    }

    @Test
    public void testPruneRevisitedStatesExpandsShallowerVisit() {
        // Same graph as testStateReachedLaterThroughShallowerPath: the second visit to C is
        // shallower, so it is not pruned
        HipsterDirectedGraph<String, String> graph =
                GraphBuilder.<String, String>create()
                        .connect("A").to("B").withEdge("1")
                        .connect("B").to("C").withEdge("2")
                        .connect("A").to("C").withEdge("3")
                        .connect("C").to("D").withEdge("4")
                        .createDirectedGraph();
        DepthLimitedSearch<String, String, UnweightedNode<String, String>> pruning =
                new DepthLimitedSearch<String, String, UnweightedNode<String, String>>(
                        GraphSearchProblem.startingFrom("A").in(graph).build().getInitialNode(), null,
                        GraphSearchProblem.startingFrom("A").in(graph).build().getExpander(), 2, true);
        assertEquals(Arrays.asList("A", "B", "C", "C", "D"), visitedStates(pruning.iterator()));
    }

    @Test
    public void testWeightedProblem() {
        HipsterDirectedGraph<String, Double> graph =
                GraphBuilder.<String, Double>create()
                        .connect("A").to("B").withEdge(1d)
                        .connect("A").to("C").withEdge(2d)
                        .connect("B").to("D").withEdge(3d)
                        .connect("C").to("E").withEdge(4d)
                        .createDirectedGraph();
        DepthLimitedSearch<Double, String, WeightedNode<Double, String, Double>> search =
                Hipster.createDepthLimitedSearch(
                        GraphSearchProblem.startingFrom("A").in(graph).takeCostsFromEdges().build(), 2);
        WeightedNode<Double, String, Double> goal = search.search("E").getGoalNode();
        assertEquals("E", goal.state());
        assertEquals(Arrays.asList("A", "C", "E"), Algorithm.recoverStatePath(goal));
        assertEquals(6d, goal.getCost(), 0d);
    }

    @Test(expected = IllegalStateException.class)
    public void testExecuteWithoutGoalState() {
        HipsterDirectedGraph<String, Double> graph =
                GraphBuilder.<String, Double>create()
                        .connect("A").to("B").withEdge(1d)
                        .createDirectedGraph();
        Hipster.createDepthLimitedSearch(
                GraphSearchProblem.startingFrom("A").in(graph).takeCostsFromEdges().build(), 2).execute();
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeDepth() {
        dls(tree(), "A", "O", -1);
    }
}
