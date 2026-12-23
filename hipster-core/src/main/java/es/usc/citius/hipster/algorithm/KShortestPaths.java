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
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * <p>
 * Yen's algorithm for the k shortest loopless paths: the cheapest path from the initial state to the
 * goal, then the second cheapest, and so on. Each new path is found by deviating from a previous path at
 * one of its states (the spur state): the path keeps the same beginning (the root), cannot use the
 * transitions that previous paths with that root take from the spur state, and continues with the
 * cheapest path from the spur state to the goal that doesn't go through the root. Useful for alternative
 * routes, or when the cheapest path may be rejected by a constraint that the search doesn't know.
 * </p>
 *
 * <p>
 * The cheapest paths are found with A* using the heuristic of the components (Dijkstra when it
 * estimates 0), so the heuristic must not overestimate. Costs must not be negative. The iterator returns
 * the goal node of each path, in order of cost (paths of equal cost in the order they were found), until
 * {@code k} paths or no more paths. Transitions are told apart by their position in the list returned by
 * the transition function, so two transitions between the same states (parallel edges) are different
 * paths.
 * </p>
 *
 * Jin Y. Yen. <b>"Finding the K Shortest Loopless Paths in a Network"</b>. <i>Management Science</i>
 * 17(11):712-716, 1971.
 *
 * @param <A> type of the actions
 * @param <S> type of the states
 * @param <C> type of the cost
 */
public class KShortestPaths<A, S, C extends Comparable<C>> extends Algorithm<A, S, WeightedNode<A, S, C>> {
    protected final S begin;
    protected final S goal;
    protected final TransitionFunction<A, S> successors;
    protected final CostFunction<A, S, C> costFunction;
    protected final HeuristicFunction<S, C> heuristic;
    protected final BinaryOperation<C> add;
    protected final int k;

    /**
     * @param components search components with the initial state, the goal, the successor function, the
     *                   cost function, the heuristic and the cost addition
     * @param k number of paths (1 or more)
     */
    public KShortestPaths(SearchComponents<A, S, C> components, int k) {
        if (k < 1) throw new IllegalArgumentException("k must be 1 or more, but was " + k);
        if (components.getGoal() == null) throw new IllegalArgumentException("The components must have a goal");
        this.begin = components.getBegin();
        this.goal = components.getGoal();
        this.successors = components.successorFunction();
        this.costFunction = components.costFunction();
        this.heuristic = components.heuristicFunction();
        this.add = components.costAlgebra();
        this.k = k;
    }

    /** A path: its states, the transition taken from each state (and its index), and its cost. */
    private final class Path {
        final List<S> states = new ArrayList<S>();
        final List<Transition<A, S>> transitions = new ArrayList<Transition<A, S>>();
        final List<Integer> indexes = new ArrayList<Integer>();
        C cost = add.getIdentityElem();
        final int order;

        Path(int order) {
            this.order = order;
        }

        String key() {
            return states.toString() + indexes.toString();
        }
    }

    private int created;

    /** Transitions of a state, with their position in the list. */
    private List<Transition<A, S>> transitionsOf(S state) {
        List<Transition<A, S>> list = new ArrayList<Transition<A, S>>();
        for (Transition<A, S> t : successors.transitionsFrom(state)) list.add(t);
        return list;
    }

    /** Entry of the A* queue. */
    private final class Entry {
        final S state;
        final C g;
        final C f;
        final Entry parent;
        final Transition<A, S> transition;
        final int index;
        final long order;

        Entry(S state, C g, C f, Entry parent, Transition<A, S> transition, int index, long order) {
            this.state = state;
            this.g = g;
            this.f = f;
            this.parent = parent;
            this.transition = transition;
            this.index = index;
            this.order = order;
        }
    }

