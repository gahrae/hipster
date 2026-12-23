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

package es.usc.citius.hipster.algorithm.mapf;

import es.usc.citius.hipster.util.Function;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Number of moves from each state to a goal, by breadth-first search backwards from the goal: the
 * heuristic of the agents (exact without other agents).
 */
final class Distances<S> {
    private final Map<S, Integer> distance = new HashMap<S, Integer>();

    Distances(S goal, Function<S, Iterable<S>> predecessors) {
        Deque<S> queue = new ArrayDeque<S>();
        distance.put(goal, 0);
        queue.add(goal);
        while (!queue.isEmpty()) {
            S s = queue.poll();
            int d = distance.get(s);
            for (S p : predecessors.apply(s)) {
                if (!distance.containsKey(p)) {
                    distance.put(p, d + 1);
                    queue.add(p);
                }
            }
        }
    }

    /** @return the number of moves to the goal, or -1 if it can't be reached */
    int to(S state) {
        Integer d = distance.get(state);
        return d != null ? d : -1;
    }
}
