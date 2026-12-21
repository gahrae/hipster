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

import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 4-connected grid with unit costs where cells can be blocked and unblocked, to test the
 * incremental algorithms. Moving into or out of a blocked cell costs infinity.
 */
class GridWorld {
    final int width;
    final int height;
    final Set<Integer> blocked = new HashSet<Integer>();

    GridWorld(int width, int height) {
        this.width = width;
        this.height = height;
    }

    int cell(int x, int y) {
        return y * width + x;
    }

    int x(int cell) {
        return cell % width;
    }

    int y(int cell) {
        return cell / width;
    }

    List<Integer> neighbours(int cell) {
        List<Integer> result = new ArrayList<Integer>();
        int x = x(cell), y = y(cell);
        if (x > 0) result.add(cell(x - 1, y));
        if (x < width - 1) result.add(cell(x + 1, y));
        if (y > 0) result.add(cell(x, y - 1));
        if (y < height - 1) result.add(cell(x, y + 1));
        return result;
    }

    double manhattan(int a, int b) {
        return Math.abs(x(a) - x(b)) + Math.abs(y(a) - y(b));
    }

    /**
     * Transitions into and out of a cell, the ones whose cost changes when it is (un)blocked.
     */
    Collection<Transition<Void, Integer>> transitionsOf(int cell) {
        List<Transition<Void, Integer>> result = new ArrayList<Transition<Void, Integer>>();
        for (Integer n : neighbours(cell)) {
            result.add(Transition.<Integer>create(n, cell));
            result.add(Transition.<Integer>create(cell, n));
        }
        return result;
    }

    SearchComponents<Void, Integer, Double> components(int start, final int goal) {
        TransitionFunction<Void, Integer> moves = new TransitionFunction<Void, Integer>() {
            @Override
            public Iterable<Transition<Void, Integer>> transitionsFrom(Integer state) {
                List<Transition<Void, Integer>> result = new ArrayList<Transition<Void, Integer>>();
                for (Integer n : neighbours(state)) {
                    result.add(Transition.create(state, n));
                }
                return result;
            }
        };
        CostFunction<Void, Integer, Double> cost = new CostFunction<Void, Integer, Double>() {
            @Override
            public Double evaluate(Transition<Void, Integer> transition) {
                if (blocked.contains(transition.getFromState()) || blocked.contains(transition.getState())) {
                    return Double.POSITIVE_INFINITY;
                }
                return 1d;
            }
        };
        HeuristicFunction<Integer, Double> heuristic = new HeuristicFunction<Integer, Double>() {
            @Override
            public Double estimate(Integer state) {
                return manhattan(state, goal);
            }
        };
        return new SearchComponents<Void, Integer, Double>(start, goal, cost, heuristic, moves, moves,
                BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());
    }

    /**
     * @return length of the shortest path between two free cells (BFS), or -1 if there is none.
     */
    int distance(int from, int to) {
        if (blocked.contains(from) || blocked.contains(to)) return -1;
        Map<Integer, Integer> dist = new HashMap<Integer, Integer>();
        Deque<Integer> queue = new ArrayDeque<Integer>();
        dist.put(from, 0);
        queue.add(from);
        while (!queue.isEmpty()) {
            int c = queue.poll();
            if (c == to) return dist.get(c);
            for (Integer n : neighbours(c)) {
                if (!blocked.contains(n) && !dist.containsKey(n)) {
                    dist.put(n, dist.get(c) + 1);
                    queue.add(n);
                }
            }
        }
        return -1;
    }

    /**
     * Checks that a path is made of moves between adjacent free cells.
     */
    boolean isValidPath(List<Integer> path) {
        for (int i = 0; i < path.size(); i++) {
            if (blocked.contains(path.get(i))) return false;
            if (i > 0 && manhattan(path.get(i - 1), path.get(i)) != 1) return false;
        }
        return true;
    }
}
