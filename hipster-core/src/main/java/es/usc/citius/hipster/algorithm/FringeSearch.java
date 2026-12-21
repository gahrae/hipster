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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * <p>
 * Implementation of fringe search. Like IDA*, it visits the nodes in depth-first order up to
 * a threshold of the f-value (cost + heuristic), and raises the threshold to the lowest f-value
 * that exceeded it. But, instead of starting again from the initial state in each iteration,
 * it keeps the fringe (the nodes where the previous iteration stopped) and continues from them.
 * It also keeps the lowest cost found for each state, so a state is not visited again unless
 * it is reached with a lower cost. The path found is optimal (with an admissible heuristic),
 * and it usually needs much less work than IDA*, without the sorted open list of A*.
 * </p>
 *
 * <p>
 * The fringe is a list: in each iteration it is traversed from the beginning, the nodes with an
 * f-value above the threshold are skipped (and kept for the next iteration), and the other ones
 * are visited and replaced by their successors, which are visited next. The iterator returns the
 * nodes when they are visited.
 * </p>
 *
 * Original paper: Yngvi Björnsson, Markus Enzenberger, Robert C. Holte and Jonathan Schaeffer.
 * <b>"Fringe Search: Beating A* at Pathfinding on Game Maps"</b>.
 * <i>Proceedings of the IEEE Symposium on Computational Intelligence and Games (CIG05), pp. 125-132, 2005</i>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class FringeSearch<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final NodeExpander<A,S,N> expander;

    public FringeSearch(N initialNode, NodeExpander<A,S,N> expander) {
        this.initialNode = initialNode;
        this.expander = expander;
    }

    /**
     * Element of the fringe (a doubly linked list, so nodes can be inserted after the
     * current one and removed in constant time).
     */
    private class Link {
        final N node;
        Link previous;
        Link next;

        Link(N node) {
            this.node = node;
        }
    }

    /**
     * Iterator that returns the nodes as they are visited.
     */
    public class Iterator implements java.util.Iterator<N> {
        // Fringe with a sentinel at both ends
        private final Link head = new Link(null);
        private final Link tail = new Link(null);
        // Element of the fringe of each state in it
        private final Map<S, Link> inFringe = new HashMap<S, Link>();
        // Best node (lowest cost) found for each state
        private final Map<S, N> cache = new HashMap<S, N>();
        // Element of the fringe being traversed
        private Link current;
        // Node returned in the last call, to expand when the next one is requested
        private Link toExpand;
        private C limit;
        // Lowest f-value above the limit in the current iteration (null: none)
        private C nextLimit;
        private int iterations = 1;

        protected Iterator() {
            head.next = tail;
            tail.previous = head;
            Link first = new Link(initialNode);
            insertAfter(head, first);
            cache.put(initialNode.state(), initialNode);
            limit = initialNode.getScore();
            current = first;
        }

        private void insertAfter(Link position, Link link) {
            link.previous = position;
            link.next = position.next;
            position.next.previous = link;
            position.next = link;
            inFringe.put(link.node.state(), link);
        }

        private void remove(Link link) {
            link.previous.next = link.next;
            link.next.previous = link.previous;
            inFringe.remove(link.node.state());
        }

        @Override
        public boolean hasNext() {
            if (toExpand != null) {
                expand(toExpand);
                toExpand = null;
            }
            while (true) {
                if (current == tail) {
                    // End of the iteration: start again with a higher limit
                    if (head.next == tail || nextLimit == null) {
                        return false;
                    }
                    limit = nextLimit;
                    nextLimit = null;
                    iterations++;
                    current = head.next;
                }
                N node = current.node;
                C f = node.getScore();
                if (f.compareTo(limit) > 0) {
                    // Above the limit: keep it for the next iteration
                    if (nextLimit == null || f.compareTo(nextLimit) < 0) nextLimit = f;
                    current = current.next;
                } else {
                    return true;
                }
            }
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            toExpand = current;
            return current.node;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        /**
         * Replaces a visited node by its successors, which are visited next.
         */
        private void expand(Link link) {
            List<N> children = new ArrayList<N>();
            for (N child : expander.expand(link.node)) {
                children.add(child);
            }
            // Inserting each one right after the node, from the last one, keeps their order
            for (int i = children.size() - 1; i >= 0; i--) {
                N child = children.get(i);
                N cached = cache.get(child.state());
                if (cached != null && child.getCost().compareTo(cached.getCost()) >= 0) {
                    continue;
                }
                Link old = inFringe.get(child.state());
                if (old != null) {
                    remove(old);
                }
                insertAfter(link, new Link(child));
                cache.put(child.state(), child);
            }
            current = link.next;
            remove(link);
        }

        /**
         * @return number of iterations (thresholds of the f-value) so far.
         */
        public int getIterations() {
            return iterations;
        }

        /**
         * @return current threshold of the f-value.
         */
        public C getLimit() {
            return limit;
        }

        /**
         * @return number of nodes in the fringe.
         */
        public int getFringeSize() {
            return inFringe.size();
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
