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

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Dijkstra;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link Hipster#createUniformCostSearch(SearchProblem)}.
 */
public class UniformCostSearchTest {

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania() {
        // The heuristic is defined to check that uniform-cost search ignores it
        return GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    private static List<City> expansionOrder(Iterator<WeightedNode<Double, City, Double>> it) {
        List<City> order = new ArrayList<City>();
        while (it.hasNext()) {
            order.add(it.next().state());
        }
        return order;
    }

    @Test
    public void testIsDijkstra() {
        assertTrue(Hipster.createUniformCostSearch(romania()) instanceof Dijkstra);
    }

    @Test
    public void testSameExpansionOrderAsDijkstra() {
        assertEquals(
                expansionOrder(Hipster.createDijkstra(romania()).iterator()),
                expansionOrder(Hipster.createUniformCostSearch(romania()).iterator()));
    }

    @Test
    public void testFindsCheapestPath() {
        WeightedNode<Double, City, Double> goal =
                Hipster.createUniformCostSearch(romania()).search(City.Bucharest).getGoalNode();
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(goal));
        assertEquals(418d, goal.getCost(), 0d);
    }
}
