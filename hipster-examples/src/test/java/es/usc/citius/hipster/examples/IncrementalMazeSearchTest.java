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

package es.usc.citius.hipster.examples;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.examples.IncrementalMazeSearchExample.Replanning;
import es.usc.citius.hipster.util.examples.maze.Maze2D;
import es.usc.citius.hipster.util.examples.maze.Mazes;
import org.junit.Test;

import java.awt.Point;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link IncrementalMazeSearchExample}.
 */
public class IncrementalMazeSearchTest {

    /**
     * @return cost of the shortest path, or null if the goal is not reachable.
     */
    private static Double dijkstra(Maze2D maze) {
        WeightedNode<Void, Point, Double> node = Hipster.createDijkstra(ASCIIMazeVisualizer.buildProblem(maze, false))
                .search(maze.getGoalLoc()).getGoalNode();
        return node.state().equals(maze.getGoalLoc()) ? node.getCost() : null;
    }

    private static void assertValidPath(Maze2D maze, List<Point> path) {
        assertEquals(maze.getInitialLoc(), path.get(0));
        assertEquals(maze.getGoalLoc(), path.get(path.size() - 1));
        for (int i = 0; i < path.size(); i++) {
            assertTrue(maze.isFree(path.get(i)));
            if (i > 0) assertTrue(maze.validLocationsFrom(path.get(i - 1)).contains(path.get(i)));
        }
    }

    @Test
    public void testLPAStarReplanning() {
        String[][] mazes = {Mazes.exampleMaze1, Mazes.testMaze2, Mazes.testMaze4, Mazes.testMaze5};
        int unreachable = 0;
        for (String[] m : mazes) {
            Maze2D maze = new Maze2D(m);
            double before = dijkstra(maze);
            Replanning r = IncrementalMazeSearchExample.lpaStarReplanning(maze);
            assertEquals(before, r.firstPath.getCost(), 1e-6);
            // The maze now has the new obstacles
            assertTrue(r.obstacles.size() > 0);
            for (Point p : r.obstacles) assertTrue(!maze.isFree(p));
            Double after = dijkstra(maze);
            if (after == null) {
                // The obstacles closed the only way to the goal
                assertNull(r.secondPath);
                unreachable++;
                continue;
            }
            assertEquals(after, r.secondPath.getCost(), 1e-6);
            assertValidPath(maze, Algorithm.recoverStatePath(r.secondPath));
            assertTrue(r.secondExpanded + " < " + r.fromScratchExpanded, r.secondExpanded < r.fromScratchExpanded);
        }
        assertTrue("most mazes must have a new path", unreachable <= 1);
    }

    @Test
    public void testDStarLiteAgent() {
        String[][] mazes = {Mazes.exampleMaze1, Mazes.testMaze2, Mazes.testMaze3, Mazes.testMaze4, Mazes.testMaze5};
        for (String[] m : mazes) {
            Maze2D world = new Maze2D(m);
            IncrementalMazeSearchExample.AgentRun run = IncrementalMazeSearchExample.dStarLiteAgent(world);
            assertTrue(run.reachedGoal);
            assertValidPath(world, run.walked);
            // It cannot be shorter than the shortest path knowing the walls
            assertTrue(run.cost >= dijkstra(world) - 1e-6);
            assertTrue(run.searches >= 1);
        }
    }

    @Test
    public void testDStarLiteAgentWithoutWayToTheGoal() {
        Maze2D world = new Maze2D(new String[]{
                "        ",
                "  S  XXX",
                "     X G",
                "     XXX"});
        IncrementalMazeSearchExample.AgentRun run = IncrementalMazeSearchExample.dStarLiteAgent(world);
        assertTrue(!run.reachedGoal);
        assertValidPathFromStart(world, run.walked);
    }

    private static void assertValidPathFromStart(Maze2D maze, List<Point> path) {
        assertEquals(maze.getInitialLoc(), path.get(0));
        for (int i = 1; i < path.size(); i++) {
            assertTrue(maze.isFree(path.get(i)));
            assertTrue(maze.validLocationsFrom(path.get(i - 1)).contains(path.get(i)));
        }
    }

    @Test
    public void testMainRuns() {
        // Prints the mazes; it must not fail
        IncrementalMazeSearchExample.main(new String[0]);
    }
}
