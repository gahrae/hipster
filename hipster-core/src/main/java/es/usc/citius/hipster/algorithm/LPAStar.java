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

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.TreeSet;

/**
 * <p>
 * Implementation of LPA* (Lifelong Planning A*), an incremental version of A*. The first
 * search finds the optimal path like A*. When the costs of some transitions change, the
 * algorithm is told which ones with {@link Iterator#addTransitionsChanged(Collection)}, and
 * the next search reuses the results of the previous one: it only expands the states whose
 * cost to the initial state is affected by the changes.
 * </p>
 *
 * <p>
 * Each state keeps its cost from the initial state (g) and a one-step lookahead value
 * (rhs: the lowest g of a predecessor plus the cost of the transition). States where both
 * differ are inconsistent and are kept in a queue, ordered by [min(g, rhs) + h, min(g, rhs)].
 * </p>
 *
 * <p>
 * The iterator returns the states expanded by the search, and at the end of each search the
 * goal node with the optimal path (if the goal is reachable). Then {@code hasNext()} is false
 * until some transitions are changed. The changed costs must be returned by the cost function
 * of the components, and transitions can be removed by returning the maximum cost of the cost
 * algebra (for example, {@code Double.POSITIVE_INFINITY}) or by changing the transition functions.
 * The components must define the goal and the predecessor function.
 * </p>
 *
 * Original paper: Sven Koenig, Maxim Likhachev and David Furcy. <b>"Lifelong Planning A*"</b>.
 * <i>Artificial Intelligence, vol. 155, pp. 93-146, 2004</i>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 */
public class LPAStar<A,S,C extends Comparable<C>> extends Algorithm<A,S,WeightedNode<A,S,C>> {
    protected final S begin;
    protected final S goal;
    protected final TransitionFunction<A,S> successors;
    protected final TransitionFunction<A,S> predecessors;
    protected final CostFunction<A,S,C> costFunction;
    protected final HeuristicFunction<S,C> heuristic;
    protected final BinaryOperation<C> add;

    public LPAStar(SearchComponents<A,S,C> components) {
        if (components.predecessorFunction() == null) {
            throw new IllegalArgumentException("LPA* requires a predecessor function");
        }
        this.begin = components.getBegin();
        this.goal = components.getGoal();
        this.successors = components.successorFunction();
        this.predecessors = components.predecessorFunction();
        this.costFunction = components.costFunction();
        this.heuristic = components.heuristicFunction();
        this.add = components.costAlgebra();
    }

    /**
     * Iterator that runs the searches.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A,S,C>> {
        private final IncrementalSearch<A,S,C> search;

        protected Iterator() {
            search = new IncrementalSearch<A,S,C>(add, heuristic, successors, predecessors, costFunction, begin, false);
            search.start(goal);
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
         * Tells the algorithm that the cost of some transitions has changed (or they have been
         * added or removed), so the next search takes them into account.
         *
         * @param transitions transitions whose cost changed
         */
        public void addTransitionsChanged(Collection<Transition<A,S>> transitions) {
            search.transitionsChanged(transitions);
        }

        /**
         * @return goal node of the last search finished (null if none, or the goal is not reachable).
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

    /**
     * Common implementation of LPA* and D* Lite. It computes the cost of the paths from
     * the root (the initial state in LPA*, the goal in D* Lite, which searches backwards)
     * to every state, until the cost of the target (the goal in LPA*, the current state in
     * D* Lite) is known. When {@code backward} is true, the search uses the predecessor
     * function to expand the states, and the paths go from the target to the root.
     */
    static class IncrementalSearch<A,S,C extends Comparable<C>> {
        private final BinaryOperation<C> add;
        private final HeuristicFunction<S,C> heuristic;
        private final TransitionFunction<A,S> forward;
        private final TransitionFunction<A,S> backwardFn;
        private final CostFunction<A,S,C> costFunction;
        private final S root;
        private final boolean backward;
        // State whose cost is searched (the goal in LPA*, the current state in D* Lite). The
        // heuristic estimates the cost between it and a state
        private S target;
        // A missing value means infinity
        private final Map<S,C> g = new HashMap<S,C>();
        private final Map<S,C> rhs = new HashMap<S,C>();
        private final Map<S,Transition<A,S>> parent = new HashMap<S,Transition<A,S>>();
        private final Map<S,Key> keys = new HashMap<S,Key>();
        private final TreeSet<Key> queue = new TreeSet<Key>();
        private C km;
        private long ids = 0;
        private int expanded = 0;
        private boolean planning = true;
        private WeightedNode<A,S,C> solution;
        private WeightedNode<A,S,C> next;

