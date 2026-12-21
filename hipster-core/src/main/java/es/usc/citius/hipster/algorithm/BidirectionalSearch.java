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
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * <p>
 * Bidirectional uniform-cost search (bidirectional Dijkstra). It runs two searches at the
 * same time: one forward from the initial state, using the successor function, and one
 * backward from the goal state, using the predecessor function. At each step it expands
 * the side whose next node is cheaper. It stops when the cheapest unexpanded nodes of both
 * sides cannot improve the best path found where the two searches meet, so the path found
 * is optimal (for non-negative costs). The heuristic, if any, is not used.
 * </p>
 *
 * <p>
 * The iterator returns the nodes expanded by both searches. The nodes of the backward
 * search have paths from the goal state (except the goal itself, which is not returned
 * by the backward search). The last node returned is the goal node, with
 * the full path from the initial state (built joining both halves). If the goal is not
 * reachable, the iterator ends without returning it.
 * </p>
 *
 * <p>
 * The problem is defined with {@link SearchComponents}, which must have a predecessor
 * function: for a state, the transitions to the states with a transition towards it
 * ({@code transition.getState()} is the predecessor and the action is the one of the
 * transition from the predecessor to the state).
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Bidirectional_search">this article of the Wikipedia</a> about bidirectional search.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 */
public class BidirectionalSearch<A,S,C extends Comparable<C>> extends Algorithm<A,S,WeightedNode<A,S,C>> {
    protected final S begin;
    protected final S goal;
    protected final TransitionFunction<A,S> successors;
    protected final TransitionFunction<A,S> predecessors;
    protected final CostFunction<A,S,C> costFunction;
    protected final BinaryOperation<C> add;

    public BidirectionalSearch(SearchComponents<A,S,C> components) {
        if (components.predecessorFunction() == null) {
            throw new IllegalArgumentException("Bidirectional search requires a predecessor function");
        }
        this.begin = components.getBegin();
        this.goal = components.getGoal();
        this.successors = components.successorFunction();
        this.predecessors = components.predecessorFunction();
        this.costFunction = components.costFunction();
        this.add = components.costAlgebra();
    }

    /**
     * One of the two searches. Nodes keep their path from the root of the search
     * (the initial state for the forward search, the goal for the backward search).
     */
    private class Side {
        final boolean forward;
        final Map<S, WeightedNode<A,S,C>> best = new HashMap<S, WeightedNode<A,S,C>>();
        final Set<S> expanded = new HashSet<S>();
        final PriorityQueue<WeightedNode<A,S,C>> queue = new PriorityQueue<WeightedNode<A,S,C>>(11,
                new Comparator<WeightedNode<A,S,C>>() {
                    @Override
                    public int compare(WeightedNode<A,S,C> a, WeightedNode<A,S,C> b) {
                        return a.getCost().compareTo(b.getCost());
                    }
                });

        Side(S root, boolean forward) {
            this.forward = forward;
            C zero = add.getIdentityElem();
            WeightedNode<A,S,C> node = new WeightedNode<A,S,C>(null, root, null, zero, zero, zero);
            best.put(root, node);
            queue.add(node);
        }

        /**
         * @return cheapest node not expanded yet, or null if there is none.
         */
        WeightedNode<A,S,C> top() {
            while (!queue.isEmpty()) {
                WeightedNode<A,S,C> node = queue.peek();
                if (expanded.contains(node.state()) || best.get(node.state()) != node) {
                    queue.poll();
                } else {
                    return node;
                }
            }
            return null;
        }

        /**
         * Edge cost between two adjacent states, in the direction of the search.
         */
        C edgeCost(S from, A action, S to) {
            // The backward search walks the transition to -> from in reverse
            return forward ? costFunction.evaluate(Transition.create(from, action, to))
                    : costFunction.evaluate(Transition.create(to, action, from));
        }

        Iterable<Transition<A,S>> transitionsFrom(S state) {
            return forward ? successors.transitionsFrom(state) : predecessors.transitionsFrom(state);
        }
    }

