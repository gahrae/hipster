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

package es.usc.citius.hipster.designer;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HashBasedHipsterGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.teavm.jso.JSExport;

/**
 * Entry point of the code compiled to JavaScript by TeaVM. The methods annotated with
 * {@link JSExport} are exported by the generated ES module.
 */
public final class DesignerRuntime {

    private DesignerRuntime() {
    }

    public static void main(String[] args) {
        // Nothing to do: the browser calls the exported methods
    }

    /**
     * Spike: A* on the Romania map from Arad to Bucharest.
     *
     * @return the path and its cost
     */
    @JSExport
    public static String romaniaAStar() {
        WeightedNode<Double, City, Double> goal = Hipster.createAStar(
                GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                        .useHeuristicFunction(RomanianProblem.heuristicFunction()).build())
                .search(City.Bucharest).getGoalNode();
        return Algorithm.recoverStatePath(goal) + " cost " + goal.getCost();
    }

    /**
     * Spike: Dijkstra on a grid graph of size x size cells, from one corner to the other.
     *
     * @return the cost of the path and the number of states expanded
     */
    @JSExport
    public static String gridDijkstra(int size) {
        long start = System.currentTimeMillis();
        // GraphBuilder is quadratic in the number of edges, so the graph is built directly
        HashBasedHipsterGraph<String, Double> graph = HashBasedHipsterGraph.create();
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                graph.add(x + "," + y);
            }
        }
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                if (x + 1 < size) graph.connect(x + "," + y, (x + 1) + "," + y, 1d);
                if (y + 1 < size) graph.connect(x + "," + y, x + "," + (y + 1), 1d);
            }
        }
        long built = System.currentTimeMillis();
        Algorithm<Double, String, WeightedNode<Double, String, Double>>.SearchResult result =
                Hipster.createDijkstra(GraphSearchProblem.startingFrom("0,0").in(graph).takeCostsFromEdges().build())
                        .search((size - 1) + "," + (size - 1));
        long searched = System.currentTimeMillis();
        return "cost " + result.getGoalNode().getCost() + " expanded " + result.getIterations()
                + ", build " + (built - start) + " ms, search " + (searched - built) + " ms";
    }
}
