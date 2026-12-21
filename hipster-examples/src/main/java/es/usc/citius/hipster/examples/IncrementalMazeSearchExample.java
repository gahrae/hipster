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
import es.usc.citius.hipster.algorithm.LPAStar;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.maze.Maze2D;
import es.usc.citius.hipster.util.examples.maze.Mazes;

import java.awt.Point;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Example of the incremental search algorithms in a maze where obstacles appear. LPA*
 * (Lifelong Planning A*) finds a path, then some cells of the path are blocked and it
 * finds a new path reusing the previous search, expanding fewer cells than a new search.
 * The moves of the maze do not change: moving into or out of an occupied cell costs
 * infinity, so blocking a cell only changes the costs of the moves next to it.
 */
public class IncrementalMazeSearchExample {

    /**
     * Search components of a maze (8-connected, with the distance between cells as cost).
     *
     * @param maze maze (its obstacles can change after creating the components)
     * @param start initial cell
     * @return search components to go from the start to the goal of the maze
     */
    public static SearchComponents<Void, Point, Double> components(final Maze2D maze, Point start) {
        TransitionFunction<Void, Point> moves = new TransitionFunction<Void, Point>() {
            @Override
            public Iterable<Transition<Void, Point>> transitionsFrom(Point state) {
                List<Transition<Void, Point>> transitions = new ArrayList<Transition<Void, Point>>();
                for (Point next : neighbours(maze, state)) {
                    transitions.add(Transition.create(state, next));
                }
                return transitions;
            }
        };
        CostFunction<Void, Point, Double> cost = new CostFunction<Void, Point, Double>() {
            @Override
            public Double evaluate(Transition<Void, Point> transition) {
                if (!maze.isFree(transition.getFromState()) || !maze.isFree(transition.getState())) {
                    return Double.POSITIVE_INFINITY;
                }
                return distance(transition.getFromState(), transition.getState());
            }
        };
        final Point goal = maze.getGoalLoc();
        HeuristicFunction<Point, Double> heuristic = new HeuristicFunction<Point, Double>() {
            @Override
            public Double estimate(Point state) {
                return distance(state, goal);
            }
        };
        return new SearchComponents<Void, Point, Double>(start, goal, cost, heuristic, moves, moves,
                BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());
    }

    /**
     * Distance between two cells (rounded like in {@link ASCIIMazeVisualizer}).
     */
    public static double distance(Point a, Point b) {
        return (double) Math.round(a.distance(b) * 1e5) / 1e5;
    }

    /**
     * Cells around a cell (inside the maze, free or not).
     */
    static List<Point> neighbours(Maze2D maze, Point cell) {
        List<Point> result = new ArrayList<Point>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                Point p = new Point(cell.x + dx, cell.y + dy);
                if ((dx != 0 || dy != 0) && maze.pointInBounds(p)) result.add(p);
            }
        }
        return result;
    }

    /**
     * Moves into and out of a cell: the ones whose cost changes when it is blocked or freed.
     */
    public static Collection<Transition<Void, Point>> transitionsOf(Maze2D maze, Point cell) {
        List<Transition<Void, Point>> result = new ArrayList<Transition<Void, Point>>();
        for (Point n : neighbours(maze, cell)) {
            result.add(Transition.<Point>create(n, cell));
            result.add(Transition.<Point>create(cell, n));
        }
        return result;
    }

    /**
     * Result of the LPA* example.
     */
    public static class Replanning {
        public WeightedNode<Void, Point, Double> firstPath;
        public WeightedNode<Void, Point, Double> secondPath;
        public List<Point> obstacles = new ArrayList<Point>();
        public int firstExpanded;
        public int secondExpanded;
        public int fromScratchExpanded;
    }

    private static WeightedNode<Void, Point, Double> plan(LPAStar<Void, Point, Double>.Iterator it) {
        while (it.hasNext()) {
            it.next();
        }
        return it.getGoalNode();
    }

    /**
     * Finds a path with LPA*, blocks the cells around the middle of the path (changing
     * the maze) and finds a new path.
     *
     * @param maze maze to solve (it is changed)
     * @return paths found and number of cells expanded
     */
    public static Replanning lpaStarReplanning(Maze2D maze) {
        Replanning result = new Replanning();
        LPAStar<Void, Point, Double>.Iterator it =
                Hipster.createLPAStar(components(maze, maze.getInitialLoc())).iterator();
        result.firstPath = plan(it);
        result.firstExpanded = it.getExpanded();

        List<Point> path = Algorithm.recoverStatePath(result.firstPath);
        Point middle = path.get(path.size() / 2);
        for (Point p : neighbours(maze, middle)) {
            if (maze.isFree(p) && !p.equals(maze.getInitialLoc()) && !p.equals(maze.getGoalLoc())) {
                result.obstacles.add(p);
            }
        }
        result.obstacles.add(middle);
        for (Point p : result.obstacles) {
            maze.putObstacle(p);
            it.addTransitionsChanged(transitionsOf(maze, p));
        }
        result.secondPath = plan(it);
        result.secondExpanded = it.getExpanded();

        LPAStar<Void, Point, Double>.Iterator fresh =
                Hipster.createLPAStar(components(maze, maze.getInitialLoc())).iterator();
        plan(fresh);
        result.fromScratchExpanded = fresh.getExpanded();
        return result;
    }

    private static String draw(Maze2D maze, WeightedNode<Void, Point, Double> node) {
        return node == null ? "No path\n" : maze.getStringMazeFilled(Algorithm.recoverStatePath(node), '.');
    }

    public static void main(String[] args) {
        Maze2D maze = new Maze2D(Mazes.exampleMaze1);
        String original = maze.toString();
        Replanning r = lpaStarReplanning(maze);
        System.out.println("LPA*: first path (cost " + r.firstPath.getCost() + ", " + r.firstExpanded + " cells expanded)");
        System.out.println(draw(new Maze2D(original.split("\n")), r.firstPath));
        System.out.println("LPA*: path after blocking " + r.obstacles.size() + " cells (cost " + r.secondPath.getCost()
                + ", " + r.secondExpanded + " cells expanded; a new search expands " + r.fromScratchExpanded + ")");
        System.out.println(draw(maze, r.secondPath));
    }
}
