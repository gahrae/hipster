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
import es.usc.citius.hipster.algorithm.BeamSearch;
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
import static org.junit.Assert.assertFalse;

/**
 * Tests for {@link BeamSearch}.
 */
public class BeamSearchTest {

    /**
     * S has three successors (A, B, C) with heuristic 1, 2 and 3. Each has one successor
     * (A1, B1, C1). The goal G is only reachable from C1.
     */
    private static SearchProblem<Double, String, WeightedNode<Double, String, Double>> problem() {
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("S").to("A").withEdge(1d)
                .connect("S").to("B").withEdge(1d)
                .connect("S").to("C").withEdge(1d)
                .connect("A").to("A1").withEdge(1d)
                .connect("B").to("B1").withEdge(1d)
                .connect("C").to("C1").withEdge(1d)
                .connect("C1").to("G").withEdge(1d)
                .createDirectedGraph();
        final Map<String, Double> h = new HashMap<String, Double>();
        h.put("S", 3d); h.put("A", 1d); h.put("B", 2d); h.put("C", 3d);
        h.put("A1", 1d); h.put("B1", 2d); h.put("C1", 1d); h.put("G", 0d);
        return GraphSearchProblem.startingFrom("S").in(graph).takeCostsFromEdges()
                .useHeuristicFunction(new HeuristicFunction<String, Double>() {
                    @Override
                    public Double estimate(String state) {
                        return h.get(state);
                    }
                }).build();
    }

    private static List<String> visited(Iterator<WeightedNode<Double, String, Double>> it) {
        List<String> states = new ArrayList<String>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        return states;
    }

    @Test
    public void testKeepsBestNodesOfEachLevel() {
        // Width 2: level 1 keeps A and B (lowest heuristic), so C and the goal are discarded
        assertEquals(Arrays.asList("S", "A", "B", "A1", "B1"),
                visited(Hipster.createBeamSearch(problem(), 2).iterator()));
    }

    @Test
    public void testGoalNotFoundWithNarrowBeam() {
        WeightedNode<Double, String, Double> last = Hipster.createBeamSearch(problem(), 2).search("G").getGoalNode();
        assertFalse(last.state().equals("G"));
    }

    @Test
    public void testWideBeamIsBreadthFirst() {
        // Each level is sorted by heuristic: C1 (1) comes before B1 (2)
        assertEquals(Arrays.asList("S", "A", "B", "C", "A1", "C1", "B1", "G"),
                visited(Hipster.createBeamSearch(problem(), 100).iterator()));
        WeightedNode<Double, String, Double> goal = Hipster.createBeamSearch(problem(), 3).search("G").getGoalNode();
        assertEquals(Arrays.asList("S", "C", "C1", "G"), Algorithm.recoverStatePath(goal));
    }

    @Test
    public void testDepthOfLevels() {
        BeamSearch<Double, String, Double, WeightedNode<Double, String, Double>>.Iterator it =
                Hipster.createBeamSearch(problem(), 3).iterator();
        while (it.hasNext()) {
            if (it.next().state().equals("C1")) break;
        }
        assertEquals(2, it.getDepth());
    }

    @Test
    public void testRomania() {
        SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania =
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                        .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
        // Width 1 follows the most promising city, like greedy search
        WeightedNode<Double, City, Double> goal = Hipster.createBeamSearch(romania, 1).search(City.Bucharest).getGoalNode();
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), Algorithm.recoverStatePath(goal));
        assertEquals(1, Hipster.createBeamSearch(romania, 1).getBeamWidth());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidBeamWidth() {
        Hipster.createBeamSearch(problem(), 0);
    }
}
