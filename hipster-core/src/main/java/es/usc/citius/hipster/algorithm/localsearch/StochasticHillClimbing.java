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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Random;

/**
 * <p>
 * Stochastic and first-choice hill climbing. Both move from the current node to a
 * successor with a lower score (an improvement) and stop at a local optimum, when no
 * successor improves the current node.
 * </p>
 * <ul>
 *     <li><b>Stochastic hill climbing</b> chooses at random among all the improving
 *     successors, instead of always choosing the best one.</li>
 *     <li><b>First-choice hill climbing</b> checks the successors in random order and
 *     moves to the first one that improves the current node, which is useful when a node
 *     has many successors.</li>
 * </ul>
 *
 * For more information see the book <a href="http://aima.cs.berkeley.edu/">Artificial Intelligence: A Modern Approach</a>
 * and <a href="http://en.wikipedia.org/wiki/Hill_climbing">this article of the Wikipedia</a>.
 *
 * @param <A> class defining the action
 * @param <S> class defining the state
 * @param <C> class defining the cost, must implement {@link java.lang.Comparable}
 * @param <N> type of the nodes
 */
public class StochasticHillClimbing<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {

    /**
     * How the next node is chosen among the successors.
     */
    public enum Variant {
        /** Random choice among all the improving successors. */
        STOCHASTIC,
        /** First improving successor, checking the successors in random order. */
        FIRST_CHOICE
    }

    private final N initialNode;
    private final NodeExpander<A,S,N> nodeExpander;
    private final Variant variant;
    private final Random random;

    /**
     * @param initialNode initial node of the search
     * @param nodeExpander component which creates new nodes from a current one
     * @param variant how the next node is chosen
     * @param random source of random numbers (use a seeded instance for reproducible results)
     */
    public StochasticHillClimbing(N initialNode, NodeExpander<A,S,N> nodeExpander, Variant variant, Random random) {
        this.initialNode = initialNode;
        this.nodeExpander = nodeExpander;
        this.variant = variant;
        this.random = random;
    }

    public Variant getVariant() {
        return variant;
    }

    /**
     * Iterator that returns the nodes of the climb, from the initial node to the local optimum.
     */
    public class Iterator implements java.util.Iterator<N> {
        private N next = initialNode;
        private N last;

        @Override
        public boolean hasNext() {
            if (next == null && last != null) {
                next = chooseSuccessor(last);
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
            return last;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        /**
         * @return an improving successor of the node, or null if it is a local optimum.
         */
        private N chooseSuccessor(N node) {
            List<N> successors = new ArrayList<N>();
            for (N successor : nodeExpander.expand(node)) {
                successors.add(successor);
            }
            if (variant == Variant.FIRST_CHOICE) {
                Collections.shuffle(successors, random);
                for (N successor : successors) {
                    if (successor.getScore().compareTo(node.getScore()) < 0) return successor;
                }
                return null;
            }
            List<N> improving = new ArrayList<N>();
            for (N successor : successors) {
                if (successor.getScore().compareTo(node.getScore()) < 0) improving.add(successor);
            }
            return improving.isEmpty() ? null : improving.get(random.nextInt(improving.size()));
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
