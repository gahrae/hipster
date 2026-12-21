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
import es.usc.citius.hipster.model.problem.SearchProblem;

import java.util.NoSuchElementException;

/**
 * <p>
 * Random-restart hill climbing. It runs a steepest-ascent hill climbing (always moving to
 * the best successor while it improves the current node) and, when it reaches a local
 * optimum, it starts again from a new initial state, up to a maximum number of restarts.
 * The initial states come from a {@link ProblemGenerator}, which usually creates them at
 * random. The best node found in all the climbs is kept.
 * </p>
 *
 * <p>
 * The iterator returns the nodes of every climb, one climb after another. Use
 * {@code search} with a goal predicate to stop as soon as a good enough node is found.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Hill_climbing#Variants">this article of the Wikipedia</a>.
 *
 * @param <A> class defining the action
 * @param <S> class defining the state
 * @param <C> class defining the cost, must implement {@link java.lang.Comparable}
 * @param <N> type of the nodes
 */
public class RandomRestartHillClimbing<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends Algorithm<A,S,N> {

    /**
     * Creates the problem for each climb, usually with a random initial state.
     */
    public interface ProblemGenerator<A,S,N extends HeuristicNode<A,S,?,N>> {
        SearchProblem<A,S,N> generate();
    }

    private final ProblemGenerator<A,S,N> generator;
    private final int maxRestarts;

    /**
     * @param generator creates the problem (with a new initial state) for each climb
     * @param maxRestarts maximum number of restarts after the first climb (0 or greater)
     */
    public RandomRestartHillClimbing(ProblemGenerator<A,S,N> generator, int maxRestarts) {
        if (maxRestarts < 0) {
            throw new IllegalArgumentException("The maximum number of restarts must be 0 or greater, but was " + maxRestarts);
        }
        this.generator = generator;
        this.maxRestarts = maxRestarts;
    }

    public int getMaxRestarts() {
        return maxRestarts;
    }

    /**
     * Iterator that returns the nodes of all the climbs.
     */
    public class Iterator implements java.util.Iterator<N> {
        private SearchProblem<A,S,N> problem;
        private N next;
        private N last;
        private N best;
        private int restarts = 0;

        protected Iterator() {
            problem = generator.generate();
            next = problem.getInitialNode();
        }

        @Override
        public boolean hasNext() {
            if (next == null && last != null) {
                next = bestImprovingSuccessor(last);
                last = null;
                if (next == null && restarts < maxRestarts) {
                    // Local optimum: restart from a new initial state
                    restarts++;
                    problem = generator.generate();
                    next = problem.getInitialNode();
                }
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
            if (best == null || last.getScore().compareTo(best.getScore()) < 0) {
                best = last;
            }
            return last;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private N bestImprovingSuccessor(N node) {
            N bestSuccessor = null;
            for (N successor : problem.getExpander().expand(node)) {
                if (bestSuccessor == null || successor.getScore().compareTo(bestSuccessor.getScore()) < 0) {
                    bestSuccessor = successor;
                }
            }
            if (bestSuccessor != null && bestSuccessor.getScore().compareTo(node.getScore()) < 0) {
                return bestSuccessor;
            }
            return null;
        }

        /**
         * @return node with the lowest score returned so far.
         */
        public N getBestNode() {
            return best;
        }

        /**
         * @return number of restarts done so far.
         */
        public int getRestarts() {
            return restarts;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }
}
