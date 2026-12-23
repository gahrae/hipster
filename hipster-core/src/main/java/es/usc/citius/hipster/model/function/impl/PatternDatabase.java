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

package es.usc.citius.hipster.model.function.impl;

import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.util.Function;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * <p>
 * A pattern database: a heuristic that looks up the exact cost of solving an <i>abstraction</i> of the
 * problem, computed once in advance. The abstraction maps each state to a simpler pattern that keeps only
 * part of the information (for example, in the 15-puzzle, the positions of tiles 1 to 7, the other tiles
 * being indistinguishable). Every move of the problem must be a move between the patterns of its states,
 * so the cost of solving the pattern never exceeds the cost of solving the state: the heuristic never
 * overestimates.
 * </p>
 *
 * <p>
 * The database is built with a breadth-first search backwards from the abstract goal(s), so moves cost 1
 * (the database stores the number of moves). The function given is the predecessor function of the
 * patterns; for problems whose moves can be undone (sliding puzzles, Rubik's cube, Top Spin) it is the
 * same as the successor function. Patterns that weren't reached (or beyond {@code maxEntries}) estimate
 * {@code defaultValue}, 0 unless given, which keeps the heuristic admissible.
 * </p>
 *
 * <p>
 * Combine several databases with {@link Heuristics#max}, or with {@link Heuristics#sum} when they count
 * disjoint sets of moves.
 * </p>
 *
 * @param <S> type of the states of the problem
 * @param <P> type of the patterns (with {@code equals} and {@code hashCode})
 */
public class PatternDatabase<S, P> implements HeuristicFunction<S, Double> {
    private final Map<P, Integer> distances;
    private final Function<S, P> abstraction;
    private final double defaultValue;

    private PatternDatabase(Map<P, Integer> distances, Function<S, P> abstraction, double defaultValue) {
        this.distances = distances;
        this.abstraction = abstraction;
        this.defaultValue = defaultValue;
    }

    /**
     * Builds a pattern database with every pattern that can reach the goal patterns.
     *
     * @param goals patterns of the goal states
     * @param predecessors patterns from which a pattern can be reached in one move
     * @param abstraction pattern of each state
     */
    public static <S, P> PatternDatabase<S, P> build(Iterable<P> goals, Function<P, Iterable<P>> predecessors,
                                                     Function<S, P> abstraction) {
        return build(goals, predecessors, abstraction, Integer.MAX_VALUE);
    }

    /**
     * Builds a pattern database with at most {@code maxEntries} patterns (the closest ones to the goal).
     */
    public static <S, P> PatternDatabase<S, P> build(Iterable<P> goals, Function<P, Iterable<P>> predecessors,
                                                     Function<S, P> abstraction, int maxEntries) {
        Map<P, Integer> distances = new HashMap<P, Integer>();
        Deque<P> queue = new ArrayDeque<P>();
        for (P goal : goals) {
            if (!distances.containsKey(goal) && distances.size() < maxEntries) {
                distances.put(goal, 0);
                queue.add(goal);
            }
        }
        while (!queue.isEmpty() && distances.size() < maxEntries) {
            P pattern = queue.poll();
            int d = distances.get(pattern);
            for (P previous : predecessors.apply(pattern)) {
                if (!distances.containsKey(previous)) {
                    distances.put(previous, d + 1);
                    queue.add(previous);
                    if (distances.size() >= maxEntries) break;
                }
            }
        }
        // Breadth-first search assigns the distances in increasing order, so the ones stored are exact
        return new PatternDatabase<S, P>(distances, abstraction, 0d);
    }

    /**
     * @return a copy of this database that estimates {@code value} for the patterns it doesn't have. Only use
     * a value that never overestimates: for a database built with every pattern up to distance d (and none
     * beyond), d + 1.
     */
    public PatternDatabase<S, P> withDefault(double value) {
        return new PatternDatabase<S, P>(distances, abstraction, value);
    }

    @Override
    public Double estimate(S state) {
        Integer d = distances.get(abstraction.apply(state));
        return d != null ? d.doubleValue() : defaultValue;
    }

    /**
     * @return the distance stored for a pattern, or null
     */
    public Integer get(P pattern) {
        return distances.get(pattern);
    }

    /**
     * @return number of patterns stored
     */
    public int size() {
        return distances.size();
    }

    /**
     * @return the patterns and their distances to the goal
     */
    public Map<P, Integer> entries() {
        return Collections.unmodifiableMap(distances);
    }
}
