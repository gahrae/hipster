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

/**
 * Domain-independent heuristics of a {@link StripsProblem}. All but {@link #NONE} and
 * {@link #GOAL_COUNT} are computed on the delete relaxation: the problem where actions never delete facts.
 */
public enum StripsHeuristic {
    /** Estimates 0: the search is uninformed. */
    NONE(true),
    /** Number of goal facts that are false. Not admissible in general (one action can achieve several goals). */
    GOAL_COUNT(false),
    /**
     * h_max: the cost of the most expensive goal fact in the relaxed problem, where the cost of a fact is the
     * cheapest action that adds it plus the cost of its most expensive precondition. Admissible but weak.
     */
    MAX(true),
    /**
     * h_add: like h_max but adding up the costs of the preconditions and of the goal facts. Well informed,
     * but not admissible (it counts shared actions several times). Good with greedy best-first or weighted A*.
     */
    ADD(false),
    /**
     * h_FF: the cost of a relaxed plan extracted from the best supporters of h_add (each action counted once).
     * Usually the best informed of these, not admissible. The heuristic of the FF planner.
     */
    FF(false);

    private final boolean admissible;

    StripsHeuristic(boolean admissible) {
        this.admissible = admissible;
    }

    /**
     * @return true if the heuristic never overestimates the cost of an optimal plan
     */
    public boolean isAdmissible() {
        return admissible;
    }
}
