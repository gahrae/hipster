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

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * <p>
 * Implementation of RBFS (Recursive Best-First Search). It behaves like A* (it finds the
 * optimal path with an admissible heuristic) but only uses memory proportional to the depth
 * of the search: it keeps the current path and the siblings of its nodes. It explores the
 * best child of the current node while its f-value is not greater than the f-value of the
 * best alternative path; when it is, it goes back and remembers the best f-value of the
 * forgotten subtree, so it can come back to it later. Some nodes may be expanded several
 * times.
 * </p>
 *
 * <p>
 * The algorithm is described recursively, but this implementation uses an explicit stack.
 * The iterator returns each node when the search moves to it, so the goal test is applied
 * as in the original algorithm. A successor is skipped when its state is already on the
 * current path.
 * </p>
 *
 * Original paper: Richard E. Korf. <b>"Linear-space best-first search"</b>.
 * <i>Artificial Intelligence, vol. 62, pp. 41-78, 1993</i>.
 * See also the book <a href="http://aima.cs.berkeley.edu/">Artificial Intelligence: A Modern Approach</a>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class RecursiveBestFirstSearch<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final NodeExpander<A,S,N> expander;

    public RecursiveBestFirstSearch(N initialNode, NodeExpander<A,S,N> expander) {
        this.initialNode = initialNode;
        this.expander = expander;
    }

    // In this class, a null f-value means infinity

    private int compare(C a, C b) {
        if (a == null) return b == null ? 0 : 1;
        if (b == null) return -1;
        return a.compareTo(b);
    }

    private C max(C a, C b) {
        return compare(a, b) >= 0 ? a : b;
    }

    private C min(C a, C b) {
        return compare(a, b) <= 0 ? a : b;
    }

    /**
     * A successor of a node in the current path, with its (backed-up) f-value.
     */
    private class Child {
        final N node;
        C f;

        Child(N node, C f) {
            this.node = node;
            this.f = f;
        }
    }

    /**
     * A node of the current path (a recursive call of the original algorithm).
     */
    private class Frame {
        final N node;
        final C f;
        final C limit;
        // Entry of this node in the children of the previous frame
        final Child entry;
        List<Child> children;

        Frame(N node, C f, C limit, Child entry) {
            this.node = node;
            this.f = f;
            this.limit = limit;
            this.entry = entry;
        }
    }

    /**
     * Iterator that returns the nodes in the order the search moves to them.
     */
    public class Iterator implements java.util.Iterator<N> {
        private final Deque<Frame> stack = new ArrayDeque<Frame>();
        private N next;
        private boolean started = false;
        private int maxDepth = 0;

        @Override
        public boolean hasNext() {
            if (next == null) {
                if (!started) {
                    started = true;
                    stack.push(new Frame(initialNode, initialNode.getScore(), null, null));
                    next = initialNode;
                } else {
                    next = computeNext();
                }
            }
            return next != null;
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            N current = next;
            next = null;
            maxDepth = Math.max(maxDepth, stack.size());
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private boolean isOnPath(S state) {
            for (Frame frame : stack) {
                if (frame.node.state().equals(state)) return true;
            }
            return false;
        }

        /**
         * Removes the top frame and gives its backed-up f-value to the previous one.
         */
        private void backUp(C f) {
            Frame frame = stack.pop();
            if (frame.entry != null) {
                frame.entry.f = f;
            }
        }

        private N computeNext() {
            while (!stack.isEmpty()) {
                Frame top = stack.peek();
                if (top.children == null) {
                    top.children = new ArrayList<Child>();
                    for (N successor : expander.expand(top.node)) {
                        if (isOnPath(successor.state())) continue;
                        // A child cannot have a lower f-value than the backed-up value of its parent
                        top.children.add(new Child(successor, max(successor.getScore(), top.f)));
                    }
                }
                Child best = null;
                Child alternative = null;
                for (Child child : top.children) {
                    if (best == null || compare(child.f, best.f) < 0) {
                        alternative = best;
                        best = child;
                    } else if (alternative == null || compare(child.f, alternative.f) < 0) {
                        alternative = child;
                    }
                }
                if (best == null || best.f == null) {
                    // Dead end
                    backUp(null);
                    continue;
                }
                if (compare(best.f, top.limit) > 0) {
                    // The best child is worse than the best alternative path: go back
                    backUp(best.f);
                    continue;
                }
                C limit = min(top.limit, alternative == null ? null : alternative.f);
                stack.push(new Frame(best.node, best.f, limit, best));
                return best.node;
            }
            return null;
        }

        /**
         * @return maximum length of the current path so far (a measure of the memory used).
         */
        public int getMaxDepth() {
            return maxDepth;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
