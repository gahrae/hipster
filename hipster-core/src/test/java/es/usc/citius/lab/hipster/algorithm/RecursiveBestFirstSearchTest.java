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
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.RecursiveBestFirstSearch;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link RecursiveBestFirstSearch}.
 */
public class RecursiveBestFirstSearchTest {

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania(City from) {
        return GraphSearchProblem.startingFrom(from).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    @Test
    public void testRomaniaTextbookExample() {
        // Example of Russell and Norvig, "Artificial Intelligence: A Modern Approach", figure 3.27:
        // RBFS goes Arad, Sibiu, Rimnicu Vilcea, then back to Fagaras (415 < 417), then back to
        // Rimnicu Vilcea (417 < 450), Pitesti and Bucharest
        RecursiveBestFirstSearch<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createRecursiveBestFirstSearch(romania(City.Arad)).iterator();
        List<City> visited = new ArrayList<City>();
        WeightedNode<Double, City, Double> node;
        do {
            node = it.next();
            visited.add(node.state());
        } while (node.state() != City.Bucharest);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Fagaras, City.Rimnicu_Vilcea,
                City.Pitesti, City.Bucharest), visited);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(node));
        assertEquals(418d, node.getCost(), 0d);
        assertEquals(5, it.getMaxDepth());
    }

    @Test
    public void testOptimalFromEveryCity() {
        // The Romania heuristic is the straight-line distance to Bucharest (admissible)
        for (City from : City.values()) {
            double dijkstra = Hipster.createDijkstra(romania(from)).search(City.Bucharest).getGoalNode().getCost();
            WeightedNode<Double, City, Double> goal =
                    Hipster.createRecursiveBestFirstSearch(romania(from)).search(City.Bucharest).getGoalNode();
            assertEquals(from.toString(), City.Bucharest, goal.state());
            assertEquals(from.toString(), dijkstra, goal.getCost(), 1e-9);
        }
    }

    @Test
    public void testFiniteGraphEnds() {
        // Searching a state that does not exist explores the whole graph and ends
        RecursiveBestFirstSearch<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createRecursiveBestFirstSearch(romania(City.Arad)).iterator();
        int steps = 0;
        while (it.hasNext()) {
            WeightedNode<Double, City, Double> node = it.next();
            List<City> path = Algorithm.recoverStatePath(node);
            assertEquals("No repeated states in a path", path.size(), new java.util.HashSet<City>(path).size());
            steps++;
        }
        assertTrue(steps > City.values().length);
    }
}
