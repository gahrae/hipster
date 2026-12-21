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
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;

import java.util.Comparator;

/**
 * <p>
 * Implementation of weighted A*. Nodes are expanded in order of
 * {@code cost + weight * heuristic}. With a weight greater than 1 the search trusts the
 * heuristic more than A*, so it usually expands fewer nodes and finds a solution sooner.
 * If the heuristic is admissible, the cost of the solution is at most {@code weight}
 * times the optimal cost. A weight of 1 is A*, and a weight of 0 is Dijkstra's algorithm.
 * </p>
 *
 * <p>
 * It shares the implementation of {@link AStar}, changing only the order of the nodes.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/A*_search_algorithm#Bounded_relaxation">this article of the Wikipedia</a> about bounded relaxation of A*.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class WeightedAStar<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends AStar<A,S,C,N> {
    protected final double weight;

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     * @param weight weight of the heuristic (0 or greater).
     * @param addOperation operation to add two costs.
     * @param scaleOperation operation to multiply a cost by a number.
     */
    public WeightedAStar(N initialNode, NodeExpander<A,S,N> expander, final double weight,
                         final BinaryOperation<C> addOperation, final ScalarOperation<C> scaleOperation) {
        super(initialNode, expander, new Comparator<N>() {
            @Override
            public int compare(N a, N b) {
                C fa = addOperation.apply(a.getCost(), scaleOperation.scale(a.getEstimation(), weight));
                C fb = addOperation.apply(b.getCost(), scaleOperation.scale(b.getEstimation(), weight));
                return fa.compareTo(fb);
            }
        });
        if (Double.isNaN(weight) || weight < 0) {
            throw new IllegalArgumentException("The weight must be 0 or greater, but was " + weight);
        }
        this.weight = weight;
    }

    public double getWeight() {
        return weight;
    }
}
