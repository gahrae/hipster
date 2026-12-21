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
import es.usc.citius.hipster.algorithm.Dijkstra;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link Dijkstra}, in particular that it ignores the heuristic of the problem.
 */
public class DijkstraTest {

    /**
     * Two paths from S to G:
     * S -1-> A -10-> G (cost 11) and S -2-> B -2-> G (cost 4).
     * The heuristic overestimates the cost from B (100 instead of 2), so it points
     * the search to the expensive path through A.
     */
    private static HipsterDirectedGraph<String, Double> graph() {
        return GraphBuilder.<String, Double>create()
                .connect("S").to("A").withEdge(1d)
                .connect("A").to("G").withEdge(10d)
                .connect("S").to("B").withEdge(2d)
                .connect("B").to("G").withEdge(2d)
                .createDirectedGraph();
    }

    private static final HeuristicFunction<String, Double> MISLEADING_HEURISTIC = new HeuristicFunction<String, Double>() {
        @Override
        public Double estimate(String state) {
            return state.equals("B") ? 100d : 0d;
        }
    };

    private static SearchProblem<Double, String, WeightedNode<Double, String, Double>> problemWithHeuristic() {
        return GraphSearchProblem.startingFrom("S").in(graph()).takeCostsFromEdges()
                .useHeuristicFunction(MISLEADING_HEURISTIC).build();
    }

    private static SearchProblem<Double, String, WeightedNode<Double, String, Double>> problemWithoutHeuristic() {
        return GraphSearchProblem.startingFrom("S").in(graph()).takeCostsFromEdges().build();
    }

    private static <N extends WeightedNode<?, String, Double>> List<String> expansionOrder(Iterator<N> it) {
        List<String> states = new ArrayList<String>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        return states;
    }

    @Test
    public void testCreateDijkstraReturnsDijkstra() {
        assertTrue(Hipster.createDijkstra(problemWithHeuristic()) instanceof Dijkstra);
    }

    @Test
    public void testDijkstraIgnoresMisleadingHeuristic() {
        WeightedNode<Double, String, Double> goal =
                Hipster.createDijkstra(problemWithHeuristic()).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "B", "G"), Algorithm.recoverStatePath(goal));
        assertEquals(4d, goal.getCost(), 0d);
    }

    @Test
    public void testAStarFollowsMisleadingHeuristic() {
        // Shows the difference with Dijkstra: A* trusts the (inadmissible) heuristic
        WeightedNode<Double, String, Double> goal =
                Hipster.createAStar(problemWithHeuristic()).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "A", "G"), Algorithm.recoverStatePath(goal));
        assertEquals(11d, goal.getCost(), 0d);
    }

    @Test
    public void testNodesExpandedInOrderOfCost() {
        Iterator<WeightedNode<Double, String, Double>> it = Hipster.createDijkstra(problemWithHeuristic()).iterator();
        List<String> states = new ArrayList<String>();
        List<Double> costs = new ArrayList<Double>();
        while (it.hasNext()) {
            WeightedNode<Double, String, Double> node = it.next();
            states.add(node.state());
            costs.add(node.getCost());
        }
        assertEquals(Arrays.asList("S", "A", "B", "G"), states);
        assertEquals(Arrays.asList(0d, 1d, 2d, 4d), costs);
    }

    @Test
    public void testSameExpansionOrderWithAndWithoutHeuristic() {
        assertEquals(
                expansionOrder(Hipster.createDijkstra(problemWithoutHeuristic()).iterator()),
                expansionOrder(Hipster.createDijkstra(problemWithHeuristic()).iterator()));
    }

    @Test
    public void testRomaniaWithHeuristicExpandsByCost() {
        // With the (admissible) Romania heuristic, Dijkstra must still expand every
        // city cheaper than Bucharest (418), in order of cost, unlike A*.
        SearchProblem<Double, City, WeightedNode<Double, City, Double>> withHeuristic =
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                        .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
        SearchProblem<Double, City, WeightedNode<Double, City, Double>> withoutHeuristic =
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges().build();

        List<City> order = new ArrayList<City>();
        double previousCost = 0d;
        Iterator<WeightedNode<Double, City, Double>> it = Hipster.createDijkstra(withHeuristic).iterator();
        while (it.hasNext()) {
            WeightedNode<Double, City, Double> node = it.next();
            assertTrue("Costs must not decrease", node.getCost() >= previousCost);
            previousCost = node.getCost();
            order.add(node.state());
            if (node.state() == City.Bucharest) {
                assertEquals(418d, node.getCost(), 0d);
                break;
            }
        }

        List<City> orderWithoutHeuristic = new ArrayList<City>();
        Iterator<WeightedNode<Double, City, Double>> it2 = Hipster.createDijkstra(withoutHeuristic).iterator();
        while (it2.hasNext()) {
            City city = it2.next().state();
            orderWithoutHeuristic.add(city);
            if (city == City.Bucharest) break;
        }
        assertEquals(orderWithoutHeuristic, order);

        // A* with the same heuristic expands fewer cities before reaching Bucharest
        int astarExpanded = 0;
        Iterator<WeightedNode<Double, City, Double>> it3 = Hipster.createAStar(withHeuristic).iterator();
        while (it3.hasNext()) {
            astarExpanded++;
            if (it3.next().state() == City.Bucharest) break;
        }
        assertTrue(astarExpanded < order.size());
    }
}
