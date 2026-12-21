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
import java.util.Comparator;
import java.util.LinkedList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.TreeSet;

/**
 * <p>
 * Implementation of SMA* (Simplified Memory-Bounded A*). It works like A*, but it keeps at
 * most {@code memoryLimit} nodes in memory. When the memory is full, it forgets the worst
 * leaf (the one with the highest f-value, and the shallowest among those), and its parent
 * remembers the f-value of the forgotten subtree, so the subtree can be generated again if
 * it becomes the most promising one. With enough memory it behaves like A*.
 * </p>
 *
 * <p>
 * It finds the optimal solution if the path to it has at most {@code memoryLimit} nodes
 * (with an admissible heuristic); otherwise, it returns the best solution that fits in
 * memory, or none. Nodes at the maximum depth that fits in memory are not expanded.
 * A successor is skipped when its state is already on the path to its parent.
 * </p>
 *
 * <p>
 * Each step generates one successor of the most promising node (the deepest node with the
 * lowest f-value). The iterator returns each node the first time it is the most promising,
 * which plays the role of the expansion in A*, so the goal test is applied as in the
 * original algorithm. Forgotten nodes that are generated again are returned again. The
 * iterator ends when there are no nodes with a finite f-value left.
 * </p>
 *
 * Original paper: Stuart Russell. <b>"Efficient memory-bounded search methods"</b>.
 * <i>Proceedings of the 10th European Conference on Artificial Intelligence (ECAI-92), 1992</i>.
 * See also the book <a href="http://aima.cs.berkeley.edu/">Artificial Intelligence: A Modern Approach</a>.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class SMAStar<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final NodeExpander<A,S,N> expander;
    protected final int memoryLimit;

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     * @param memoryLimit maximum number of nodes kept in memory (2 or greater).
     */
    public SMAStar(N initialNode, NodeExpander<A,S,N> expander, int memoryLimit) {
        if (memoryLimit < 2) {
            throw new IllegalArgumentException("The memory limit must be 2 or greater, but was " + memoryLimit);
        }
        this.initialNode = initialNode;
        this.expander = expander;
        this.memoryLimit = memoryLimit;
    }

    public int getMemoryLimit() {
        return memoryLimit;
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
     * A node of the search tree kept in memory.
     */
    private class Entry {
        final N node;
        final Entry parent;
        final int depth;
        final long id;
        C f;
        final List<Entry> children = new ArrayList<Entry>();
        // Whether some children have been forgotten, and their lowest f-value
        boolean hasForgotten = false;
        C forgottenF;
        // Successors pending to be generated in the current pass (null: no pass started)
        LinkedList<N> pending;
        boolean returned = false;

        Entry(N node, Entry parent, C f, long id) {
            this.node = node;
            this.parent = parent;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.f = f;
            this.id = id;
        }

        boolean isOnPath(S state) {
            for (Entry e = this; e != null; e = e.parent) {
                if (e.node.state().equals(state)) return true;
            }
            return false;
        }

        boolean isGenerating() {
            return pending != null && !pending.isEmpty();
        }

        /**
         * Lowest f-value of the children, in memory or forgotten.
         */
        C backedUpF() {
            C value = hasForgotten ? forgottenF : null;
            for (Entry child : children) {
                value = min(value, child.f);
            }
            return value;
        }
    }

    /**
     * Iterator that runs the search step by step.
     */
    public class Iterator implements java.util.Iterator<N> {
        // Open list: lowest f first, deepest first among ties
        private final TreeSet<Entry> queue = new TreeSet<Entry>(new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int c = SMAStar.this.compare(a.f, b.f);
                if (c != 0) return c;
                if (a.depth != b.depth) return b.depth - a.depth;
                return a.id < b.id ? -1 : (a.id > b.id ? 1 : 0);
            }
        });
        private long ids = 0;
        private int inMemory = 1;
        private int maxInMemory = 1;
        private N next;

        protected Iterator() {
            queue.add(new Entry(initialNode, null, initialNode.getScore(), ids++));
        }

        @Override
        public boolean hasNext() {
            if (next == null) {
                next = computeNext();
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
            return current;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private N computeNext() {
            while (!queue.isEmpty()) {
                Entry best = queue.first();
                if (best.f == null) {
                    // Every node left has an infinite f-value
                    return null;
                }
                if (!best.returned) {
                    best.returned = true;
                    return best.node;
                }
                step(best);
            }
            return null;
        }

        private void setF(Entry entry, C f) {
            boolean queued = queue.remove(entry);
            entry.f = f;
            if (queued) queue.add(entry);
        }

        /**
         * Updates the f-values of a node and its ancestors from their children.
         */
        private void backUp(Entry entry) {
            while (entry != null && !entry.isGenerating()) {
                C updated = entry.backedUpF();
                if (compare(updated, entry.f) == 0) return;
                setF(entry, updated);
                entry = entry.parent;
            }
        }

        /**
         * Generates the next successor of the most promising node (one iteration of SMA*).
         */
        private void step(Entry n) {
            if (n.depth >= memoryLimit - 1) {
                // There is no memory for a longer path: this node cannot be expanded
                setF(n, null);
                backUp(n.parent);
                return;
            }
            if (!n.isGenerating()) {
                // New pass: generate the successors not in memory (the first time, all of them;
                // later, the forgotten ones)
                n.pending = new LinkedList<N>();
                for (N successor : expander.expand(n.node)) {
                    if (n.isOnPath(successor.state())) continue;
                    boolean found = false;
                    for (Entry child : n.children) {
                        if (child.node.state().equals(successor.state())) {
                            found = true;
                            break;
                        }
                    }
                    if (!found) n.pending.add(successor);
                }
                n.hasForgotten = false;
                n.forgottenF = null;
                if (n.pending.isEmpty()) {
                    if (n.children.isEmpty()) {
                        // Dead end: it stays as a leaf with an infinite f-value
                        setF(n, null);
                    } else {
                        // All the successors are in memory
                        queue.remove(n);
                    }
                    backUp(n.parent);
                    return;
                }
            }
            N successor = n.pending.removeFirst();
            Entry child = new Entry(successor, n, max(n.f, successor.getScore()), ids++);
            n.children.add(child);
            if (!n.isGenerating()) {
                // All the successors have been generated
                backUp(n);
                if (!n.hasForgotten) queue.remove(n);
            }
            if (inMemory >= memoryLimit) {
                forgetWorstLeaf();
            }
            queue.add(child);
            inMemory++;
            maxInMemory = Math.max(maxInMemory, inMemory);
        }

        /**
         * Removes from memory the leaf with the highest f-value (the shallowest among ties).
         * Its parent remembers its f-value, and goes back to the open list to generate it again.
         */
        private void forgetWorstLeaf() {
            Entry worst = null;
            for (Entry entry : queue) {
                if (entry.parent == null || !entry.children.isEmpty()) continue;
                if (worst == null || compare(entry.f, worst.f) > 0
                        || (compare(entry.f, worst.f) == 0 && entry.depth < worst.depth)) {
                    worst = entry;
                }
            }
            if (worst == null) {
                throw new IllegalStateException("No node can be removed from memory");
            }
            queue.remove(worst);
            inMemory--;
            Entry parent = worst.parent;
            parent.children.remove(worst);
            parent.forgottenF = parent.hasForgotten ? min(parent.forgottenF, worst.f) : worst.f;
            parent.hasForgotten = true;
            if (!queue.contains(parent)) {
                parent.f = parent.isGenerating() ? parent.f : parent.backedUpF();
                queue.add(parent);
            }
        }

        /**
         * @return maximum number of nodes kept in memory so far.
         */
        public int getMaxNodesInMemory() {
            return maxInMemory;
        }

        /**
         * @return number of nodes in memory.
         */
        public int getNodesInMemory() {
            return inMemory;
        }
    }

    @Override
    public SMAStar<A,S,C,N>.Iterator iterator() {
        return new Iterator();
    }
}