    /**
     * Iterator that expands one node of one of the two searches at each step.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A,S,C>> {
        private final Side forward = new Side(begin, true);
        private final Side backward = new Side(goal, false);
        // Cost and state of the best meeting point found so far
        private C bestCost;
        private S meeting;
        private WeightedNode<A,S,C> next;
        private boolean finished = false;

        protected Iterator() {
            if (begin.equals(goal)) {
                bestCost = add.getIdentityElem();
                meeting = begin;
            }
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
            while (true) {
                WeightedNode<A,S,C> node = step();
                // The root of the backward search (the goal, with cost 0) is expanded but not
                // returned: only nodes with a path from the initial state can have the goal state
                if (node == null || node.previousNode() != null || !node.state().equals(goal) || begin.equals(goal)
                        || finished) {
                    return node;
                }
            }
        }

        /**
         * Expands the next node (or finishes the search) and returns the node to return.
         */
        private WeightedNode<A,S,C> step() {
            WeightedNode<A,S,C> f = forward.top();
            WeightedNode<A,S,C> b = backward.top();
            boolean stop;
            if (bestCost == null) {
                // No path yet: if one side has nothing left to expand, the goal is unreachable
                stop = (f == null || b == null);
                if (stop) {
                    finished = true;
                    return null;
                }
            } else {
                stop = f == null || b == null || add.apply(f.getCost(), b.getCost()).compareTo(bestCost) >= 0;
            }
            if (stop) {
                finished = true;
                return joinPath();
            }
            Side side = f.getCost().compareTo(b.getCost()) <= 0 ? forward : backward;
            Side other = side == forward ? backward : forward;
            WeightedNode<A,S,C> node = side == forward ? f : b;
            side.expanded.add(node.state());
            for (Transition<A,S> transition : side.transitionsFrom(node.state())) {
                S successor = transition.getState();
                if (side.expanded.contains(successor)) continue;
                C cost = add.apply(node.getCost(), side.edgeCost(node.state(), transition.getAction(), successor));
                WeightedNode<A,S,C> current = side.best.get(successor);
                if (current == null || cost.compareTo(current.getCost()) < 0) {
                    WeightedNode<A,S,C> child = new WeightedNode<A,S,C>(node, successor, transition.getAction(),
                            cost, add.getIdentityElem(), cost);
                    side.best.put(successor, child);
                    side.queue.add(child);
                    // Check if the searches meet at this state
                    WeightedNode<A,S,C> opposite = other.best.get(successor);
                    if (opposite != null) {
                        C total = add.apply(cost, opposite.getCost());
                        if (bestCost == null || total.compareTo(bestCost) < 0) {
                            bestCost = total;
                            meeting = successor;
                        }
                    }
                }
            }
            return node;
        }

        /**
         * Builds the goal node with the path from the initial state: the forward path to the
         * meeting state, followed by the backward path from the meeting state to the goal.
         */
        private WeightedNode<A,S,C> joinPath() {
            WeightedNode<A,S,C> node = forward.best.get(meeting);
            // Walk the backward path from the meeting state to the goal
            WeightedNode<A,S,C> back = backward.best.get(meeting);
            while (back.previousNode() != null) {
                S nextState = back.previousNode().state();
                A action = back.action();
                C cost = add.apply(node.getCost(), costFunction.evaluate(Transition.create(node.state(), action, nextState)));
                node = new WeightedNode<A,S,C>(node, nextState, action, cost, add.getIdentityElem(), cost);
                back = back.previousNode();
            }
            return node;
        }

        /**
         * @return number of states expanded by the forward search.
         */
        public int getForwardExpanded() {
            return forward.expanded.size();
        }

        /**
         * @return number of states expanded by the backward search.
         */
        public int getBackwardExpanded() {
            return backward.expanded.size();
        }

        /**
         * @return state where the best path found joins both searches, or null if none.
         */
        public S getMeetingState() {
            return meeting;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
