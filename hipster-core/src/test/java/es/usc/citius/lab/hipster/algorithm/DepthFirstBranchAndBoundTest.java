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

import es.usc.citius.hipster.algorithm.DepthFirstBranchAndBound;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link DepthFirstBranchAndBound}.
 */
public class DepthFirstBranchAndBoundTest {

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania(City from) {
        return GraphSearchProblem.startingFrom(from).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    @Test
    public void testOptimalFromEveryCity() {
        for (boolean prune : new boolean[]{false, true}) {
            for (City from : City.values()) {
                double dijkstra = Hipster.createDijkstra(romania(from)).search(City.Bucharest).getGoalNode().getCost();
                WeightedNode<Double, City, Double> best =
                        Hipster.createDepthFirstBranchAndBound(romania(from), City.Bucharest, prune).solve();
                assertEquals(from + " " + prune, dijkstra, best.getCost(), 1e-9);
            }
        }
    }

    @Test
    public void testSolutionsImprove() {
        DepthFirstBranchAndBound<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createDepthFirstBranchAndBound(romania(City.Arad), City.Bucharest).iterator();
        while (it.hasNext()) it.next();
        List<WeightedNode<Double, City, Double>> solutions = it.getSolutions();
        assertTrue(!solutions.isEmpty());
        for (int i = 1; i < solutions.size(); i++) {
            assertTrue(solutions.get(i).getCost() < solutions.get(i - 1).getCost());
        }
        assertEquals(418d, it.getBestSolution().getCost(), 0d);
    }

    @Test
    public void testRandomGraphsAgainstDijkstra() {
        Random random = new Random(7);
        for (int i = 0; i < 300; i++) {
            HipsterDirectedGraph<Integer, Double> g = RandomGraphs.graph(random, 3 + random.nextInt(8), 0.3);
            int goal = random.nextInt(3);
            Double expected = RandomGraphs.dijkstra(g, goal);
            for (boolean prune : new boolean[]{false, true}) {
                WeightedNode<Double, Integer, Double> best =
                        Hipster.createDepthFirstBranchAndBound(RandomGraphs.problem(g), goal, prune).solve();
                if (expected == null) {
                    assertNull(best);
                } else {
                    assertEquals("graph " + i, expected, best.getCost(), 1e-9);
                }
            }
        }
    }

    /** A small travelling salesman problem: states are partial tours, the goal is any complete tour. */
    @Test
    public void testTravellingSalesman() {
        final double[][] d = {
                {0, 2, 9, 10, 7},
                {1, 0, 6, 4, 3},
                {15, 7, 0, 8, 3},
                {6, 3, 12, 0, 11},
                {9, 7, 5, 6, 0}};
        final int n = d.length;
        SearchProblem<Void, List<Integer>, WeightedNode<Void, List<Integer>, Double>> p = ProblemBuilder.create()
                .initialState((List<Integer>) new ArrayList<Integer>(java.util.Collections.singletonList(0)))
                .defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<List<Integer>>() {
                    @Override
                    public Iterable<List<Integer>> successorsOf(List<Integer> tour) {
                        List<List<Integer>> next = new ArrayList<List<Integer>>();
                        if (tour.size() == n + 1) return next;
                        if (tour.size() == n) {
                            List<Integer> closed = new ArrayList<Integer>(tour);
                            closed.add(0);
                            next.add(closed);
                            return next;
                        }
                        for (int c = 1; c < n; c++) {
                            if (!tour.contains(c)) {
                                List<Integer> t = new ArrayList<Integer>(tour);
                                t.add(c);
                                next.add(t);
                            }
                        }
                        return next;
                    }
                })
                .useCostFunction(t -> d[t.getFromState().get(t.getFromState().size() - 1)][t.getState().get(t.getState().size() - 1)])
                .build();
        WeightedNode<Void, List<Integer>, Double> best = Hipster.createDepthFirstBranchAndBound(p,
                new Predicate<WeightedNode<Void, List<Integer>, Double>>() {
                    @Override
                    public boolean apply(WeightedNode<Void, List<Integer>, Double> node) {
                        return node.state().size() == n + 1;
                    }
                }, false).solve();
        // Brute force over the 24 tours
        double optimal = Double.MAX_VALUE;
        int[] perm = {1, 2, 3, 4};
        do {
            double cost = d[0][perm[0]] + d[perm[3]][0];
            for (int i = 1; i < 4; i++) cost += d[perm[i - 1]][perm[i]];
            optimal = Math.min(optimal, cost);
        } while (nextPermutation(perm));
        assertEquals(optimal, best.getCost(), 1e-9);
    }

    private static boolean nextPermutation(int[] a) {
        int i = a.length - 2;
        while (i >= 0 && a[i] >= a[i + 1]) i--;
        if (i < 0) return false;
        int j = a.length - 1;
        while (a[j] <= a[i]) j--;
        int t = a[i]; a[i] = a[j]; a[j] = t;
        for (int l = i + 1, r = a.length - 1; l < r; l++, r--) {
            t = a[l]; a[l] = a[r]; a[r] = t;
        }
        return true;
    }
}
