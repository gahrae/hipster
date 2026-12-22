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

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing;
import es.usc.citius.hipster.algorithm.localsearch.StochasticHillClimbing;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for the hill climbing variants on a one-dimensional landscape:
 * <pre>
 * x:  0 1 2 3 4 5 6 7 8 9 10
 * h:  5 4 3 4 5 6 5 4 2 0 1
 * </pre>
 * Moves go to x-1 or x+1. There is a local minimum at x=2 (h=3) and the global
 * minimum at x=9 (h=0). From x=5 both neighbours improve.
 */
public class HillClimbingVariantsTest {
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

    private static List<Integer> climb(Iterator<WeightedNode<Void, Integer, Double>> it) {
        List<Integer> states = new ArrayList<Integer>();
        double previous = Double.MAX_VALUE;
        while (it.hasNext()) {
            WeightedNode<Void, Integer, Double> node = it.next();
            assertTrue("The score must improve at every step", node.getScore() < previous);
            previous = node.getScore();
            states.add(node.state());
        }
        return states;
    }

    private static int end(List<Integer> climb) {
        return climb.get(climb.size() - 1);
    }

    @Test
    public void testHillClimbingStopsAtALocalMinimum() {
        // From 0 it climbs down to the local minimum at 2, and stops there instead of bouncing between 1, 2 and 3
        List<Integer> climb = climb(Hipster.createHillClimbing(problem(0), false).iterator());
        assertEquals(Arrays.asList(0, 1, 2), climb);
        assertEquals(Arrays.asList(6, 7, 8, 9), climb(Hipster.createHillClimbing(problem(6), false).iterator()));
    }

    @Test
    public void testHillClimbingSearchEndsWhenTheGoalIsNotReached() {
        WeightedNode<Void, Integer, Double> last = null;
        Iterator<WeightedNode<Void, Integer, Double>> it = Hipster.createHillClimbing(problem(0), false).iterator();
        while (it.hasNext()) last = it.next();
        assertEquals(Integer.valueOf(2), last.state());
    }

    @Test
    public void testEnforcedHillClimbingEscapesTheLocalMinimum() {
        // The breadth-first search from the local minimum at 2 finds 8, then 9, the global minimum
        Iterator<WeightedNode<Void, Integer, Double>> it = Hipster.createHillClimbing(problem(0), true).iterator();
        double best = Double.MAX_VALUE;
        int steps = 0;
        while (it.hasNext()) {
            best = Math.min(best, it.next().getScore());
            steps++;
            assertTrue("Enforced hill climbing must end", steps < 1000);
        }
        assertEquals(0d, best, 0d);
    }

    @Test
    public void testEnforcedHillClimbingFindsTheGoal() {
        WeightedNode<Void, Integer, Double> goal = Hipster.createHillClimbing(problem(0), true).search(9).getGoalNode();
        assertEquals(Integer.valueOf(9), goal.state());
    }

    @Test
    public void testEnforcedHillClimbingEndsWhenTheGoalCantBeReached() {
        // 11 isn't a state: the search must end instead of running forever (it returns the last node it expanded)
        Algorithm.SearchResult result = Hipster.createHillClimbing(problem(0), true).search(11);
        assertTrue(result.getIterations() <= 2 * LANDSCAPE.length);
    }

    @Test
    public void testStochasticReachesBothMinimaDependingOnRandomChoices() {
        // One seeded generator for all the climbs (the first values of generators with
        // consecutive seeds are too similar to give different choices)
        Random random = new Random(1);
        Set<Integer> ends = new HashSet<Integer>();
        for (int i = 0; i < 20; i++) {
            List<Integer> states = climb(Hipster.createStochasticHillClimbing(problem(5), random).iterator());
            assertEquals(5, (int) states.get(0));
            ends.add(end(states));
        }
        // Every climb stops at a local minimum, and both minima are reached
        assertEquals(new HashSet<Integer>(Arrays.asList(2, 9)), ends);
    }

