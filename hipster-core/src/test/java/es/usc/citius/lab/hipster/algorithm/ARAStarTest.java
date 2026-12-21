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

import es.usc.citius.hipster.algorithm.ARAStar;
import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link ARAStar}.
 */
public class ARAStarTest {
    private static final double OPTIMAL = 418d;

    private static SearchComponents<Double, City, Double> romania() {
        return GraphSearchProblem.startingFrom(City.Arad).goalAt(City.Bucharest).in(RomanianProblem.graph())
                .takeCostsFromEdges().useHeuristicFunction(RomanianProblem.heuristicFunction()).components();
    }

    private static List<WeightedNode<Double, City, Double>> solutions(ARAStar<Double, City, Double> search) {
        ARAStar<Double, City, Double>.Iterator it = search.iterator();
        List<WeightedNode<Double, City, Double>> goals = new ArrayList<WeightedNode<Double, City, Double>>();
        while (it.hasNext()) {
            WeightedNode<Double, City, Double> node = it.next();
            if (node.state() == City.Bucharest) goals.add(node);
        }
        assertEquals(goals, it.getSolutions());
        assertEquals(1d, it.getEpsilon(), 0d);
        return goals;
    }

    @Test
    public void testSolutionsImproveUntilOptimal() {
        List<WeightedNode<Double, City, Double>> goals = solutions(Hipster.createARAStar(romania(), 5d, 1d));
        // One solution per search (epsilon 5, 4, 3, 2, 1)
        assertEquals(5, goals.size());
        // First solution: quick but suboptimal (Arad-Sibiu-Fagaras-Bucharest)
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest),
                Algorithm.recoverStatePath(goals.get(0)));
        assertEquals(450d, goals.get(0).getCost(), 0d);
        // Costs never increase, and each is within its bound
        double[] epsilons = {5, 4, 3, 2, 1};
        for (int i = 0; i < goals.size(); i++) {
            assertTrue(goals.get(i).getCost() <= epsilons[i] * OPTIMAL);
            if (i > 0) assertTrue(goals.get(i).getCost() <= goals.get(i - 1).getCost());
        }
        // Last solution: optimal
        WeightedNode<Double, City, Double> last = goals.get(goals.size() - 1);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(last));
        assertEquals(OPTIMAL, last.getCost(), 0d);
    }

    @Test
    public void testSearchMethodReturnsFirstSolution() {
        WeightedNode<Double, City, Double> first =
                Hipster.createARAStar(romania(), 5d, 1d).search(City.Bucharest).getGoalNode();
        assertEquals(450d, first.getCost(), 0d);
    }

    @Test
    public void testEpsilonOneIsAStar() {
        List<WeightedNode<Double, City, Double>> goals = solutions(Hipster.createARAStar(romania(), 1d, 1d));
        assertEquals(1, goals.size());
        assertEquals(OPTIMAL, goals.get(0).getCost(), 0d);
    }

    @Test
    public void testReusesWorkBetweenSearches() {
        // ARA* expands fewer states in total than running weighted A* from scratch for each epsilon
        ARAStar<Double, City, Double>.Iterator it = Hipster.createARAStar(romania(), 5d, 1d).iterator();
        int araExpanded = 0;
        while (it.hasNext()) {
            if (it.next().state() != City.Bucharest) araExpanded++;
        }
        int scratch = 0;
        for (double epsilon : new double[]{5, 4, 3, 2, 1}) {
            ARAStar<Double, City, Double>.Iterator single = Hipster.createARAStar(romania(), epsilon, 100d).iterator();
            // A single search per run: with epsilon > 1 the decrement makes the next epsilon 1, so stop at the first solution
            while (single.hasNext()) {
                if (single.next().state() == City.Bucharest) break;
                scratch++;
            }
        }
        assertTrue("ARA*=" + araExpanded + ", from scratch=" + scratch, araExpanded < scratch);
    }

    @Test
    public void testUnreachableGoal() {
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(1d)
                .connect("C").to("B").withEdge(1d)
                .createDirectedGraph();
        ARAStar<Double, String, Double>.Iterator it = Hipster.createARAStar(GraphSearchProblem.startingFrom("A")
                .goalAt("C").in(graph).takeCostsFromEdges().components(), 3d, 1d).iterator();
        while (it.hasNext()) {
            assertTrue(!it.next().state().equals("C"));
        }
        assertTrue(it.getSolutions().isEmpty());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidEpsilon() {
        Hipster.createARAStar(romania(), 0.5d, 1d);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidDecrement() {
        Hipster.createARAStar(romania(), 2d, 0d);
    }
}
