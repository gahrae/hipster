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

package es.usc.citius.hipster.algorithm;

import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.Collection;

/**
 * <p>
 * Implementation of D* Lite, an incremental search algorithm for an agent that moves
 * towards the goal while the costs of the transitions change (for example, a robot that
 * finds obstacles in its way). It is based on {@link LPAStar}, but it searches backwards,
 * from the goal to the current state of the agent, so the results of the previous searches
 * can be reused when the agent moves.
 * </p>
 *
 * <p>
 * The iterator returns the states expanded by the search (with paths from the goal) and, at
 * the end of each search, a node of the goal with the optimal path from the current state
 * (if the goal is reachable). Then {@code hasNext()} is false until the agent moves, with
 * {@link Iterator#moveTo(Object)}, or the costs change, with
 * {@link Iterator#addTransitionsChanged(Collection)}. The changed costs must be returned by
 * the cost function of the components, and transitions can be removed by returning the
 * maximum cost of the cost algebra (for example, {@code Double.POSITIVE_INFINITY}) or by
 * changing the transition functions. The components must define the goal and the
 * predecessor function.
 * </p>
 *
 * <p>
 * The heuristic estimates the cost between two states (the current state of the agent and
 * another one). It must not overestimate the cost, and it must satisfy the triangle
 * inequality. If no heuristic is given, it is 0.
 * </p>
 *
 * Original paper: Sven Koenig and Maxim Likhachev. <b>"D* Lite"</b>.
 * <i>Proceedings of the AAAI Conference on Artificial Intelligence (AAAI-02), pp. 476-483, 2002</i>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 */
public class DStarLite<A,S,C extends Comparable<C>> extends Algorithm<A,S,WeightedNode<A,S,C>> {

    /**
     * Estimation of the cost of the path between two states.
     *
     * @param <S> state type.
     * @param <C> cost type.
     */
    public interface Heuristic<S,C> {
        C estimate(S from, S to);
    }

    protected final SearchComponents<A,S,C> components;
    protected final Heuristic<S,C> heuristic;

    /**
     * @param components search components with the initial state of the agent, the goal,
     *                   the successor and predecessor functions and the costs
     * @param heuristic estimation of the cost between two states, or null to use 0
     */
    public DStarLite(SearchComponents<A,S,C> components, Heuristic<S,C> heuristic) {
        if (components.predecessorFunction() == null) {
            throw new IllegalArgumentException("D* Lite requires a predecessor function");
        }
        this.components = components;
        final C zero = components.costAlgebra().getIdentityElem();
        this.heuristic = heuristic != null ? heuristic : new Heuristic<S,C>() {
            @Override
            public C estimate(S from, S to) {
                return zero;
            }
        };
    }

    /**
     * Iterator that runs the searches.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A,S,C>> {
        private final LPAStar.IncrementalSearch<A,S,C> search;
        private final BinaryOperation<C> add = components.costAlgebra();
        private S current = components.getBegin();

        protected Iterator() {
            HeuristicFunction<S,C> fromCurrent = new HeuristicFunction<S,C>() {
                @Override
                public C estimate(S state) {
                    return heuristic.estimate(current, state);
                }
            };
            search = new LPAStar.IncrementalSearch<A,S,C>(add, fromCurrent, components.successorFunction(),
                    components.predecessorFunction(), components.costFunction(), components.getGoal(), true);
            search.start(current);
        }

        @Override
        public boolean hasNext() {
            return search.hasNext();
        }

        @Override
        public WeightedNode<A,S,C> next() {
            return search.next();
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        /**
         * Moves the agent to a new state (usually, the next state of the path found), so the
         * next search finds the path from there.
         *
         * @param state new state of the agent
         */
        public void moveTo(S state) {
            search.addToKm(heuristic.estimate(current, state));
            current = state;
            search.setTarget(state);
            search.replan();
        }

        /**
         * Tells the algorithm that the cost of some transitions has changed (or they have been
         * added or removed), so the next search takes them into account.
         *
         * @param transitions transitions whose cost changed
         */
        public void addTransitionsChanged(Collection<Transition<A,S>> transitions) {
            search.transitionsChanged(transitions);
        }

        /**
         * @return current state of the agent.
         */
        public S getCurrentState() {
            return current;
        }

        /**
         * @return goal node of the last search finished, with the path from the state of the
         * agent at that time (null if none, or the goal is not reachable).
         */
        public WeightedNode<A,S,C> getGoalNode() {
            return search.getSolution();
        }

        /**
         * @return number of states expanded by the current (or last) search.
         */
        public int getExpanded() {
            return search.getExpanded();
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
