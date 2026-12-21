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
import es.usc.citius.hipster.algorithm.IDAStar;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link IDAStar}: cycles and the pruning of revisited states.
 */
public class IDAStarTest {

    private static <S> WeightedNode<Double, S, Double> searchCountingSteps(
            Iterator<WeightedNode<Double, S, Double>> it, S goal, int[] steps) {
        while (it.hasNext()) {
            steps[0]++;
            WeightedNode<Double, S, Double> node = it.next();
            if (node.state().equals(goal)) return node;
        }
        throw new AssertionError("Goal not found");
    }

    @Test
    public void testNeverFollowsCycles() {
        // Without heuristic, the cost bound allows going back and forth between cities
        // (Arad-Zerind-Arad costs 150 < 418), which IDA* must not do
        SearchProblem<Double, City, WeightedNode<Double, City, Double>> problem =
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges().build();
        Iterator<WeightedNode<Double, City, Double>> it = Hipster.createIDAStar(problem).iterator();
        WeightedNode<Double, City, Double> node;
        do {
            node = it.next();
            List<City> path = Algorithm.recoverStatePath(node);
            assertEquals("Repeated state in " + path, path.size(), new HashSet<City>(path).size());
        } while (node.state() != City.Bucharest);
        assertEquals(418d, node.getCost(), 0d);
    }

    /**
     * Chain of "diamonds": S -> a1|b1 -> c1 -> a2|b2 -> c2 -> ... -> cN, all edges cost 1.
     * There are 2^N paths from S to cN, but only 3N + 1 states.
     */
    private static HipsterDirectedGraph<String, Double> diamonds(int n) {
        GraphBuilder<String, Double> builder = GraphBuilder.<String, Double>create();
        String previous = "S";
        for (int i = 1; i <= n; i++) {
            builder.connect(previous).to("a" + i).withEdge(1d);
            builder.connect(previous).to("b" + i).withEdge(1d);
            builder.connect("a" + i).to("c" + i).withEdge(1d);
            builder.connect("b" + i).to("c" + i).withEdge(1d);
            previous = "c" + i;
        }
        return builder.createDirectedGraph();
    }

    @Test
    public void testPruneRevisitedStatesAvoidsExponentialPaths() {
        SearchProblem<Double, String, WeightedNode<Double, String, Double>> problem =
                GraphSearchProblem.startingFrom("S").in(diamonds(10)).takeCostsFromEdges().build();
        int[] plainSteps = {0};
        WeightedNode<Double, String, Double> plain =
                searchCountingSteps(Hipster.createIDAStar(problem).iterator(), "c10", plainSteps);
        int[] prunedSteps = {0};
        IDAStar<Double, String, Double, WeightedNode<Double, String, Double>> pruning = Hipster.createIDAStar(problem, true);
        assertTrue(pruning.isPruneRevisitedStates());
        WeightedNode<Double, String, Double> pruned = searchCountingSteps(pruning.iterator(), "c10", prunedSteps);
        assertEquals(20d, plain.getCost(), 0d);
        assertEquals(20d, pruned.getCost(), 0d);
        assertTrue("plain=" + plainSteps[0], plainSteps[0] > 2000);
        // 21 iterations (bounds 0..20) visiting each of the 31 states at most once
        assertTrue("pruned=" + prunedSteps[0], prunedSteps[0] <= 21 * 31);
    }

    @Test
    public void testPruneRevisitedStatesKeepsOptimality() {
        // B is first reached through the expensive edge S-B (cost 5) and later through
        // S-A-B (cost 2): the cheaper visit must not be pruned
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("S").to("B").withEdge(5d)
                .connect("S").to("A").withEdge(1d)
                .connect("A").to("B").withEdge(1d)
                .connect("B").to("G").withEdge(1d)
                .createDirectedGraph();
        SearchProblem<Double, String, WeightedNode<Double, String, Double>> problem =
                GraphSearchProblem.startingFrom("S").in(graph).takeCostsFromEdges().build();
        WeightedNode<Double, String, Double> goal = Hipster.createIDAStar(problem, true).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "A", "B", "G"), Algorithm.recoverStatePath(goal));
        assertEquals(3d, goal.getCost(), 0d);
    }

    @Test
    public void testPruneRevisitedStatesRomania() {
        SearchProblem<Double, City, WeightedNode<Double, City, Double>> problem =
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                        .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
        WeightedNode<Double, City, Double> goal = Hipster.createIDAStar(problem, true).search(City.Bucharest).getGoalNode();
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(goal));
        assertEquals(418d, goal.getCost(), 0d);
    }
}
