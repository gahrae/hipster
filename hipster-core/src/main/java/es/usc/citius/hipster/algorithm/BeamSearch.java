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
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Queue;
import java.util.Set;

/**
 * <p>
 * Implementation of beam search. Like breadth-first search, it explores the search space
 * level by level, but it only keeps the best {@code beamWidth} nodes of each level (those
 * with the lowest heuristic estimate) and discards the rest. This bounds the memory and
 * time per level, at the price of completeness and optimality: the goal may be discarded,
 * and the path found is not guaranteed to be the cheapest one. States already visited are
 * not visited again.
 * </p>
 *
 * <p>
 * With a beam width of 1, beam search only follows the most promising successor (like hill
 * climbing over paths). With an unlimited beam width, it is a breadth-first search.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Beam_search">this article of the Wikipedia</a> about beam search.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class BeamSearch<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {
    protected final N initialNode;
    protected final NodeExpander<A,S,N> expander;
    protected final int beamWidth;

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     * @param beamWidth maximum number of nodes kept in each level (1 or greater).
     */
    public BeamSearch(N initialNode, NodeExpander<A,S,N> expander, int beamWidth) {
        if (beamWidth < 1) {
            throw new IllegalArgumentException("The beam width must be 1 or greater, but was " + beamWidth);
        }
        this.initialNode = initialNode;
        this.expander = expander;
        this.beamWidth = beamWidth;
    }

    public int getBeamWidth() {
        return beamWidth;
    }

    /**
     * Iterator that returns the nodes of each level (the beam), one level after another.
     */
    public class Iterator implements java.util.Iterator<N> {
        // Nodes of the current level not returned yet
        private Queue<N> beam = new LinkedList<N>();
        // Nodes of the current level already returned, expanded when the level is finished
        private List<N> level = new ArrayList<N>();
        private final Set<S> visited = new HashSet<S>();
        private int depth = 0;

        protected Iterator() {
            beam.add(initialNode);
            visited.add(initialNode.state());
        }

        @Override
        public boolean hasNext() {
            if (beam.isEmpty() && !level.isEmpty()) {
                nextLevel();
            }
            return !beam.isEmpty();
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            N node = beam.poll();
            level.add(node);
            return node;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        /**
         * Expands the nodes of the finished level and keeps the best successors.
         */
        private void nextLevel() {
            List<N> successors = new ArrayList<N>();
            Set<S> generated = new HashSet<S>();
            for (N node : level) {
                for (N successor : expander.expand(node)) {
                    if (!visited.contains(successor.state()) && generated.add(successor.state())) {
                        successors.add(successor);
                    }
                }
            }
            // Stable sort: ties keep the order of generation
            Collections.sort(successors, new Comparator<N>() {
                @Override
                public int compare(N a, N b) {
                    return a.getEstimation().compareTo(b.getEstimation());
                }
            });
            level = new ArrayList<N>();
            for (int i = 0; i < successors.size() && i < beamWidth; i++) {
                N successor = successors.get(i);
                visited.add(successor.state());
                beam.add(successor);
            }
            depth++;
        }

        /**
         * @return depth of the current level (0 for the initial node).
         */
        public int getDepth() {
            return depth;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
