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

package es.usc.citius.hipster.planning;

import java.util.Arrays;

/**
 * A state of a {@link StripsProblem}: the set of facts that are true. Immutable, with {@code equals} and
 * {@code hashCode} on the facts, so it can be used as the state of any search algorithm.
 */
public final class StripsState {
    private final StripsProblem problem;
    private final long[] bits;
    private final int hash;

    StripsState(StripsProblem problem, long[] bits) {
        this.problem = problem;
        this.bits = bits;
        this.hash = Arrays.hashCode(bits);
    }

    /**
     * @return true if the fact with this number is true in the state
     */
    public boolean has(int fact) {
        return (bits[fact >>> 6] & (1L << (fact & 63))) != 0;
    }

    /**
     * @return true if the fact (written like {@code on(a,b)}) is true in the state
     */
    public boolean has(String fact) {
        Integer id = problem.factId(fact);
        return id != null && has(id);
    }

    StripsState apply(int[] delete, int[] add) {
        long[] next = bits.clone();
        for (int f : delete) next[f >>> 6] &= ~(1L << (f & 63));
        for (int f : add) next[f >>> 6] |= 1L << (f & 63);
        return new StripsState(problem, next);
    }

    /**
     * @return number of facts that are true
     */
    public int size() {
        int n = 0;
        for (long b : bits) n += Long.bitCount(b);
        return n;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StripsState)) return false;
        StripsState s = (StripsState) o;
        return hash == s.hash && Arrays.equals(bits, s.bits);
    }

    @Override
    public int hashCode() {
        return hash;
    }

    /**
     * @return the facts that are true, in the order of the problem, separated by spaces
     */
    @Override
    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int f = 0; f < problem.factCount(); f++) {
            if (has(f)) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(problem.fact(f));
            }
        }
        return sb.toString();
    }
}
