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
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.UnweightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;
import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for the limits of {@link Algorithm#search(Predicate, int, long)}.
 */
public class SearchLimitsTest {

    /** The natural numbers: an infinite space where n leads to n + 1. */
    private static SearchProblem<Void, Integer, UnweightedNode<Void, Integer>> counting() {
        return ProblemBuilder.create().initialState(0).defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<Integer>() {
                    @Override
                    public Iterable<Integer> successorsOf(Integer state) {
                        return Collections.singletonList(state + 1);
                    }
                }).build();
    }

    @Test
    public void testFoundBeforeTheLimit() {
        Algorithm<Void, Integer, UnweightedNode<Void, Integer>>.SearchResult r =
                Hipster.createBreadthFirstSearch(counting()).search(10, 100);
        assertTrue(r.isFound());
        assertFalse(r.isLimitReached());
        assertEquals(Integer.valueOf(10), r.getGoalNode().state());
        assertEquals(11, r.getIterations());
    }

    @Test
    public void testIterationLimit() {
        Algorithm<Void, Integer, UnweightedNode<Void, Integer>>.SearchResult r =
                Hipster.createBreadthFirstSearch(counting()).search(-1, 50);
        assertFalse(r.isFound());
        assertTrue(r.isLimitReached());
        assertEquals(50, r.getIterations());
        assertEquals(Integer.valueOf(49), r.getGoalNode().state());
    }

    @Test
    public void testTimeLimit() {
        Algorithm<Void, Integer, UnweightedNode<Void, Integer>>.SearchResult r =
                Hipster.createDepthFirstSearch(counting()).search(new Predicate<UnweightedNode<Void, Integer>>() {
                    @Override
                    public boolean apply(UnweightedNode<Void, Integer> input) {
                        return false;
                    }
                }, 0, 50);
        assertFalse(r.isFound());
        assertTrue(r.isLimitReached());
        assertTrue(r.getElapsed() >= 50);
    }

    @Test
    public void testNotFoundWithoutLimit() {
        Algorithm<Void, Integer, UnweightedNode<Void, Integer>>.SearchResult r = Hipster
                .createBreadthFirstSearch(RandomGraphsHolder.twoStates()).search(5);
        assertFalse(r.isFound());
        assertFalse(r.isLimitReached());
    }

    static final class RandomGraphsHolder {
        static SearchProblem<Void, Integer, UnweightedNode<Void, Integer>> twoStates() {
            return ProblemBuilder.create().initialState(0).defineProblemWithoutActions()
                    .useTransitionFunction(new StateTransitionFunction<Integer>() {
                        @Override
                        public Iterable<Integer> successorsOf(Integer state) {
                            return state == 0 ? Collections.singletonList(1) : Collections.<Integer>emptyList();
                        }
                    }).build();
        }
    }
}
