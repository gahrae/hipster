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

import java.util.Comparator;

/**
 * <p>
 * Implementation of Dijkstra's algorithm (also known as uniform-cost search, see
 * {@link Hipster#createUniformCostSearch}). Nodes are
 * expanded in order of their cost from the initial node. Any heuristic defined in the
 * problem is ignored, so the nodes are expanded in the same order whether or not the
 * problem has a heuristic, and the path found is always optimal (for non-negative costs).
 * </p>
 *
 * <p>
 * It shares the implementation of {@link AStar}, changing only the order of the nodes.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Dijkstra%27s_algorithm">this article of the Wikipedia</a> about Dijkstra's algorithm.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the search node used.
 */
public class Dijkstra<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends AStar<A,S,C,N> {

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     */
    public Dijkstra(N initialNode, NodeExpander<A,S,N> expander) {
        super(initialNode, expander, new Comparator<N>() {
            @Override
            public int compare(N a, N b) {
                return a.getCost().compareTo(b.getCost());
            }
        });
    }
}