    @Test
    public void testStochasticIsReproducibleWithSameSeed() {
        assertEquals(
                climb(Hipster.createStochasticHillClimbing(problem(5), new Random(42)).iterator()),
                climb(Hipster.createStochasticHillClimbing(problem(5), new Random(42)).iterator()));
    }

    @Test
    public void testFirstChoiceReachesBothMinimaDependingOnRandomChoices() {
        Random random = new Random(1);
        Set<Integer> ends = new HashSet<Integer>();
        for (int i = 0; i < 20; i++) {
            StochasticHillClimbing<Void, Integer, Double, WeightedNode<Void, Integer, Double>> search =
                    Hipster.createFirstChoiceHillClimbing(problem(5), random);
            assertEquals(StochasticHillClimbing.Variant.FIRST_CHOICE, search.getVariant());
            ends.add(end(climb(search.iterator())));
        }
        assertEquals(new HashSet<Integer>(Arrays.asList(2, 9)), ends);
    }

    @Test
    public void testStopsAtLocalMinimum() {
        // From x=1 the only improving move is to x=2, a local minimum
        assertEquals(Arrays.asList(1, 2), climb(Hipster.createStochasticHillClimbing(problem(1), new Random(0)).iterator()));
        assertEquals(Arrays.asList(1, 2), climb(Hipster.createFirstChoiceHillClimbing(problem(1), new Random(0)).iterator()));
    }

    @Test
    public void testRandomRestartFindsGlobalMinimum() {
        final Random random = new Random(7);
        RandomRestartHillClimbing<Void, Integer, Double, WeightedNode<Void, Integer, Double>> search =
                Hipster.createRandomRestartHillClimbing(
                        new RandomRestartHillClimbing.ProblemGenerator<Void, Integer, WeightedNode<Void, Integer, Double>>() {
                            @Override
                            public SearchProblem<Void, Integer, WeightedNode<Void, Integer, Double>> generate() {
                                return problem(random.nextInt(LANDSCAPE.length));
                            }
                        }, 50);
        WeightedNode<Void, Integer, Double> goal = search.search(new Predicate<WeightedNode<Void, Integer, Double>>() {
            @Override
            public boolean apply(WeightedNode<Void, Integer, Double> node) {
                return node.getScore() == 0d;
            }
        }).getGoalNode();
        assertEquals(9, (int) goal.state());
    }

    @Test
    public void testRandomRestartLimitAndBestNode() {
        // Always starting at x=0, every climb ends at the local minimum x=2
        RandomRestartHillClimbing<Void, Integer, Double, WeightedNode<Void, Integer, Double>> search =
                Hipster.createRandomRestartHillClimbing(
                        new RandomRestartHillClimbing.ProblemGenerator<Void, Integer, WeightedNode<Void, Integer, Double>>() {
                            @Override
                            public SearchProblem<Void, Integer, WeightedNode<Void, Integer, Double>> generate() {
                                return problem(0);
                            }
                        }, 3);
        RandomRestartHillClimbing<Void, Integer, Double, WeightedNode<Void, Integer, Double>>.Iterator it = search.iterator();
        List<Integer> states = new ArrayList<Integer>();
        while (it.hasNext()) {
            states.add(it.next().state());
        }
        // 1 climb + 3 restarts, each 0 -> 1 -> 2
        assertEquals(Arrays.asList(0, 1, 2, 0, 1, 2, 0, 1, 2, 0, 1, 2), states);
        assertEquals(3, it.getRestarts());
        assertEquals(2, (int) it.getBestNode().state());
        assertEquals(3d, it.getBestNode().getScore(), 0d);
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeRestarts() {
        Hipster.createRandomRestartHillClimbing(
                new RandomRestartHillClimbing.ProblemGenerator<Void, Integer, WeightedNode<Void, Integer, Double>>() {
                    @Override
                    public SearchProblem<Void, Integer, WeightedNode<Void, Integer, Double>> generate() {
                        return problem(0);
                    }
                }, -1);
    }
}
