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

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.impl.Heuristics;
import es.usc.citius.hipster.model.function.impl.PatternDatabase;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Function;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link PatternDatabase} and {@link Heuristics} on the 8-puzzle.
 */
public class PatternDatabaseTest {

    private static final String GOAL = "12345678_";

    /** Boards reached by sliding a tile into the blank ('_'); works for patterns too ('*' is any tile). */
    static List<String> moves(String board) {
        List<String> result = new ArrayList<String>();
        int blank = board.indexOf('_');
        int[][] d = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] m : d) {
            int r = blank / 3 + m[0];
            int c = blank % 3 + m[1];
            if (r < 0 || c < 0 || r > 2 || c > 2) continue;
            char[] cells = board.toCharArray();
            cells[blank] = cells[r * 3 + c];
            cells[r * 3 + c] = '_';
            result.add(new String(cells));
        }
        return result;
    }

    static double manhattan(String board) {
        double d = 0;
        for (int i = 0; i < 9; i++) {
            char t = board.charAt(i);
            if (t == '_') continue;
            int j = GOAL.indexOf(t);
            d += Math.abs(i / 3 - j / 3) + Math.abs(i % 3 - j % 3);
        }
        return d;
    }

    /** Pattern of a board: only tiles 1 to 4 and the blank are told apart. */
    static final Function<String, String> TILES_1_TO_4 = new Function<String, String>() {
        @Override
        public String apply(String board) {
            return board.replaceAll("[5-8]", "*");
        }
    };

    static SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem(String start, HeuristicFunction<String, Double> h) {
        return ProblemBuilder.create().initialState(start).defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<String>() {
                    @Override
                    public Iterable<String> successorsOf(String state) {
                        return moves(state);
                    }
                })
                .useCostFunction(t -> 1d)
                .useHeuristicFunction(h)
                .build();
    }

    private static PatternDatabase<String, String> database() {
        return PatternDatabase.build(Collections.singletonList(TILES_1_TO_4.apply(GOAL)),
                new Function<String, Iterable<String>>() {
                    @Override
                    public Iterable<String> apply(String pattern) {
                        return moves(pattern);
                    }
                }, TILES_1_TO_4);
    }

    @Test
    public void testSizeAndValues() {
        PatternDatabase<String, String> pdb = database();
        // 9! / 4! arrangements of tiles 1-4 and the blank among 9 cells
        assertEquals(15120, pdb.size());
        assertEquals(0d, pdb.estimate(GOAL), 0d);
        assertEquals(1d, pdb.estimate("1234567_8"), 0d);
    }

    @Test
    public void testAdmissibleAndOptimal() {
        PatternDatabase<String, String> pdb = database();
        HeuristicFunction<String, Double> manhattan = new HeuristicFunction<String, Double>() {
            @Override
            public Double estimate(String state) {
                return manhattan(state);
            }
        };
        HeuristicFunction<String, Double> both = Heuristics.max(pdb, manhattan);
        String start = "_52481763";
        WeightedNode<Void, String, Double> exact = Hipster.createAStar(problem(start, manhattan)).search(GOAL).getGoalNode();
        int withManhattan = Hipster.createAStar(problem(start, manhattan)).search(GOAL).getIterations();
        WeightedNode<Void, String, Double> withMax = Hipster.createAStar(problem(start, both)).search(GOAL).getGoalNode();
        int withBoth = Hipster.createAStar(problem(start, both)).search(GOAL).getIterations();
        assertEquals(exact.getCost(), withMax.getCost(), 0d);
        assertTrue(withBoth <= withManhattan);
        // Never more than the real distance along the optimal path
        double remaining = exact.getCost();
        for (WeightedNode<Void, String, Double> n : exact.path()) {
            assertTrue(pdb.estimate(n.state()) <= remaining - n.getCost());
        }
    }

    @Test
    public void testLimitAndDefault() {
        PatternDatabase<String, String> small = PatternDatabase.build(Collections.singletonList(TILES_1_TO_4.apply(GOAL)),
                new Function<String, Iterable<String>>() {
                    @Override
                    public Iterable<String> apply(String pattern) {
                        return moves(pattern);
                    }
                }, TILES_1_TO_4, 100);
        assertEquals(100, small.size());
        assertEquals(0d, small.estimate("87654321_"), 0d);
        assertEquals(5d, small.withDefault(5).estimate("87654321_"), 0d);
    }

    @Test
    public void testSum() {
        HeuristicFunction<String, Double> one = s -> 1d;
        assertEquals(3d, Heuristics.sum(es.usc.citius.hipster.model.function.impl.BinaryOperation.doubleAdditionOp(),
                one, one, one).estimate("x"), 0d);
    }
}
