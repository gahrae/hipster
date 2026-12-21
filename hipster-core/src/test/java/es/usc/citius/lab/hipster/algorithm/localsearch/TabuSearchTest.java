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

package es.usc.citius.lab.hipster.algorithm.localsearch;

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.localsearch.TabuSearch;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

/**
 * Tests for {@link TabuSearch} on a one-dimensional landscape:
 * <pre>
 * x:  0 1 2 3 4 5 6 7 8 9 10
 * h:  5 4 3 4 5 6 5 4 2 0 1
 * </pre>
 * Moves go to x-1 or x+1. There is a local minimum at x=2 (h=3) and the global
 * minimum at x=9 (h=0).
 */
public class TabuSearchTest {
    private static final double[] LANDSCAPE = {5, 4, 3, 4, 5, 6, 5, 4, 2, 0, 1};

    private static SearchProblem<Void, Integer, WeightedNode<Void, Integer, Double>> problem(int start) {
        return ProblemBuilder.create()
                .initialState(start)
                .defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<Integer>() {
                    @Override
                    public Iterable<Integer> successorsOf(Integer x) {
                        List<Integer> successors = new ArrayList<Integer>();
                        if (x > 0) successors.add(x - 1);
                        if (x < LANDSCAPE.length - 1) successors.add(x + 1);
                        return successors;
                    }
                })
                .useCostFunction(new CostFunction<Void, Integer, Double>() {
                    @Override
                    public Double evaluate(Transition<Void, Integer> transition) {
                        return 0d;
                    }
                })
                .useHeuristicFunction(new HeuristicFunction<Integer, Double>() {
                    @Override
                    public Double estimate(Integer x) {
                        return LANDSCAPE[x];
                    }
                })
                .build();
    }

    private static List<Integer> states(TabuSearch<Void, Integer, Double, WeightedNode<Void, Integer, Double>>.Iterator it) {
        List<Integer> states = new ArrayList<Integer>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        return states;
    }

    @Test
    public void testEscapesLocalMinimum() {
        // Hill climbing from x=1 stops at x=2. Tabu search keeps moving away from the
        // visited states, reaches the global minimum at x=9, and stops at x=10 when all
        // the successors are tabu.
        TabuSearch<Void, Integer, Double, WeightedNode<Void, Integer, Double>>.Iterator it =
                Hipster.createTabuSearch(problem(1), 5, 100).iterator();
        assertEquals(Arrays.asList(1, 2, 3, 4, 5, 6, 7, 8, 9, 10), states(it));
        assertEquals(9, (int) it.getBestNode().state());
        assertEquals(0d, it.getBestNode().getScore(), 0d);
        assertEquals(10, it.getIterations());
    }

    @Test
    public void testShortTenureCycles() {
        // With a tenure of 1 only the current state is tabu, so the search goes back and
        // forth around the local minimum until the iteration limit
        TabuSearch<Void, Integer, Double, WeightedNode<Void, Integer, Double>>.Iterator it =
                Hipster.createTabuSearch(problem(1), 1, 6).iterator();
        assertEquals(Arrays.asList(1, 2, 1, 2, 1, 2), states(it));
        assertEquals(2, (int) it.getBestNode().state());
    }

    @Test
    public void testIterationLimit() {
        TabuSearch<Void, Integer, Double, WeightedNode<Void, Integer, Double>> search =
                Hipster.createTabuSearch(problem(1), 5, 4);
        assertEquals(Arrays.asList(1, 2, 3, 4), states(search.iterator()));
        assertEquals(5, search.getTenure());
        assertEquals(4, search.getMaxIterations());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidTenure() {
        Hipster.createTabuSearch(problem(1), 0, 10);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidMaxIterations() {
        Hipster.createTabuSearch(problem(1), 1, 0);
    }
}
