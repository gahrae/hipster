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
 * Implementation of greedy best-first search. Nodes are expanded in order of their
 * heuristic estimate only, ignoring the cost of the path to them, so the search goes
 * straight towards the states that look closest to the goal. It usually expands far
 * fewer nodes than {@link AStar} or {@link Dijkstra}, but the path found is not
 * guaranteed to be the cheapest one. A state is never expanded twice.
 * </p>
 *
 * <p>
 * It shares the implementation of {@link AStar}, changing only the order of the nodes.
 * The problem must define a heuristic; without one, all nodes have the same estimate
 * and the order of expansion is arbitrary.
 * </p>
 *
 * For more information see <a href="http://en.wikipedia.org/wiki/Best-first_search">this article of the Wikipedia</a> about best-first search.
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node used.
 */
public class GreedyBestFirstSearch<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends AStar<A,S,C,N> {

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     */
    public GreedyBestFirstSearch(N initialNode, NodeExpander<A,S,N> expander) {
        super(initialNode, expander, new Comparator<N>() {
            @Override
            public int compare(N a, N b) {
                return a.getEstimation().compareTo(b.getEstimation());
            }
        });
    }
}