        IncrementalSearch(BinaryOperation<C> add, HeuristicFunction<S,C> heuristic, TransitionFunction<A,S> successors,
                          TransitionFunction<A,S> predecessors, CostFunction<A,S,C> costFunction, S root, boolean backward) {
            this.add = add;
            this.heuristic = heuristic;
            this.costFunction = costFunction;
            this.root = root;
            this.backward = backward;
            // Transitions to the states whose values depend on a state (forward) and
            // transitions to the states the value of a state depends on (backwardFn)
            this.forward = backward ? predecessors : successors;
            this.backwardFn = backward ? successors : predecessors;
            this.km = add.getIdentityElem();
        }

        private class Key implements Comparable<Key> {
            final S state;
            final C k1;
            final C k2;
            final long id;

            Key(S state, C k1, C k2) {
                this.state = state;
                this.k1 = k1;
                this.k2 = k2;
                this.id = ids++;
            }

            @Override
            public int compareTo(Key o) {
                int c = compareValues(o);
                if (c != 0) return c;
                return id < o.id ? -1 : (id > o.id ? 1 : 0);
            }

            int compareValues(Key o) {
                int c = compare(k1, o.k1);
                return c != 0 ? c : compare(k2, o.k2);
            }
        }

        // Treats the maximum element of the cost algebra as infinity
        private boolean isInfinite(C value) {
            return value == null || (add.getMaxElem() != null && value.compareTo(add.getMaxElem()) >= 0);
        }

        private int compare(C a, C b) {
            boolean ia = isInfinite(a), ib = isInfinite(b);
            if (ia || ib) return ia == ib ? 0 : (ia ? 1 : -1);
            return a.compareTo(b);
        }

        private C plus(C a, C b) {
            if (isInfinite(a) || isInfinite(b)) return null;
            C sum = add.apply(a, b);
            return isInfinite(sum) ? null : sum;
        }

        private C g(S s) {
            return g.get(s);
        }

        private C rhs(S s) {
            return s.equals(root) ? add.getIdentityElem() : rhs.get(s);
        }

        private void setG(S s, C value) {
            if (isInfinite(value)) g.remove(s); else g.put(s, value);
        }

        /**
         * Cost of the transition between two adjacent states, in the direction of the
         * paths of the problem (from the initial state to the goal).
         */
        private C cost(S from, A action, S to) {
            return costFunction.evaluate(Transition.create(from, action, to));
        }

        private Key key(S s) {
            C m = compare(g(s), rhs(s)) <= 0 ? g(s) : rhs(s);
            if (isInfinite(m)) return new Key(s, null, null);
            return new Key(s, plus(plus(m, heuristic.estimate(s)), km), m);
        }

        void start(S target) {
            this.target = target;
            rhs.put(root, add.getIdentityElem());
            Key k = key(root);
            keys.put(root, k);
            queue.add(k);
        }

        void addToKm(C value) {
            km = add.apply(km, value);
        }

        void updateVertex(S s) {
            if (!s.equals(root)) {
                C best = null;
                Transition<A,S> bestTransition = null;
                // The value of s depends on the states s can be reached from (or, backwards, reach)
                for (Transition<A,S> t : backwardFn.transitionsFrom(s)) {
                    S other = t.getState();
                    C c = backward ? cost(s, t.getAction(), other) : cost(other, t.getAction(), s);
                    C value = plus(g(other), c);
                    if (compare(value, best) < 0) {
                        best = value;
                        bestTransition = t;
                    }
                }
                if (best == null) {
                    rhs.remove(s);
                    parent.remove(s);
                } else {
                    rhs.put(s, best);
                    parent.put(s, bestTransition);
                }
            }
            Key old = keys.remove(s);
            if (old != null) queue.remove(old);
            if (compare(g(s), rhs(s)) != 0) {
                Key k = key(s);
                keys.put(s, k);
                queue.add(k);
            }
        }

        boolean hasNext() {
            if (next == null && planning) {
                next = step();
            }
            return next != null;
        }

        WeightedNode<A,S,C> next() {
            if (!hasNext()) throw new NoSuchElementException();
            WeightedNode<A,S,C> current = next;
            next = null;
            return current;
        }

        /**
         * Expands the next inconsistent state, or finishes the search.
         */
        private WeightedNode<A,S,C> step() {
            while (!queue.isEmpty()) {
                Key top = queue.first();
                Key targetKey = key(target);
                if (top.compareValues(targetKey) >= 0 && compare(rhs(target), g(target)) == 0) break;
                S u = top.state;
                Key fresh = key(u);
                if (top.compareValues(fresh) < 0) {
                    // The key is outdated (D* Lite, after moving): insert it again
                    queue.remove(top);
                    keys.put(u, fresh);
                    queue.add(fresh);
                    continue;
                }
                queue.remove(top);
                keys.remove(u);
                expanded++;
                if (compare(g(u), rhs(u)) > 0) {
                    // Overconsistent: its cost is now known
                    setG(u, rhs(u));
                    for (Transition<A,S> t : forward.transitionsFrom(u)) {
                        updateVertex(t.getState());
                    }
                } else {
                    // Underconsistent: its cost increased
                    setG(u, null);
                    updateVertex(u);
                    for (Transition<A,S> t : forward.transitionsFrom(u)) {
                        updateVertex(t.getState());
                    }
                }
                // The target is only returned with the solution at the end of the search. Backwards,
                // the root (the goal) is not returned either, as it would be confused with a solution.
                if (u.equals(target) || (backward && u.equals(root))) continue;
                return pathNode(u);
            }
            planning = false;
            solution = isInfinite(g(target)) ? null : solutionNode();
            return solution;
        }

