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

package es.usc.citius.hipster.algorithm.localsearch;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.function.NodeExpander;

import java.util.HashSet;
import java.util.LinkedList;
import java.util.NoSuchElementException;
import java.util.Set;

/**
 * <p>
 * Implementation of tabu search. Like hill climbing, it moves from the current node to its
 * best successor (the one with the lowest score), but it keeps a list of the most recently
 * visited states (the tabu list) and never moves to them. It also moves to the best
 * successor when it is worse than the current node, so it can escape local optima instead
 * of stopping there. The best node found is kept.
 * </p>
 *
 * <p>
 * The tabu list holds the last {@code tenure} states visited, including the current one.
 * The search stops after {@code maxIterations} nodes, or when all the successors of the
 * current node are tabu.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Tabu_search">this article of the Wikipedia</a> about tabu search.
 *
 * @param <A> class defining the action
 * @param <S> class defining the state
 * @param <C> class defining the cost, must implement {@link java.lang.Comparable}
 * @param <N> type of the nodes
 */
public class TabuSearch<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {
    private final N initialNode;
    private final NodeExpander<A,S,N> nodeExpander;
    private final int tenure;
    private final int maxIterations;

    /**
     * @param initialNode initial node of the search
     * @param nodeExpander component which creates new nodes from a current one
     * @param tenure number of recent states that are tabu, including the current one (1 or greater)
     * @param maxIterations maximum number of nodes returned (1 or greater)
     */
    public TabuSearch(N initialNode, NodeExpander<A,S,N> nodeExpander, int tenure, int maxIterations) {
        if (tenure < 1) {
            throw new IllegalArgumentException("The tenure must be 1 or greater, but was " + tenure);
        }
        if (maxIterations < 1) {
            throw new IllegalArgumentException("The maximum number of iterations must be 1 or greater, but was " + maxIterations);
        }
        this.initialNode = initialNode;
        this.nodeExpander = nodeExpander;
        this.tenure = tenure;
        this.maxIterations = maxIterations;
    }

    public int getTenure() {
        return tenure;
    }

    public int getMaxIterations() {
        return maxIterations;
    }

    /**
     * Iterator that returns the current node at each iteration.
     */
    public class Iterator implements java.util.Iterator<N> {
        private final LinkedList<S> tabuList = new LinkedList<S>();
        private final Set<S> tabu = new HashSet<S>();
        private N next = initialNode;
        private N last;
        private N best;
        private int iterations = 0;

        @Override
        public boolean hasNext() {
            if (next == null && last != null && iterations < maxIterations) {
                next = bestNonTabuSuccessor(last);
                last = null;
            }
            return next != null;
        }

        @Override
        public N next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            last = next;
            next = null;
            iterations++;
            makeTabu(last.state());
            if (best == null || last.getScore().compareTo(best.getScore()) < 0) {
                best = last;
            }
            return last;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private void makeTabu(S state) {
            if (tabu.contains(state)) {
                tabuList.remove(state);
            }
            tabuList.addLast(state);
            tabu.add(state);
            if (tabuList.size() > tenure) {
                tabu.remove(tabuList.removeFirst());
            }
        }

        private N bestNonTabuSuccessor(N node) {
            N bestSuccessor = null;
            for (N successor : nodeExpander.expand(node)) {
                if (tabu.contains(successor.state())) continue;
                if (bestSuccessor == null || successor.getScore().compareTo(bestSuccessor.getScore()) < 0) {
                    bestSuccessor = successor;
                }
            }
            return bestSuccessor;
        }

        /**
         * @return node with the lowest score returned so far.
         */
        public N getBestNode() {
            return best;
        }

        /**
         * @return number of nodes returned so far.
         */
        public int getIterations() {
            return iterations;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
