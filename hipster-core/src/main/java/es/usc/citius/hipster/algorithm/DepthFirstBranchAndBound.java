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

import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.function.NodeExpander;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * <p>
 * Depth-first branch and bound (DFBnB): a depth-first search that keeps the best solution found so far
 * (the incumbent) and prunes every path whose score (cost plus heuristic) is not lower than the cost of
 * the incumbent. When the iterator ends, the last solution found is optimal (with non-negative costs and
 * a heuristic that never overestimates). It uses memory proportional to the depth of the search (plus,
 * optionally, the best cost of each state reached), and is the usual exact method for optimisation
 * problems whose solutions are all at a similar depth, like the travelling salesman problem, scheduling
 * or knapsack problems written as paths of decisions.
 * </p>
 *
 * <p>
 * The children of each node are explored in order of score, so good solutions are found early and the
 * bound prunes more. The iterator returns each node it expands, in depth-first order, and each new
 * solution when it is found (always cheaper than the previous one). The first solution returned is not
 * optimal: run the iterator to its end, and use {@link Iterator#getBestSolution()} or the last solution
 * returned. {@link #search(Predicate)} with the goal test stops at the first solution.
 * </p>
 *
 * <p>
 * States on the current path are not visited again (no cycles). With {@code pruneRevisitedStates}, a state
 * already reached with a cost lower than or equal to the current one is not explored again either,
 * which avoids repeating work in graphs with many paths to the same states, at the cost of remembering
 * the best cost of every state reached.
 * </p>
 *
 * @param <A> type of the actions
 * @param <S> type of the states
 * @param <C> type of the cost
 * @param <N> type of the nodes
 */
public class DepthFirstBranchAndBound<A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> extends Algorithm<A, S, N> {
    protected final N initialNode;
    protected final NodeExpander<A, S, N> expander;
    protected final Predicate<N> goal;
    protected final boolean pruneRevisitedStates;

    /**
     * @param initialNode initial node of the search
     * @param expander node expander
     * @param goal goal test
     * @param pruneRevisitedStates skip states already reached with a lower or equal cost
     */
    public DepthFirstBranchAndBound(N initialNode, NodeExpander<A, S, N> expander, Predicate<N> goal,
                                    boolean pruneRevisitedStates) {
        if (goal == null) throw new IllegalArgumentException("Depth-first branch and bound needs a goal test");
        this.initialNode = initialNode;
        this.expander = expander;
        this.goal = goal;
        this.pruneRevisitedStates = pruneRevisitedStates;
    }

    private static final class Frame<N> {
        final N node;
        final List<N> children;
        int next;

        Frame(N node, List<N> children) {
            this.node = node;
            this.children = children;
        }
    }

    /**
     * Iterator of the nodes expanded and the solutions found.
     */
    public class Iterator implements java.util.Iterator<N> {
        private final Deque<Frame<N>> stack = new ArrayDeque<Frame<N>>();
        private final Set<S> onPath = new HashSet<S>();
        private final Map<S, C> bestCost = new HashMap<S, C>();
        private final List<N> solutions = new ArrayList<N>();
        private N best;
        private N next;
        private boolean started;

        protected Iterator() {
        }

        @Override
        public boolean hasNext() {
            if (next == null) next = computeNext();
            return next != null;
        }

        @Override
        public N next() {
            if (!hasNext()) throw new NoSuchElementException();
            N current = next;
            next = null;
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private boolean pruned(N node) {
            if (best != null && node.getScore().compareTo(best.getCost()) >= 0) return true;
            if (onPath.contains(node.state())) return true;
            if (pruneRevisitedStates) {
                C known = bestCost.get(node.state());
                if (known != null && known.compareTo(node.getCost()) <= 0) return true;
            }
            return false;
        }

        /** Visits a node: returns it, and pushes its children unless it is a solution. */
        private N visit(N node) {
            if (pruneRevisitedStates) bestCost.put(node.state(), node.getCost());
            if (goal.apply(node)) {
                best = node;
                solutions.add(node);
                return node;
            }
            List<N> children = new ArrayList<N>();
            for (N child : expander.expand(node)) children.add(child);
            // Best children first (a stable sort keeps the order of the expander between ties)
            Collections.sort(children, new Comparator<N>() {
                @Override
                public int compare(N a, N b) {
                    return a.getScore().compareTo(b.getScore());
                }
            });
            stack.push(new Frame<N>(node, children));
            onPath.add(node.state());
            return node;
        }

        private N computeNext() {
            if (!started) {
                started = true;
                return visit(initialNode);
            }
            while (!stack.isEmpty()) {
                Frame<N> top = stack.peek();
                if (top.next >= top.children.size()) {
                    stack.pop();
                    onPath.remove(top.node.state());
                    continue;
                }
                N child = top.children.get(top.next++);
                if (!pruned(child)) return visit(child);
            }
            return null;
        }

        /**
         * @return the best solution found so far (optimal once the iterator has ended), or null
         */
        public N getBestSolution() {
            return best;
        }

        /**
         * @return the solutions found so far, each one cheaper than the previous one
         */
        public List<N> getSolutions() {
            return Collections.unmodifiableList(solutions);
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }

    /**
     * Runs the search to the end.
     *
     * @return the optimal solution (with an admissible heuristic), or null if no goal can be reached
     */
    public N solve() {
        Iterator it = iterator();
        while (it.hasNext()) it.next();
        return it.getBestSolution();
    }
}
