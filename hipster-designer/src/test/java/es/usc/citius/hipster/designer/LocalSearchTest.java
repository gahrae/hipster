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

package es.usc.citius.hipster.designer;

import org.junit.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class LocalSearchTest {

    static final String START = "0,0,0,0,0,0,0,0";

    static String spec(String algorithm, String start, String extra) {
        return "queens " + start.split(",").length + "\nstart " + start + "\nalgorithm " + algorithm + "\nseed 7\nlimit 100000\n" + extra;
    }

    @Test
    public void countsTheAttackingPairs() {
        assertEquals(28d, QueensBoards.conflicts(START), 0);
        assertEquals(0d, QueensBoards.conflicts("1,3,0,2"), 0);
        assertEquals(2d, QueensBoards.conflicts("0,1,3,2"), 0); // rows 0 and 1, and rows 2 and 3, share a diagonal
        assertEquals(Arrays.asList("1,0", "0,1"), QueensBoards.moves("0,0"));
    }

    @Test
    public void jdkRandomMatchesJavaUtilRandom() {
        Random jdk = new Random(42);
        Random ours = new JdkRandom(42);
        for (int i = 0; i < 1000; i++) assertEquals(jdk.nextInt(1 + i % 37), ours.nextInt(1 + i % 37));
        assertEquals(jdk.nextDouble(), ours.nextDouble(), 0);
    }

    @Test
    public void everyLocalSearchRunsAndImproves() {
        for (String algorithm : new String[]{"hillclimbing", "enforcedhc", "stochastichc", "firstchoicehc",
                "randomrestart", "tabu", "annealing"}) {
            GraphSearchRunner runner = GraphSearchRunnerTest.run(spec(algorithm, START, ""));
            assertTrue(algorithm + " made steps", runner.getIterations() > 1);
            String json = GraphSearchRunner.run(spec(algorithm, START, ""));
            assertTrue(algorithm + ": " + json, json.startsWith("{\"ok\":true"));
        }
    }

    @Test
    public void plainHillClimbingStopsAtALocalMinimum() {
        // From this board no single move removes a conflict
        GraphSearchRunner runner = GraphSearchRunnerTest.run(spec("hillclimbing", START, ""));
        assertTrue(runner.getIterations() < 20);
    }

    @Test
    public void restartsAndTabuSolveEightQueens() {
        GraphSearchRunner restarts = GraphSearchRunnerTest.run(spec("randomrestart", START, "param restarts 100\n"));
        assertTrue("random restarts found a solution", restarts.getGoalNode() != null);
        assertEquals(0d, QueensBoards.conflicts(restarts.getGoalNode().state()), 0);
        GraphSearchRunner enforced = GraphSearchRunnerTest.run(spec("enforcedhc", START, ""));
        assertTrue("enforced hill climbing found a solution", enforced.getGoalNode() != null);
    }

    @Test
    public void theSeedMakesRunsRepeatable() {
        String a = GraphSearchRunner.run(spec("annealing", START, "")).replaceAll("\"timeMs\":\\d+", "");
        String b = GraphSearchRunner.run(spec("annealing", START, "")).replaceAll("\"timeMs\":\\d+", "");
        assertEquals(a, b);
    }
}
