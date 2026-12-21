/*
 * Copyright 2015 Centro de Investigación en Tecnoloxías da Información (CITIUS),
 * University of Santiago de Compostela (USC).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package es.usc.citius.hipster.algorithm;

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.function.NodeExpander;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * <p>
 * Depth-limited search (DLS) is a depth-first search that does not expand nodes
 * deeper than a given maximum depth. The initial node has depth 0, its successors
 * depth 1, and so on. Nodes at the maximum depth are visited but not expanded.
 * It is the building block of iterative deepening depth-first search.
 * </p>
 *
 * <p>
 * This implementation is a tree search with path checking: a successor is skipped
 * when its state already appears on the path from the initial node to it, so cycles
 * cannot cause infinite loops. Unlike {@link DepthFirstSearch}, it does not keep a
 * global set of visited states, so a state can be visited more than once through
 * different paths. This is required for completeness within the depth limit: a state
 * first reached through a deep path can still be reached later through a shallower one.
 * </p>
 *
 * <p>
 * The algorithm works with any kind of node (weighted or unweighted) and, like the
 * rest of the algorithms, it can be used through {@link #iterator()},
 * {@link #search(Object)}, {@link #search(es.usc.citius.hipster.util.Predicate)} or
 * {@link #search(SearchListener)}.
 * </p>
 *
 * <p>
 * In graphs with many paths to the same states (such as grids), the number of paths grows
 * exponentially with the depth. The optional pruning mode skips a state when it has already
 * been reached at the same or a lower depth, which keeps the search proportional to the
 * number of states, at the cost of remembering the depth of every state reached. The goal is
 * still found if it is reachable within the depth limit.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Depth-limited_search">this article of the Wikipedia</a> about DLS.
 *
 * @param <A> type of the actions
 * @param <S> type of the states
 * @param <N> type of the nodes
 *
 * @author Gabriella Zekany
 */