        /**
         * Node of an expanded state, with the path from the root found so far.
         */
        private WeightedNode<A,S,C> pathNode(S s) {
            List<Transition<A,S>> transitions = new ArrayList<Transition<A,S>>();
            Set<S> seen = new HashSet<S>();
            S current = s;
            seen.add(current);
            while (!current.equals(root) && parent.containsKey(current)) {
                Transition<A,S> t = parent.get(current);
                if (!seen.add(t.getState())) break;
                transitions.add(t);
                current = t.getState();
            }
            Collections.reverse(transitions);
            C zero = add.getIdentityElem();
            WeightedNode<A,S,C> node = new WeightedNode<A,S,C>(null, current, null, zero, zero, zero);
            for (Transition<A,S> t : transitions) {
                // t goes from the next state of the path to the previous one
                S nextState = t.getFromState();
                C c = backward ? cost(nextState, t.getAction(), node.state()) : cost(node.state(), t.getAction(), nextState);
                C total = plus(node.getCost(), c);
                if (total == null) total = add.getMaxElem();
                node = new WeightedNode<A,S,C>(node, nextState, t.getAction(), total, zero, total);
            }
            return node;
        }

        /**
         * Node of the target with the optimal path, following the lowest g + cost transitions.
         * For LPA* the path goes from the root to the target, and for D* Lite from the target
         * (the current state) to the root (the goal).
         */
        private WeightedNode<A,S,C> solutionNode() {
            if (!backward) {
                // Walk from the goal to the initial state through the best predecessors, then build forward
                List<Transition<A,S>> transitions = new ArrayList<Transition<A,S>>();
                S current = target;
                Set<S> seen = new HashSet<S>();
                seen.add(current);
                while (!current.equals(root)) {
                    Transition<A,S> best = bestTowardsRoot(current);
                    if (best == null || !seen.add(best.getState())) return null;
                    transitions.add(best);
                    current = best.getState();
                }
                Collections.reverse(transitions);
                C zero = add.getIdentityElem();
                WeightedNode<A,S,C> node = new WeightedNode<A,S,C>(null, root, null, zero, heuristic.estimate(root),
                        add.apply(zero, heuristic.estimate(root)));
                for (Transition<A,S> t : transitions) {
                    S nextState = t.getFromState();
                    C total = add.apply(node.getCost(), cost(node.state(), t.getAction(), nextState));
                    C h = heuristic.estimate(nextState);
                    node = new WeightedNode<A,S,C>(node, nextState, t.getAction(), total, h, add.apply(total, h));
                }
                return node;
            } else {
                // Walk from the current state to the goal through the best successors
                C zero = add.getIdentityElem();
                WeightedNode<A,S,C> node = new WeightedNode<A,S,C>(null, target, null, zero, zero, zero);
                Set<S> seen = new HashSet<S>();
                seen.add(target);
                while (!node.state().equals(root)) {
                    Transition<A,S> best = bestTowardsRoot(node.state());
                    if (best == null || !seen.add(best.getState())) return null;
                    C total = add.apply(node.getCost(), cost(node.state(), best.getAction(), best.getState()));
                    node = new WeightedNode<A,S,C>(node, best.getState(), best.getAction(), total, zero, total);
                }
                return node;
            }
        }

        /**
         * @return the transition from a state to the neighbour with the lowest g + cost, towards the root.
         */
        Transition<A,S> bestTowardsRoot(S s) {
            C best = null;
            Transition<A,S> bestTransition = null;
            for (Transition<A,S> t : backwardFn.transitionsFrom(s)) {
                S other = t.getState();
                C c = backward ? cost(s, t.getAction(), other) : cost(other, t.getAction(), s);
                C value = plus(g(other), c);
                if (compare(value, best) < 0) {
                    best = value;
                    bestTransition = t;
                }
            }
            return bestTransition;
        }

        void transitionsChanged(Collection<Transition<A,S>> transitions) {
            for (Transition<A,S> t : transitions) {
                // Transition u -> v: forwards, the value of v depends on it; backwards, the value of u
                if (backward) {
                    updateVertex(t.getFromState());
                } else {
                    updateVertex(t.getState());
                }
            }
            replan();
        }

        void replan() {
            planning = true;
            expanded = 0;
            next = null;
        }

        void setTarget(S target) {
            this.target = target;
        }

        WeightedNode<A,S,C> getSolution() {
            return solution;
        }

        int getExpanded() {
            return expanded;
        }
    }
}
