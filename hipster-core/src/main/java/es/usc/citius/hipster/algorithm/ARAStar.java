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
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * <p>
 * Implementation of ARA* (Anytime Repairing A*). It runs a series of weighted A* searches
 * with the heuristic multiplied by a factor epsilon, starting with a high epsilon (which
 * finds a solution quickly) and decreasing it until it reaches 1 (which finds the optimal
 * solution). Each solution costs at most epsilon times the optimal cost (with an admissible
 * heuristic). Each search reuses the work of the previous one: states are expanded at most
 * once per search, and the states whose cost improved after their expansion are kept in a
 * list of inconsistent states and searched again in the next one.
 * </p>
 *
 * <p>
 * The iterator returns the nodes expanded by each search and, at the end of each search,
 * the goal node with the solution found (with cost not greater than the previous one). The
 * first node returned with the goal state is therefore the first (suboptimal) solution, and
 * the last one is optimal. Use {@link Iterator#getSolutions()} to get all of them.
 * </p>
 *
 * <a href="http://papers.nips.cc/paper/2382-ara-anytime-a-with-provable-bounds-on-sub-optimality">Original paper</a>:
 * Maxim Likhachev, Geoff Gordon and Sebastian Thrun. <b>"ARA*: Anytime A* with Provable Bounds on Sub-Optimality"</b>.
 * <i>Advances in Neural Information Processing Systems 16 (NIPS 2003)</i>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 */
public class ARAStar<A,S,C extends Comparable<C>> extends Algorithm<A,S,WeightedNode<A,S,C>> {
    protected final S begin;
    protected final S goal;
    protected final TransitionFunction<A,S> successors;
    protected final CostFunction<A,S,C> costFunction;
    protected final HeuristicFunction<S,C> heuristic;
    protected final BinaryOperation<C> add;
    protected final ScalarOperation<C> scale;
    protected final double initialEpsilon;
    protected final double epsilonDecrement;

    /**
     * @param components search components with the initial state, the goal, the heuristic
     *                   and the cost operations (including the scale operation)
     * @param initialEpsilon factor of the heuristic in the first search (1 or greater)
     * @param epsilonDecrement amount subtracted from epsilon after each search (greater than 0)
     */
    public ARAStar(SearchComponents<A,S,C> components, double initialEpsilon, double epsilonDecrement) {
        if (Double.isNaN(initialEpsilon) || initialEpsilon < 1) {
            throw new IllegalArgumentException("The initial epsilon must be 1 or greater, but was " + initialEpsilon);
        }
        if (Double.isNaN(epsilonDecrement) || epsilonDecrement <= 0) {
            throw new IllegalArgumentException("The epsilon decrement must be greater than 0, but was " + epsilonDecrement);
        }
        if (components.scaleAlgebra() == null) {
            throw new IllegalArgumentException("ARA* requires a scale operation for the costs");
        }
        this.begin = components.getBegin();
        this.goal = components.getGoal();
        this.successors = components.successorFunction();
        this.costFunction = components.costFunction();
        this.heuristic = components.heuristicFunction();
        this.add = components.costAlgebra();
        this.scale = components.scaleAlgebra();
        this.initialEpsilon = initialEpsilon;
        this.epsilonDecrement = epsilonDecrement;
    }

    /**
     * Iterator that runs the searches with decreasing epsilon.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A,S,C>> {
        private double epsilon = initialEpsilon;
        // Best node (lowest cost) found for each state
        private final Map<S, WeightedNode<A,S,C>> best = new HashMap<S, WeightedNode<A,S,C>>();
        private PriorityQueue<WeightedNode<A,S,C>> open;
        private final Set<S> closed = new HashSet<S>();
        private final Set<S> inconsistent = new HashSet<S>();
        private final List<WeightedNode<A,S,C>> solutions = new ArrayList<WeightedNode<A,S,C>>();
        private WeightedNode<A,S,C> next;
        private boolean finished = false;

        protected Iterator() {
            C zero = add.getIdentityElem();
            C h = heuristic.estimate(begin);
            WeightedNode<A,S,C> root = new WeightedNode<A,S,C>(null, begin, null, zero, h, add.apply(zero, h));
            best.put(begin, root);
            open = newQueue();
            open.add(root);
        }

        private C f(WeightedNode<A,S,C> node) {
            return add.apply(node.getCost(), scale.scale(node.getEstimation(), epsilon));
        }

        private PriorityQueue<WeightedNode<A,S,C>> newQueue() {
            return new PriorityQueue<WeightedNode<A,S,C>>(11, new Comparator<WeightedNode<A,S,C>>() {
                @Override
                public int compare(WeightedNode<A,S,C> a, WeightedNode<A,S,C> b) {
                    return f(a).compareTo(f(b));
                }
            });
        }

        /**
         * @return node with the lowest f in the open list (removing outdated entries), or null.
         */
        private WeightedNode<A,S,C> topOpen() {
            while (!open.isEmpty()) {
                WeightedNode<A,S,C> node = open.peek();
                if (closed.contains(node.state()) || best.get(node.state()) != node) {
                    open.poll();
                } else {
                    return node;
                }
            }
            return null;
        }

        @Override
        public boolean hasNext() {
            if (next == null && !finished) {
                next = computeNext();
            }
            return next != null;
        }

        @Override
        public WeightedNode<A,S,C> next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            WeightedNode<A,S,C> current = next;
            next = null;
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private WeightedNode<A,S,C> computeNext() {
            WeightedNode<A,S,C> top = topOpen();
            WeightedNode<A,S,C> goalNode = best.get(goal);
            // The current search goes on while the goal can still be improved:
            // f(goal) = g(goal) > min f in the open list
            if (top != null && (goalNode == null || goalNode.getCost().compareTo(f(top)) > 0)) {
                open.poll();
                expand(top);
                return top;
            }
            // End of the current search
            if (goalNode == null) {
                // The goal is not reachable
                finished = true;
                return null;
            }
            solutions.add(goalNode);
            if (epsilon <= 1) {
                finished = true;
            } else {
                startNextSearch();
            }
            return goalNode;
        }

        private void expand(WeightedNode<A,S,C> node) {
            closed.add(node.state());
            for (Transition<A,S> transition : successors.transitionsFrom(node.state())) {
                S successor = transition.getState();
                C cost = add.apply(node.getCost(), costFunction.evaluate(transition));
                WeightedNode<A,S,C> current = best.get(successor);
                if (current == null || cost.compareTo(current.getCost()) < 0) {
                    C h = heuristic.estimate(successor);
                    WeightedNode<A,S,C> child = new WeightedNode<A,S,C>(node, successor, transition.getAction(),
                            cost, h, add.apply(cost, h));
                    best.put(successor, child);
                    if (closed.contains(successor)) {
                        // Already expanded in this search: repair it in the next one
                        inconsistent.add(successor);
                    } else {
                        open.add(child);
                    }
                }
            }
        }

        private void startNextSearch() {
            epsilon = Math.max(1d, epsilon - epsilonDecrement);
            PriorityQueue<WeightedNode<A,S,C>> queue = newQueue();
            // Open = open + inconsistent states, ordered with the new epsilon
            Set<S> states = new HashSet<S>(inconsistent);
            for (WeightedNode<A,S,C> node : open) {
                if (!closed.contains(node.state()) && best.get(node.state()) == node) {
                    states.add(node.state());
                }
            }
            for (S state : states) {
                queue.add(best.get(state));
            }
            open = queue;
            inconsistent.clear();
            closed.clear();
        }

        /**
         * @return epsilon of the current search.
         */
        public double getEpsilon() {
            return epsilon;
        }

        /**
         * @return goal nodes of the solutions found so far, one per finished search.
         */
        public List<WeightedNode<A,S,C>> getSolutions() {
            return Collections.unmodifiableList(solutions);
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
