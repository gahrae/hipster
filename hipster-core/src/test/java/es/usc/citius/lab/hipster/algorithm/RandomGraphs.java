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

package es.usc.citius.lab.hipster.algorithm;

import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.model.problem.SearchProblem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Random directed graphs with weights from 1 to 9, and brute force over their simple paths, to check
 * algorithms against.
 */
final class RandomGraphs {

    private RandomGraphs() {
    }

    static HipsterDirectedGraph<Integer, Double> graph(Random random, int vertices, double density) {
        GraphBuilder<Integer, Double> b = GraphBuilder.create();
        boolean any = false;
        for (int from = 0; from < vertices; from++) {
            for (int to = 0; to < vertices; to++) {
                if (from != to && random.nextDouble() < density) {
                    b.connect(from).to(to).withEdge((double) (1 + random.nextInt(9)));
                    any = true;
                }
            }
        }
        if (!any) b.connect(0).to(1).withEdge(1d);
        return b.createDirectedGraph();
    }

    static SearchProblem<Double, Integer, WeightedNode<Double, Integer, Double>> problem(HipsterDirectedGraph<Integer, Double> g) {
        return GraphSearchProblem.startingFrom(0).in(g).takeCostsFromEdges().build();
    }

    static SearchComponents<Double, Integer, Double> components(HipsterDirectedGraph<Integer, Double> g, int goal) {
        return GraphSearchProblem.startingFrom(0).goalAt(goal).in(g).takeCostsFromEdges().components();
    }

    /** Costs of every simple path from the start to the goal, sorted. */
    static List<Double> allPathCosts(SearchComponents<Double, Integer, Double> c) {
        List<Double> costs = new ArrayList<Double>();
        Set<Integer> onPath = new HashSet<Integer>();
        onPath.add(c.getBegin());
        collect(c, c.getBegin(), 0d, onPath, costs);
        java.util.Collections.sort(costs);
        return costs;
    }

    private static void collect(SearchComponents<Double, Integer, Double> c, Integer state, double cost,
                                Set<Integer> onPath, List<Double> costs) {
        if (state.equals(c.getGoal())) {
            costs.add(cost);
            return;
        }
        for (Transition<Double, Integer> t : c.successorFunction().transitionsFrom(state)) {
            if (onPath.contains(t.getState())) continue;
            onPath.add(t.getState());
            collect(c, t.getState(), cost + c.costFunction().evaluate(t), onPath, costs);
            onPath.remove(t.getState());
        }
    }

    /** Cost of the cheapest path, or null. */
    static Double dijkstra(HipsterDirectedGraph<Integer, Double> g, int goal) {
        WeightedNode<Double, Integer, Double> node = es.usc.citius.hipster.algorithm.Hipster.createDijkstra(problem(g))
                .search(goal).getGoalNode();
        return node != null && node.state() == goal ? node.getCost() : null;
    }
}
