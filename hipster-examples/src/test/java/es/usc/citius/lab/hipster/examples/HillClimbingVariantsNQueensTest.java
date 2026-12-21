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

package es.usc.citius.lab.hipster.examples;

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.examples.EightQueensHillClimbingVariantsExample;
import es.usc.citius.hipster.examples.problem.NQueens;
import es.usc.citius.hipster.model.impl.WeightedNode;
import org.junit.Test;

import java.util.Random;

import static es.usc.citius.hipster.examples.EightQueensHillClimbingVariantsExample.lastNode;
import static es.usc.citius.hipster.examples.EightQueensHillClimbingVariantsExample.problem;
import static es.usc.citius.hipster.examples.EightQueensHillClimbingVariantsExample.randomBoard;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Runs the hill climbing variants of {@link EightQueensHillClimbingVariantsExample}.
 */
public class HillClimbingVariantsNQueensTest {

    /**
     * True if no single move of a queen reduces the number of attacked queens.
     */
    private static boolean isLocalMinimum(WeightedNode<Void, NQueens, Double> node) {
        for (WeightedNode<Void, NQueens, Double> successor : problem(node.state()).getExpander().expand(node)) {
            if (successor.getScore() < node.getScore()) return false;
        }
        return true;
    }

    @Test
    public void testStochasticAndFirstChoiceStopAtLocalMinimum() {
        Random random = new Random(3);
        for (int i = 0; i < 10; i++) {
            NQueens initial = randomBoard(8, random);
            WeightedNode<Void, NQueens, Double> stochastic =
                    lastNode(Hipster.createStochasticHillClimbing(problem(initial), random).iterator());
            WeightedNode<Void, NQueens, Double> firstChoice =
                    lastNode(Hipster.createFirstChoiceHillClimbing(problem(initial), random).iterator());
            assertTrue(isLocalMinimum(stochastic));
            assertTrue(isLocalMinimum(firstChoice));
            assertTrue(stochastic.getScore() <= initial.attackedQueens());
            assertTrue(firstChoice.getScore() <= initial.attackedQueens());
        }
    }

    @Test
    public void testTabuSearchSolvesEightQueens() {
        Random random = new Random(5);
        int solved = 0;
        for (int i = 0; i < 10; i++) {
            NQueens initial = randomBoard(8, random);
            WeightedNode<Void, NQueens, Double> last =
                    EightQueensHillClimbingVariantsExample.solveWithTabuSearch(initial, 10, 2000);
            if (last.state().attackedQueens() == 0) solved++;
        }
        assertEquals(10, solved);
    }

    @Test
    public void testRandomRestartSolvesEightQueens() {
        Random random = new Random(3);
        for (int i = 0; i < 5; i++) {
            WeightedNode<Void, NQueens, Double> solution =
                    EightQueensHillClimbingVariantsExample.solveWithRandomRestarts(8, random, 200);
            assertEquals(0, solution.state().attackedQueens());
        }
    }
}
