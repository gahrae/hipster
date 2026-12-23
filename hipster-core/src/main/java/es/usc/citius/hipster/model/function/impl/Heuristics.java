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

/**
 * Combinations of heuristic functions.
 *
 * <ul>
 *     <li>{@link #max}: the highest estimate of several heuristics. If each one never overestimates, neither
 *     does the maximum, and it is at least as informed as each of them: A* expands fewer or the same states.</li>
 *     <li>{@link #sum}: the sum of several heuristics. It only stays admissible when they count disjoint parts
 *     of the cost (for example, pattern databases of disjoint sets of tiles where each one only counts the
 *     moves of its own tiles).</li>
 * </ul>
 */
public final class Heuristics {

    private Heuristics() {
    }

    /**
     * @return a heuristic that returns the highest estimate of the given heuristics
     */
    @SafeVarargs
    public static <S, C extends Comparable<C>> HeuristicFunction<S, C> max(final HeuristicFunction<S, C>... heuristics) {
        if (heuristics.length == 0) throw new IllegalArgumentException("At least one heuristic is needed");
        return new HeuristicFunction<S, C>() {
            @Override
            public C estimate(S state) {
                C best = heuristics[0].estimate(state);
                for (int i = 1; i < heuristics.length; i++) {
                    C value = heuristics[i].estimate(state);
                    if (value.compareTo(best) > 0) best = value;
                }
                return best;
            }
        };
    }

    /**
     * @param addition operation that adds two costs (for example {@link BinaryOperation#doubleAdditionOp()})
     * @return a heuristic that returns the sum of the estimates of the given heuristics
     */
    @SafeVarargs
    public static <S, C extends Comparable<C>> HeuristicFunction<S, C> sum(final BinaryOperation<C> addition,
                                                                          final HeuristicFunction<S, C>... heuristics) {
        return new HeuristicFunction<S, C>() {
            @Override
            public C estimate(S state) {
                C total = addition.getIdentityElem();
                for (HeuristicFunction<S, C> h : heuristics) total = addition.apply(total, h.estimate(state));
                return total;
            }
        };
    }
}
