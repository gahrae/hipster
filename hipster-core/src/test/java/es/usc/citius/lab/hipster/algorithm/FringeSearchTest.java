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
import es.usc.citius.hipster.algorithm.FringeSearch;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link FringeSearch}.
 */
public class FringeSearchTest {

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania(City from) {
        return GraphSearchProblem.startingFrom(from).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    @Test
    public void testRomaniaOptimalPath() {
        FringeSearch<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createFringeSearch(romania(City.Arad)).iterator();
        WeightedNode<Double, City, Double> node;
        do {
            node = it.next();
            // Visited nodes never exceed the current limit
            assertTrue(node.getScore() <= it.getLimit());
        } while (node.state() != City.Bucharest);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(node));
        assertEquals(418d, node.getCost(), 0d);
        // The limit starts at h(Arad) = 366 and grows to 418
        assertEquals(418d, it.getLimit(), 0d);
        assertTrue(it.getIterations() > 1);
    }

    @Test
    public void testOptimalFromEveryCity() {
        for (City from : City.values()) {
            double dijkstra = Hipster.createDijkstra(romania(from)).search(City.Bucharest).getGoalNode().getCost();
            WeightedNode<Double, City, Double> goal =
                    Hipster.createFringeSearch(romania(from)).search(City.Bucharest).getGoalNode();
            assertEquals(from.toString(), City.Bucharest, goal.state());
            assertEquals(from.toString(), dijkstra, goal.getCost(), 1e-9);
        }
    }

    @Test
    public void testVisitsFewerNodesThanIDAStar() {
        int fringe = Hipster.createFringeSearch(romania(City.Arad)).search(City.Bucharest).getIterations();
        int idaStar = Hipster.createIDAStar(romania(City.Arad)).search(City.Bucharest).getIterations();
        assertTrue("fringe=" + fringe + ", IDA*=" + idaStar, fringe < idaStar);
    }

    @Test
    public void testExploresWholeGraphAndEnds() {
        FringeSearch<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createFringeSearch(romania(City.Arad)).iterator();
        Set<City> visited = new HashSet<City>();
        int steps = 0;
        while (it.hasNext()) {
            visited.add(it.next().state());
            steps++;
        }
        assertEquals(new HashSet<City>(Arrays.asList(City.values())), visited);
        // A state is only visited again when it is reached with a lower cost
        assertTrue(steps < 3 * City.values().length);
        assertEquals(0, it.getFringeSize());
    }
}
