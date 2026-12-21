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

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.function.NodeExpander;

import java.util.NoSuchElementException;

/**
 * <p>
 * Iterative deepening depth-first search (IDDFS) runs a {@link DepthLimitedSearch} with
 * depth limits 0, 1, 2, ... until the goal is found. It finds the goal with the fewest
 * steps from the initial state, like breadth-first search, while using only the memory
 * of a depth-first search (proportional to the depth of the solution).
 * </p>
 *
 * <p>
 * The iterator returns the nodes visited by each depth-limited search, one iteration
 * after another, so the nodes near the initial state are returned once per iteration.
 * The search ends when an iteration does not reach its depth limit (the whole reachable
 * search space has been visited) or when the maximum depth limit has been searched.
 * </p>
 *
 * <p>
 * In graphs with many paths to the same states (such as grids), plain IDDFS explores an
 * exponential number of paths. Enable the pruning of revisited states (see
 * {@link DepthLimitedSearch}) to skip states already reached at the same or a lower depth
 * in the current iteration. The goal found is still the shallowest one, but the search
 * needs memory for every state reached.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Iterative_deepening_depth-first_search">this article of the Wikipedia</a> about IDDFS.
 *
 * @param <A> type of the actions
 * @param <S> type of the states
 * @param <N> type of the nodes
 */
public class IterativeDeepeningSearch<A,S,N extends Node<A,S,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final NodeExpander<A,S,N> expander;
    protected final int maximumDepth;
    protected final boolean pruneRevisitedStates;

    /**
     * Creates an iterative deepening search with no maximum depth.
     *
     * @param initialNode node where the search starts (depth 0)
     * @param expander expander used to generate the successors of a node
     */
    public IterativeDeepeningSearch(N initialNode, NodeExpander<A,S,N> expander) {
        this(initialNode, expander, Integer.MAX_VALUE, false);
    }

    /**
     * Creates an iterative deepening search that stops after searching up to a maximum depth.
     *
     * @param initialNode node where the search starts (depth 0)
     * @param expander expander used to generate the successors of a node
     * @param maximumDepth depth limit of the last iteration (0 or greater)
     * @param pruneRevisitedStates if true, each iteration skips states already reached at the
     *                             same or a lower depth
     */
    public IterativeDeepeningSearch(N initialNode, NodeExpander<A,S,N> expander, int maximumDepth,
                                    boolean pruneRevisitedStates) {
        if (maximumDepth < 0) {
            throw new IllegalArgumentException("The maximum depth must be 0 or greater, but was " + maximumDepth);
        }
        this.initialNode = initialNode;
        this.expander = expander;
        this.maximumDepth = maximumDepth;
        this.pruneRevisitedStates = pruneRevisitedStates;
    }

    public int getMaximumDepth() {
        return maximumDepth;
    }

    public boolean isPruneRevisitedStates() {
        return pruneRevisitedStates;
    }

    private DepthLimitedSearch<A,S,N>.Iterator depthLimitedIterator(int depthLimit) {
        return new DepthLimitedSearch<A,S,N>(initialNode, null, expander, depthLimit, pruneRevisitedStates).iterator();
    }

    /**
     * Iterator that chains the iterators of depth-limited searches with increasing limits.
     */
    public class Iterator implements java.util.Iterator<N> {
        private int depthLimit = 0;
        private DepthLimitedSearch<A,S,N>.Iterator current;

        protected Iterator() {
            current = depthLimitedIterator(depthLimit);
        }

        @Override
        public boolean hasNext() {
            while (!current.hasNext()) {
                // Stop if the last iteration explored everything reachable, or the maximum depth was searched
                if (!current.isCutoff() || depthLimit >= maximumDepth) {
                    return false;
                }
                depthLimit++;
                current = depthLimitedIterator(depthLimit);
            }
            return true;
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return current.next();
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        /**
         * @return depth limit of the current iteration.
         */
        public int getDepthLimit() {
            return depthLimit;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
