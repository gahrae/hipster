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
import es.usc.citius.hipster.algorithm.GreedyBestFirstSearch;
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

/**
 * Tests for {@link GreedyBestFirstSearch}.
 */
public class GreedyBestFirstSearchTest {

    /**
     * Two paths from S to G: S -1-> A -10-> G (cost 11) and S -2-> B -2-> G (cost 4).
     * The heuristic is admissible (it never overestimates), but A looks closer to G than B.
     */
    private static SearchProblem<Double, String, WeightedNode<Double, String, Double>> problem() {
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("S").to("A").withEdge(1d)
                .connect("A").to("G").withEdge(10d)
                .connect("S").to("B").withEdge(2d)
                .connect("B").to("G").withEdge(2d)
                .createDirectedGraph();
        final Map<String, Double> h = new HashMap<String, Double>();
        h.put("S", 4d);
        h.put("A", 1d);
        h.put("B", 2d);
        h.put("G", 0d);
        return GraphSearchProblem.startingFrom("S").in(graph).takeCostsFromEdges()
                .useHeuristicFunction(new HeuristicFunction<String, Double>() {
                    @Override
                    public Double estimate(String state) {
                        return h.get(state);
                    }
                }).build();
    }

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania() {
        return GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    @Test
    public void testFollowsHeuristicIgnoringCost() {
        WeightedNode<Double, String, Double> goal =
                Hipster.createGreedyBestFirstSearch(problem()).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "A", "G"), Algorithm.recoverStatePath(goal));
        assertEquals(11d, goal.getCost(), 0d);
    }

    @Test
    public void testAStarFindsCheaperPathWithSameHeuristic() {
        // Shows the difference with A*, which also uses the cost of the path
        WeightedNode<Double, String, Double> goal =
                Hipster.createAStar(problem()).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "B", "G"), Algorithm.recoverStatePath(goal));
        assertEquals(4d, goal.getCost(), 0d);
    }

    @Test
    public void testRomaniaExpansionOrder() {
        // Classic result: greedy search goes Arad-Sibiu-Fagaras-Bucharest (cost 450),
        // expanding only the cities on that path, while the optimal path costs 418
        Iterator<WeightedNode<Double, City, Double>> it = Hipster.createGreedyBestFirstSearch(romania()).iterator();
        List<City> expanded = new ArrayList<City>();
        WeightedNode<Double, City, Double> node;
        do {
            node = it.next();
            expanded.add(node.state());
        } while (node.state() != City.Bucharest);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), expanded);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), Algorithm.recoverStatePath(node));
        assertEquals(450d, node.getCost(), 0d);
    }

    @Test
    public void testEachStateExpandedOnce() {
        Iterator<WeightedNode<Double, City, Double>> it = Hipster.createGreedyBestFirstSearch(romania()).iterator();
        List<City> expanded = new ArrayList<City>();
        while (it.hasNext()) {
            expanded.add(it.next().state());
        }
        assertEquals(City.values().length, expanded.size());
        assertEquals(City.values().length, new java.util.HashSet<City>(expanded).size());
    }
}
