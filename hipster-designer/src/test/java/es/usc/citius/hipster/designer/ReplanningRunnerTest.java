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

import es.usc.citius.hipster.model.Node;
import org.junit.Test;

import java.util.Arrays;

import static es.usc.citius.hipster.designer.GraphSearchRunnerTest.cost;
import static es.usc.citius.hipster.designer.GraphSearchRunnerTest.path;
import static es.usc.citius.hipster.designer.GraphSearchRunnerTest.romania;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ReplanningRunnerTest {

    private static ReplanningRunner runner(String before, String after) {
        return new ReplanningRunner(GraphProblemSpec.parse(before), GraphProblemSpec.parse(after));
    }

    /** Romania without the road from Pitesti to Bucharest (on the optimal path). */
    private static String romaniaWithoutPitestiBucharest(String algorithm) {
        StringBuilder sb = new StringBuilder();
        for (String line : romania(algorithm).split("\n")) {
            if (line.startsWith("edge ") && line.contains("Pitesti") && line.contains("Bucharest")) continue;
            sb.append(line).append('\n');
        }
        return sb.toString();
    }

    /** Open 6 x 6 grid with 4 moves; the cells in {@code walls} are left out. */
    private static String grid(String algorithm, String... walls) {
        java.util.List<String> blocked = Arrays.asList(walls);
        StringBuilder sb = new StringBuilder("graph directed\n");
        int[][] moves = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 6; x++) {
                if (blocked.contains(x + "," + y)) continue;
                sb.append("pos ").append(x).append(',').append(y).append(' ').append(x).append(' ').append(y).append('\n');
                sb.append("h ").append(x).append(',').append(y).append(' ').append(5 - x + 5 - y).append('\n');
                for (int[] m : moves) {
                    int nx = x + m[0], ny = y + m[1];
                    if (nx < 0 || ny < 0 || nx > 5 || ny > 5 || blocked.contains(nx + "," + ny)) continue;
                    sb.append("edge ").append(x).append(',').append(y).append(' ').append(nx).append(',').append(ny).append(" 1\n");
                }
            }
        }
        return sb.append("start 0,0\ngoal 5,5\nhscale 1\nalgorithm ").append(algorithm).append('\n').toString();
    }

    @Test
    public void lpaStarRepairsThePathWhenARoadCloses() {
        ReplanningRunner runner = runner(romania("lpastar"), romaniaWithoutPitestiBucharest("lpastar"));
        SearchRecorder recorder = runner.replan();
        Node<?, String, ?> goal = recorder.getGoalNode();
        assertEquals(Arrays.asList("Arad", "Sibiu", "Fagaras", "Bucharest"), path(goal));
        assertEquals(450d, cost(goal), 1e-9);
        // One road, both directions
        assertEquals(2, runner.changed);
        assertTrue(runner.stepsBefore > 0);
        assertTrue(recorder.getIterations() + " < " + runner.stepsFromScratch,
                recorder.getIterations() < runner.stepsFromScratch);
    }

    @Test
    public void bothAlgorithmsFindTheSamePathAsANewSearch() {
        String[][] walls = {{"2,2", "2,3", "3,2"}, {"1,0", "1,1", "1,2", "1,3", "1,4"}, {}};
        for (String algorithm : new String[]{"lpastar", "dstarlite", "adstar"}) {
            for (String[] w : walls) {
                ReplanningRunner runner = runner(grid(algorithm), grid(algorithm, w));
                Node<?, String, ?> replanned = runner.replan().getGoalNode();
                GraphSearchRunner fresh = GraphSearchRunnerTest.run(grid(algorithm, w));
                assertEquals(algorithm + " " + Arrays.toString(w), cost(fresh.getGoalNode()), cost(replanned), 1e-9);
            }
        }
    }

    @Test
    public void adStarRepairsThePathWhenARoadCloses() {
        ReplanningRunner runner = runner(romania("adstar"), romaniaWithoutPitestiBucharest("adstar"));
        SearchRecorder recorder = runner.replan();
        Node<?, String, ?> goal = recorder.getGoalNode();
        assertEquals(Arrays.asList("Arad", "Sibiu", "Fagaras", "Bucharest"), path(goal));
        assertEquals(450d, cost(goal), 1e-9);
        assertTrue(recorder.getIterations() + " < " + runner.stepsFromScratch,
                recorder.getIterations() < runner.stepsFromScratch);
    }

    @Test
    public void wallsCanBeRemovedToo() {
        for (String algorithm : new String[]{"lpastar", "adstar"}) {
            String closed = grid(algorithm, "0,1", "1,1", "1,0");
            ReplanningRunner runner = runner(closed, grid(algorithm, "0,1"));
            assertEquals(10d, cost(runner.replan().getGoalNode()), 1e-9);
            // and the other way: the goal can't be reached any more
            assertNull(runner(grid(algorithm, "0,1"), closed).replan().getGoalNode());
        }
    }

    @Test
    public void explainsWhatCantBeReplanned() {
        String json = ReplanningRunner.run(romania("lpastar"), romania("lpastar").replace("start Arad", "start Sibiu"));
        assertTrue(json, json.contains("\"ok\":false") && json.contains("The start or the goal changed"));
        json = ReplanningRunner.run(romania("astar"), romania("astar"));
        assertTrue(json, json.contains("Only LPA*, D* Lite and AD* can replan"));
        json = ReplanningRunner.run(romania("lpastar"), romania("lpastar").replace("h Arad 366", "h Arad 300"));
        assertTrue(json, json.contains("The heuristic changed"));
    }

    @Test
    public void writesTheStepsOfTheReplanning() {
        String json = ReplanningRunner.run(romania("lpastar"), romaniaWithoutPitestiBucharest("lpastar"));
        assertTrue(json, json.matches("\\{\"ok\":true,\"found\":true,.*\"replanning\":\\{\"stepsBefore\":\\d+,\"stepsFromScratch\":\\d+,\"transitionsChanged\":2\\}\\}"));
    }
}
