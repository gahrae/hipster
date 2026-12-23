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
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * <p>
 * LRTA* (Learning Real-Time A*): an agent-centred search. Instead of planning the whole path before
 * moving, the agent looks only at the states next to it, moves to the one with the lowest cost plus
 * estimate, and first raises the estimate of the state it leaves to that value (it learns). It needs
 * constant time per move, so it suits agents that must act at once (game characters, robots), and it
 * works with partial knowledge of the problem.
 * </p>
 *
 * <p>
 * The iterator returns the node of the agent after each move: its path is the walk of the agent so far
 * (states can repeat). When the agent reaches the goal, a new trial starts from the initial state with
 * the estimates learned, up to {@code trials} trials, or until a trial learns nothing new: then, with a
 * heuristic that never overestimates, the path of the last trial is optimal. In a finite space where the
 * goal can be reached from every state, each trial reaches the goal; when it can't, the agent wanders
 * forever, so use a limit ({@link Algorithm#search(es.usc.citius.hipster.util.Predicate, int)}).
 * </p>
 *
 * Richard E. Korf. <b>"Real-Time Heuristic Search"</b>. <i>Artificial Intelligence</i> 42(2-3):189-211, 1990.
 *
 * @param <A> type of the actions
 * @param <S> type of the states
 * @param <C> type of the cost
 */
public class LRTAStar<A, S, C extends Comparable<C>> extends Algorithm<A, S, WeightedNode<A, S, C>> {
    protected final S begin;
    protected final S goal;
    protected final TransitionFunction<A, S> successors;
    protected final CostFunction<A, S, C> costFunction;
    protected final HeuristicFunction<S, C> heuristic;
    protected final BinaryOperation<C> add;
    protected final int trials;

    /**
     * @param components search components with the initial state, the goal, the successor function, the
     *                   cost function, the heuristic and the cost addition
     * @param trials maximum number of trials (1 or more)
     */
    public LRTAStar(SearchComponents<A, S, C> components, int trials) {
        if (trials < 1) throw new IllegalArgumentException("The number of trials must be 1 or more, but was " + trials);
        if (components.getGoal() == null) throw new IllegalArgumentException("The components must have a goal");
        this.begin = components.getBegin();
        this.goal = components.getGoal();
        this.successors = components.successorFunction();
        this.costFunction = components.costFunction();
        this.heuristic = components.heuristicFunction();
        this.add = components.costAlgebra();
        this.trials = trials;
    }

    /**
     * Iterator of the moves of the agent.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A, S, C>> {
        private final Map<S, C> learned = new HashMap<S, C>();
        private WeightedNode<A, S, C> current;
        private WeightedNode<A, S, C> next;
        private boolean finished;
        private int trial = 1;
        private boolean learnedInTrial;

        protected Iterator() {
        }

        /** Estimate of a state: the value learned, or the heuristic. */
        public C estimate(S state) {
            C value = learned.get(state);
            return value != null ? value : heuristic.estimate(state);
        }

        private WeightedNode<A, S, C> root() {
            C zero = add.getIdentityElem();
            C h = estimate(begin);
            return new WeightedNode<A, S, C>(null, begin, null, zero, h, add.apply(zero, h));
        }

        @Override
        public boolean hasNext() {
            if (next == null && !finished) next = computeNext();
            return next != null;
        }

        @Override
        public WeightedNode<A, S, C> next() {
            if (!hasNext()) throw new NoSuchElementException();
            WeightedNode<A, S, C> node = next;
            next = null;
            return node;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private WeightedNode<A, S, C> computeNext() {
            if (current == null) {
                current = root();
                return current;
            }
            if (current.state().equals(goal)) {
                // End of a trial: another one if this one learned something
                if (trial >= trials || !learnedInTrial) {
                    finished = true;
                    return null;
                }
                trial++;
                learnedInTrial = false;
                current = root();
                return current;
            }
            S state = current.state();
            Transition<A, S> bestTransition = null;
            C bestStep = null;
            C bestF = null;
            for (Transition<A, S> t : successors.transitionsFrom(state)) {
                C step = costFunction.evaluate(t);
                C f = add.apply(step, estimate(t.getState()));
                if (bestF == null || f.compareTo(bestF) < 0) {
                    bestF = f;
                    bestStep = step;
                    bestTransition = t;
                }
            }
            if (bestTransition == null) {
                // Dead end: the agent can't move
                finished = true;
                return null;
            }
            // Learn: the estimate of the state left is at least the best cost through a neighbour
            if (bestF.compareTo(estimate(state)) > 0) {
                learned.put(state, bestF);
                learnedInTrial = true;
            }
            S to = bestTransition.getState();
            C g = add.apply(current.getCost(), bestStep);
            C h = estimate(to);
            current = new WeightedNode<A, S, C>(current, to, bestTransition.getAction(), g, h, add.apply(g, h));
            return current;
        }

        /**
         * @return number of the current trial, from 1
         */
        public int getTrial() {
            return trial;
        }

        /**
         * @return the estimates learned (only the states whose estimate changed)
         */
        public Map<S, C> getLearned() {
            return Collections.unmodifiableMap(learned);
        }

        /**
         * @return true when the last trial ended without learning anything (its path is then optimal with an
         * admissible heuristic)
         */
        public boolean hasConverged() {
            return finished && current != null && current.state().equals(goal) && !learnedInTrial;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
