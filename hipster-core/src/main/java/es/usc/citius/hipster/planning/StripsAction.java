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
 * A ground STRIPS action: it can be applied in a state that has all its preconditions; it then removes the
 * facts of its delete list and adds the facts of its add list. Facts are given by their number in the
 * {@link StripsProblem}.
 */
public final class StripsAction {
    private final String name;
    private final int[] preconditions;
    private final int[] add;
    private final int[] delete;
    private final double cost;

    StripsAction(String name, int[] preconditions, int[] add, int[] delete, double cost) {
        this.name = name;
        this.preconditions = preconditions;
        this.add = add;
        this.delete = delete;
        this.cost = cost;
    }

    /**
     * @return name with the arguments, like {@code stack(a,b)}
     */
    public String getName() {
        return name;
    }

    public double getCost() {
        return cost;
    }

    int[] preconditions() {
        return preconditions;
    }

    int[] addList() {
        return add;
    }

    int[] deleteList() {
        return delete;
    }

    /**
     * @return true if the state has every precondition of this action
     */
    public boolean isApplicable(StripsState state) {
        for (int p : preconditions) {
            if (!state.has(p)) return false;
        }
        return true;
    }

    /**
     * @return the state after applying this action (it must be applicable)
     */
    public StripsState apply(StripsState state) {
        return state.apply(delete, add);
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof StripsAction)) return false;
        StripsAction a = (StripsAction) o;
        return name.equals(a.name) && Arrays.equals(preconditions, a.preconditions) && Arrays.equals(add, a.add)
                && Arrays.equals(delete, a.delete) && cost == a.cost;
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }
}
