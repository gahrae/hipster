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

import es.usc.citius.hipster.model.CostNode;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.util.examples.maze.Maze2D;
import org.junit.Test;

import java.awt.Point;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Runs every algorithm offered by {@link ASCIIMazeVisualizer} on every maze it offers,
 * without the user interface, and checks the solutions.
 */
public class ASCIIMazeVisualizerAlgorithmsTest {
    // IDA* needs millions of steps in some mazes: diagonal moves give many different
    // f-values, so it needs thousands of iterations (about 2800 in maze 5)
    private static final int MAX_STEPS = 10000000;
    // Indexes in ASCIIMazeVisualizer.ALGORITHMS
    private static final int BFS = 1;
    private static final int DIJKSTRA = 3;
    // Algorithms that must find the path with the lowest cost
    // (for anytime algorithms, the last solution)
    private static final List<Integer> OPTIMAL_COST = Arrays.asList(2, 3, 4, 5, 10, 11, 12, 13, 14, 15, 16);
    // Algorithms that must find the path with the fewest steps
    private static final List<Integer> FEWEST_STEPS = Arrays.asList(1, 6);
    // Weighted A*: cost at most ASCIIMazeVisualizer.WEIGHTED_ASTAR_WEIGHT times the optimal
    private static final int WEIGHTED_ASTAR = 8;

    /**
     * @return first node with the goal state, or the last one for anytime algorithms.
     */
    private static Node<?, Point, ?> solve(int algorithm, Maze2D maze) {
        Iterator<? extends Node<?, Point, ?>> it = ASCIIMazeVisualizer.createAlgorithm(algorithm, maze);
        Node<?, Point, ?> solution = null;
        for (int steps = 0; it.hasNext() && steps < MAX_STEPS; steps++) {
            Node<?, Point, ?> node = it.next();
            if (node.state().equals(maze.getGoalLoc())) {
                if (!ASCIIMazeVisualizer.ANYTIME.contains(algorithm)) return node;
                if (solution != null) {
                    assertTrue("Anytime solutions must not get worse", cost(node) <= cost(solution) + 1e-6);
                }
                solution = node;
            }
        }
        return solution;
    }

    private static double cost(Node<?, Point, ?> node) {
        return ((Double) ((CostNode<?, Point, ?, ?>) node).getCost());
    }

    @Test
    public void testAllAlgorithmsSolveAllMazes() {
        for (int m = 0; m < ASCIIMazeVisualizer.MAZES.length; m++) {
            Maze2D maze = new Maze2D(ASCIIMazeVisualizer.MAZES[m]);
            Node<?, Point, ?> dijkstra = solve(DIJKSTRA, maze);
            Node<?, Point, ?> bfs = solve(BFS, maze);
            for (int a = 0; a < ASCIIMazeVisualizer.ALGORITHMS.length; a++) {
                if (ASCIIMazeVisualizer.SMALL_MAZES_ONLY.contains(a) && !ASCIIMazeVisualizer.SMALL_MAZES.contains(m)) {
                    continue;
                }
                String name = ASCIIMazeVisualizer.ALGORITHMS[a] + " in maze " + (m + 1);
                Node<?, Point, ?> goal = solve(a, maze);
                assertNotNull(name + " did not reach the goal", goal);
                if (OPTIMAL_COST.contains(a)) {
                    assertEquals(name + " cost", cost(dijkstra), cost(goal), 1e-6);
                }
                if (a == WEIGHTED_ASTAR) {
                    assertTrue(name + " cost", cost(goal) <= ASCIIMazeVisualizer.WEIGHTED_ASTAR_WEIGHT * cost(dijkstra) + 1e-6);
                }
                if (FEWEST_STEPS.contains(a)) {
                    assertEquals(name + " steps", bfs.pathSize(), goal.pathSize());
                }
            }
        }
    }
}