    /**
     * A* from a state to the goal without the blocked states, and without the blocked transitions of the
     * spur state (given by their index).
     */
    private Path cheapest(S from, Set<S> blockedStates, S spur, Set<Integer> blockedIndexes) {
        PriorityQueue<Entry> open = new PriorityQueue<Entry>(11, new java.util.Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int c = a.f.compareTo(b.f);
                return c != 0 ? c : Long.compare(a.order, b.order);
            }
        });
        Map<S, C> best = new HashMap<S, C>();
        Set<S> closed = new HashSet<S>();
        long order = 0;
        C zero = add.getIdentityElem();
        open.add(new Entry(from, zero, heuristic.estimate(from), null, null, -1, order++));
        best.put(from, zero);
        while (!open.isEmpty()) {
            Entry e = open.poll();
            if (closed.contains(e.state)) continue;
            closed.add(e.state);
            if (e.state.equals(goal)) {
                List<Entry> chain = new ArrayList<Entry>();
                for (Entry x = e; x != null; x = x.parent) chain.add(x);
                Collections.reverse(chain);
                Path path = new Path(-1);
                for (Entry x : chain) {
                    path.states.add(x.state);
                    if (x.transition != null) {
                        path.transitions.add(x.transition);
                        path.indexes.add(x.index);
                    }
                }
                path.cost = e.g;
                return path;
            }
            List<Transition<A, S>> list = transitionsOf(e.state);
            for (int i = 0; i < list.size(); i++) {
                Transition<A, S> t = list.get(i);
                S next = t.getState();
                if (blockedStates.contains(next) || closed.contains(next)) continue;
                if (e.state.equals(spur) && blockedIndexes.contains(i)) continue;
                C g = add.apply(e.g, costFunction.evaluate(t));
                C known = best.get(next);
                if (known == null || g.compareTo(known) < 0) {
                    best.put(next, g);
                    open.add(new Entry(next, g, add.apply(g, heuristic.estimate(next)), e, t, i, order++));
                }
            }
        }
        return null;
    }

    /**
     * Iterator that returns the goal node of each path, from the cheapest.
     */
    public class Iterator implements java.util.Iterator<WeightedNode<A, S, C>> {
        private final List<Path> found = new ArrayList<Path>();
        private final PriorityQueue<Path> candidates = new PriorityQueue<Path>(11, new java.util.Comparator<Path>() {
            @Override
            public int compare(Path a, Path b) {
                int c = a.cost.compareTo(b.cost);
                return c != 0 ? c : Integer.compare(a.order, b.order);
            }
        });
        private final Set<String> known = new HashSet<String>();
        private WeightedNode<A, S, C> next;
        private boolean finished;

        protected Iterator() {
        }

        @Override
        public boolean hasNext() {
            if (next == null && !finished) next = computeNext();
            return next != null;
        }

        @Override
        public WeightedNode<A, S, C> next() {
            if (!hasNext()) throw new NoSuchElementException();
            WeightedNode<A, S, C> current = next;
            next = null;
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private WeightedNode<A, S, C> computeNext() {
            if (found.size() >= k) {
                finished = true;
                return null;
            }
            Path path;
            if (found.isEmpty()) {
                path = cheapest(begin, Collections.<S>emptySet(), null, Collections.<Integer>emptySet());
            } else {
                addCandidates(found.get(found.size() - 1));
                path = candidates.poll();
            }
            if (path == null) {
                finished = true;
                return null;
            }
            known.add(path.key());
            found.add(path);
            return toNode(path);
        }

        /** Yen's step: the deviations of the last path found. */
        private void addCandidates(Path last) {
            for (int i = 0; i < last.states.size() - 1; i++) {
                S spur = last.states.get(i);
                List<S> rootStates = last.states.subList(0, i + 1);
                List<Integer> rootIndexes = last.indexes.subList(0, i);
                Set<Integer> blockedIndexes = new HashSet<Integer>();
                for (Path p : found) {
                    if (p.states.size() > i + 1 && p.states.subList(0, i + 1).equals(rootStates)
                            && p.indexes.subList(0, i).equals(rootIndexes)) {
                        blockedIndexes.add(p.indexes.get(i));
                    }
                }
                Set<S> blockedStates = new HashSet<S>(last.states.subList(0, i));
                Path spurPath = cheapest(spur, blockedStates, spur, blockedIndexes);
                if (spurPath == null) continue;
                Path total = new Path(created++);
                total.states.addAll(rootStates);
                total.transitions.addAll(last.transitions.subList(0, i));
                total.indexes.addAll(rootIndexes);
                total.states.addAll(spurPath.states.subList(1, spurPath.states.size()));
                total.transitions.addAll(spurPath.transitions);
                total.indexes.addAll(spurPath.indexes);
                C cost = add.getIdentityElem();
                for (Transition<A, S> t : total.transitions) cost = add.apply(cost, costFunction.evaluate(t));
                total.cost = cost;
                if (known.add(total.key())) candidates.add(total);
            }
        }

        private WeightedNode<A, S, C> toNode(Path path) {
            C zero = add.getIdentityElem();
            C h = heuristic.estimate(begin);
            WeightedNode<A, S, C> node = new WeightedNode<A, S, C>(null, begin, null, zero, h, add.apply(zero, h));
            for (Transition<A, S> t : path.transitions) {
                C g = add.apply(node.getCost(), costFunction.evaluate(t));
                C hs = heuristic.estimate(t.getState());
                node = new WeightedNode<A, S, C>(node, t.getState(), t.getAction(), g, hs, add.apply(g, hs));
            }
            return node;
        }

        /**
         * @return the goal nodes of the paths found so far, from the cheapest
         */
        public List<WeightedNode<A, S, C>> getPaths() {
            List<WeightedNode<A, S, C>> nodes = new ArrayList<WeightedNode<A, S, C>>();
            for (Path p : found) nodes.add(toNode(p));
            return nodes;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
