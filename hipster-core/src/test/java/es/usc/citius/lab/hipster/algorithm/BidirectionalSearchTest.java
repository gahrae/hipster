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
import es.usc.citius.hipster.algorithm.BidirectionalSearch;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.graph.HipsterGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;
import java.util.Iterator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link BidirectionalSearch}.
 */
public class BidirectionalSearchTest {

    private static <S> WeightedNode<Double, S, Double> last(Iterator<WeightedNode<Double, S, Double>> it) {
        WeightedNode<Double, S, Double> node = null;
        while (it.hasNext()) {
            node = it.next();
        }
        return node;
    }

    @Test
    public void testRomaniaOptimalPath() {
        SearchComponents<Double, City, Double> components = GraphSearchProblem.startingFrom(City.Arad)
                .goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges().components();
        WeightedNode<Double, City, Double> goal = last(Hipster.createBidirectionalSearch(components).iterator());
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(goal));
        assertEquals(418d, goal.getCost(), 0d);
        // Works with the search method too
        WeightedNode<Double, City, Double> found = Hipster.createBidirectionalSearch(components).search(City.Bucharest).getGoalNode();
        assertEquals(418d, found.getCost(), 0d);
    }

    @Test
    public void testRomaniaAllPairsMatchDijkstra() {
        HipsterGraph<City, Double> graph = RomanianProblem.graph();
        for (City from : City.values()) {
            for (City to : City.values()) {
                double dijkstra = Hipster.createDijkstra(GraphSearchProblem.startingFrom(from).in(graph)
                        .takeCostsFromEdges().build()).search(to).getGoalNode().getCost();
                WeightedNode<Double, City, Double> goal = last(Hipster.createBidirectionalSearch(
                        GraphSearchProblem.startingFrom(from).goalAt(to).in(graph).takeCostsFromEdges().components()).iterator());
                assertEquals(from + " to " + to, to, goal.state());
                assertEquals(from + " to " + to, dijkstra, goal.getCost(), 1e-9);
            }
        }
    }

    @Test
    public void testDirectedGraphUsesIncomingEdges() {
        // C -> B exists, but B -> C does not: there is no path from A to C
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(10d)
                .connect("C").to("B").withEdge(1d)
                .createDirectedGraph();
        WeightedNode<Double, String, Double> last = last(Hipster.createBidirectionalSearch(
                GraphSearchProblem.startingFrom("A").goalAt("C").in(graph).takeCostsFromEdges().components()).iterator());
        assertFalse(last != null && last.state().equals("C") && last.previousNode() != null);
    }

    @Test
    public void testDirectedGraphPath() {
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(1d)
                .connect("B").to("C").withEdge(1d)
                .connect("A").to("C").withEdge(5d)
                .connect("C").to("D").withEdge(1d)
                .connect("D").to("A").withEdge(1d)
                .createDirectedGraph();
        WeightedNode<Double, String, Double> goal = last(Hipster.createBidirectionalSearch(
                GraphSearchProblem.startingFrom("A").goalAt("D").in(graph).takeCostsFromEdges().components()).iterator());
        assertEquals(Arrays.asList("A", "B", "C", "D"), Algorithm.recoverStatePath(goal));
        assertEquals(3d, goal.getCost(), 0d);
    }

    @Test
    public void testInitialStateIsGoal() {
        WeightedNode<Double, City, Double> goal = last(Hipster.createBidirectionalSearch(GraphSearchProblem
                .startingFrom(City.Arad).goalAt(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges().components()).iterator());
        assertEquals(Arrays.asList(City.Arad), Algorithm.recoverStatePath(goal));
        assertEquals(0d, goal.getCost(), 0d);
    }

    @Test
    public void testExpandsFewerNodesThanDijkstraInGrid() {
        // 41x41 grid with unit costs, from the middle of the left side to the middle of the right side
        GraphBuilder<String, Double> builder = GraphBuilder.<String, Double>create();
        int n = 41;
        for (int x = 0; x < n; x++) {
            for (int y = 0; y < n; y++) {
                if (x + 1 < n) builder.connect(x + "," + y).to((x + 1) + "," + y).withEdge(1d);
                if (y + 1 < n) builder.connect(x + "," + y).to(x + "," + (y + 1)).withEdge(1d);
            }
        }
        HipsterGraph<String, Double> grid = builder.createUndirectedGraph();
        String from = "0,20";
        String to = "40,20";

        int dijkstraExpanded = Hipster.createDijkstra(GraphSearchProblem.startingFrom(from).in(grid)
                .takeCostsFromEdges().build()).search(to).getIterations();
        BidirectionalSearch<Double, String, Double>.Iterator it = Hipster.createBidirectionalSearch(
                GraphSearchProblem.startingFrom(from).goalAt(to).in(grid).takeCostsFromEdges().components()).iterator();
        WeightedNode<Double, String, Double> goal = last(it);
        assertEquals(40d, goal.getCost(), 0d);
        int expanded = it.getForwardExpanded() + it.getBackwardExpanded();
        assertTrue("bidirectional=" + expanded + ", dijkstra=" + dijkstraExpanded, expanded < dijkstraExpanded);
        assertTrue(it.getForwardExpanded() > 0 && it.getBackwardExpanded() > 0);
    }
}