public class DepthLimitedSearch<A,S,N extends Node<A,S,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final N finalNode;
    protected final NodeExpander<A,S,N> expander;
    protected final int maximumDepth;
    protected final boolean pruneRevisitedStates;

    // Results of the last call to execute()
    protected N goalNode;
    protected boolean cutoff;

    /**
     * Creates a depth-limited search without a goal node. Use the {@code search}
     * methods to look for a goal.
     *
     * @param initialNode node where the search starts (depth 0)
     * @param expander expander used to generate the successors of a node
     * @param maximumDepth maximum depth of the nodes visited (0 or greater)
     */
    public DepthLimitedSearch(N initialNode, NodeExpander<A,S,N> expander, int maximumDepth) {
        this(initialNode, null, expander, maximumDepth);
    }

    /**
     * Creates a depth-limited search with a goal node, used by {@link #execute()}.
     *
     * @param initialNode node where the search starts (depth 0)
     * @param finalNode node with the goal state, or null if there is no goal
     * @param expander expander used to generate the successors of a node
     * @param maximumDepth maximum depth of the nodes visited (0 or greater)
     */
    public DepthLimitedSearch(N initialNode, N finalNode, NodeExpander<A,S,N> expander, int maximumDepth) {
        this(initialNode, finalNode, expander, maximumDepth, false);
    }

    /**
     * Creates a depth-limited search with a goal node and the option to prune revisited states.
     *
     * @param initialNode node where the search starts (depth 0)
     * @param finalNode node with the goal state, or null if there is no goal
     * @param expander expander used to generate the successors of a node
     * @param maximumDepth maximum depth of the nodes visited (0 or greater)
     * @param pruneRevisitedStates if true, a state already reached at the same or a lower
     *                             depth is skipped
     */
    public DepthLimitedSearch(N initialNode, N finalNode, NodeExpander<A,S,N> expander, int maximumDepth,
                              boolean pruneRevisitedStates) {
        if (maximumDepth < 0) {
            throw new IllegalArgumentException("The maximum depth must be 0 or greater, but was " + maximumDepth);
        }
        this.initialNode = initialNode;
        this.finalNode = finalNode;
        this.expander = expander;
        this.maximumDepth = maximumDepth;
        this.pruneRevisitedStates = pruneRevisitedStates;
    }

    public int getMaximumDepth() {
        return this.maximumDepth;
    }

    public boolean isPruneRevisitedStates() {
        return pruneRevisitedStates;
    }

    /**
     * Searches for the state of the final node given in the constructor.
     *
     * @return true if the goal state was found within the depth limit.
     * @throws IllegalStateException if no final node was given.
     */
    public boolean execute() {
        if (finalNode == null) {
            throw new IllegalStateException("No goal state was defined for this problem. "
                    + "Use search(goalState) instead.");
        }
        S goalState = finalNode.state();
        Iterator it = iterator();
        goalNode = null;
        while (it.hasNext()) {
            N node = it.next();
            if (node.state().equals(goalState)) {
                goalNode = node;
                break;
            }
        }
        cutoff = it.isCutoff();
        return goalNode != null;
    }

    /**
     * @return the goal node found by the last call to {@link #execute()}, or null if
     * it was not found (or {@code execute()} was not called).
     */
    public N getGoalNode() {
        return goalNode;
    }

    /**
     * @return the states from the initial state to the goal state found by the last
     * call to {@link #execute()}, or an empty list if no goal was found.
     */
    public List<S> getPath() {
        if (goalNode == null) {
            return Collections.emptyList();
        }
        return recoverStatePath(goalNode);
    }

    /**
     * @return true if the last call to {@link #execute()} reached a node at the
     * maximum depth, so part of the search space may have been left unexplored. If
     * the goal was not found and this is false, the goal is not reachable at any depth.
     */
    public boolean isCutoff() {
        return cutoff;
    }

    /**
     * Search frame: a node on the current path together with the successors
     * that have not been generated yet.
     */
    private class StackFrame {
        private final N node;
        private final int depth;
        private final java.util.Iterator<N> successors;

        StackFrame(N node, int depth) {
            this.node = node;
            this.depth = depth;
            this.successors = expander.expand(node).iterator();
        }
    }

    /**
     * Iterator that returns the nodes in depth-first order (pre-order), without
     * going deeper than the maximum depth. A node is only expanded when the next
     * node is requested, so stopping at a goal does not expand it.
     */
    public class Iterator implements java.util.Iterator<N> {
        // Frames of the nodes on the current path, from the initial node to the deepest one
        private final Deque<StackFrame> stack = new ArrayDeque<StackFrame>();
        // States of the nodes in the stack, used to avoid cycles
        private final Set<S> statesOnPath = new HashSet<S>();
        // Lowest depth at which each state has been reached (only used when pruning revisited states)
        private final Map<S, Integer> lowestDepth = new HashMap<S, Integer>();
        // Next node to return (computed but not returned yet)
        private N next;
        private int nextDepth;
        // Last node returned, expanded lazily when the following node is requested
        private N lastReturned;
        private int lastReturnedDepth;
        private boolean cutoff = false;

        protected Iterator() {
            this.next = initialNode;
            this.nextDepth = 0;
            if (pruneRevisitedStates) {
                lowestDepth.put(initialNode.state(), 0);
            }
        }

        @Override
        public boolean hasNext() {
            if (next == null) {
                computeNext();
            }
            return next != null;
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            N current = next;
            lastReturned = current;
            lastReturnedDepth = nextDepth;
            if (nextDepth >= maximumDepth) {
                cutoff = true;
            }
            next = null;
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private void computeNext() {
            // Expand the last returned node, unless it is at the depth limit
            if (lastReturned != null) {
                if (lastReturnedDepth < maximumDepth) {
                    stack.addLast(new StackFrame(lastReturned, lastReturnedDepth));
                    statesOnPath.add(lastReturned.state());
                }
                lastReturned = null;
            }
            while (!stack.isEmpty()) {
                StackFrame top = stack.peekLast();
                if (top.successors.hasNext()) {
                    N successor = top.successors.next();
                    // Skip states already on the path to avoid cycles
                    if (!statesOnPath.contains(successor.state()) && !prune(successor, top.depth + 1)) {
                        next = successor;
                        nextDepth = top.depth + 1;
                        return;
                    }
                } else {
                    stack.removeLast();
                    statesOnPath.remove(top.node.state());
                }
            }
        }

        /**
         * When pruning revisited states, returns true if the state of the node was already
         * reached at the same or a lower depth, and records the depth otherwise.
         */
        private boolean prune(N node, int depth) {
            if (!pruneRevisitedStates) {
                return false;
            }
            Integer previous = lowestDepth.get(node.state());
            if (previous != null && previous <= depth) {
                return true;
            }
            lowestDepth.put(node.state(), depth);
            return false;
        }

        /**
         * @return true if a node at the maximum depth has been returned, so its
         * successors (if any) have not been explored.
         */
        public boolean isCutoff() {
            return cutoff;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
