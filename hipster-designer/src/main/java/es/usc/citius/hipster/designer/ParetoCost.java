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

import es.usc.citius.hipster.model.function.BinaryFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;

/**
 * Two costs added up separately, compared by dominance: a cost is less than another when it is
 * no worse in both and better in one. The generated Java code has the same class.
 */
final class ParetoCost implements Comparable<ParetoCost> {

    static final BinaryOperation<ParetoCost> ALGEBRA = new BinaryOperation<ParetoCost>(
            new BinaryFunction<ParetoCost>() {
                @Override
                public ParetoCost apply(ParetoCost a, ParetoCost b) {
                    return new ParetoCost(a.first + b.first, a.second + b.second);
                }
            },
            new ParetoCost(0, 0), new ParetoCost(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY));

    final double first;
    final double second;

    ParetoCost(double first, double second) {
        this.first = first;
        this.second = second;
    }

    boolean dominates(ParetoCost o) {
        return first <= o.first && second <= o.second && (first < o.first || second < o.second);
    }

    @Override
    public int compareTo(ParetoCost o) {
        if (dominates(o)) return -1;
        if (o.dominates(this)) return 1;
        return 0;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ParetoCost && ((ParetoCost) o).first == first && ((ParetoCost) o).second == second;
    }

    @Override
    public int hashCode() {
        long a = Double.doubleToLongBits(first);
        long b = Double.doubleToLongBits(second);
        return (int) (a ^ (a >>> 32)) * 31 + (int) (b ^ (b >>> 32));
    }

    @Override
    public String toString() {
        return "(" + first + ", " + second + ")";
    }
}
