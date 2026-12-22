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

import es.usc.citius.hipster.model.CostNode;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class PuzzleTest {

    static final String GOAL = "123/456/78_";

    @Test
    public void movesSlideATileIntoTheBlank() {
        assertEquals(Arrays.asList("123/45_/786", "123/456/7_8"), PuzzleBoards.moves(GOAL));
        // up, down, left, right
        assertEquals(Arrays.asList("123/4_6/758", "_13/426/758", "13_/426/758"), PuzzleBoards.moves("1_3/426/758"));
    }

    @Test
    public void heuristicsCountMovesThatAreStillNeeded() {
        assertEquals(0, PuzzleBoards.distance(GOAL, GOAL, "manhattan"), 0);
        assertEquals(2, PuzzleBoards.distance("123/4_6/758", GOAL, "misplaced"), 0);
        assertEquals(2, PuzzleBoards.distance("123/4_6/758", GOAL, "manhattan"), 0);
        assertEquals(0, PuzzleBoards.distance("123/4_6/758", GOAL, "none"), 0);
        // 8 and 7 swapped: both 1 away, but they can't pass each other
        assertEquals(2, PuzzleBoards.distance("123/456/87_", GOAL, "manhattan"), 0);
    }

    static String spec(String algorithm, String start, String heuristic) {
        return "puzzle 3\nstart " + start + "\ngoal " + GOAL + "\nheuristic " + heuristic + "\nalgorithm " + algorithm
                + "\nlimit 100000\n";
    }

    @Test
    public void everyAlgorithmSolvesAnEasyPuzzle() {
        // 4 moves away from the goal
        String start = "_23/145/786";
        for (String algorithm : GraphSearchRunnerTest.ALGORITHMS) {
            if (algorithm.equals("dfs")) continue; // goes deep in a huge space
            String heuristic = algorithm.equals("gbfs") || algorithm.equals("beam") ? "manhattan" : "misplaced";
            GraphSearchRunner runner = GraphSearchRunnerTest.run(spec(algorithm, start, heuristic));
            assertTrue(algorithm + " found the goal", runner.getGoalNode() != null
                    && GOAL.equals(runner.getGoalNode().state()));
            if (GraphSearchRunnerTest.OPTIMAL.contains(algorithm) || algorithm.equals("bfs")) {
                assertEquals(algorithm, 4, GraphSearchRunnerTest.path(runner.getGoalNode()).size() - 1);
            }
        }
    }

    @Test
    public void manhattanExpandsFewerStatesThanMisplacedTiles() {
        String start = "867/254/3_1"; // a hard one: 31 moves
        GraphSearchRunner manhattan = GraphSearchRunnerTest.run(spec("astar", start, "manhattan"));
        assertEquals(31d, ((CostNode<?, ?, ?, ?>) manhattan.getGoalNode()).getCost());
        GraphSearchRunner misplaced = GraphSearchRunnerTest.run(spec("astar", start, "misplaced"));
        assertTrue(manhattan.getIterations() < misplaced.getIterations());
    }

    @Test
    public void unsolvablePuzzlesExhaustHalfTheBoards() {
        GraphSearchRunner runner = GraphSearchRunnerTest.run(spec("bfs", "123/456/87_", "none").replace("limit 100000", "limit 200000"));
        assertTrue(runner.getGoalNode() == null || !GOAL.equals(runner.getGoalNode().state()));
        assertEquals(181440, runner.getIterations());
    }
}
