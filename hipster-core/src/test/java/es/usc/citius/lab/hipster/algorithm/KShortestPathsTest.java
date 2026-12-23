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
import es.usc.citius.hipster.algorithm.KShortestPaths;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link KShortestPaths}.
 */
public class KShortestPathsTest {

    @Test
    public void testRomania() {
        SearchComponents<Double, City, Double> c = GraphSearchProblem.startingFrom(City.Arad).goalAt(City.Bucharest)
                .in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).components();
        List<WeightedNode<Double, City, Double>> paths = new ArrayList<WeightedNode<Double, City, Double>>();
        for (WeightedNode<Double, City, Double> n : Hipster.createKShortestPaths(c, 3)) paths.add(n);
        assertEquals(3, paths.size());
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(paths.get(0)));
        assertEquals(418d, paths.get(0).getCost(), 0d);
        assertEquals(450d, paths.get(1).getCost(), 0d);
        Set<List<City>> distinct = new HashSet<List<City>>();
        for (WeightedNode<Double, City, Double> n : paths) {
            List<City> states = Algorithm.recoverStatePath(n);
            assertTrue("Loopless", new HashSet<City>(states).size() == states.size());
            distinct.add(states);
        }
        assertEquals(3, distinct.size());
    }

    @Test
    public void testRandomGraphsAgainstBruteForce() {
        Random random = new Random(11);
        for (int i = 0; i < 300; i++) {
            HipsterDirectedGraph<Integer, Double> g = RandomGraphs.graph(random, 3 + random.nextInt(6), 0.35);
            int goal = 1 + random.nextInt(2);
            SearchComponents<Double, Integer, Double> c = RandomGraphs.components(g, goal);
            List<Double> all = RandomGraphs.allPathCosts(c);
            int k = 1 + random.nextInt(6);
            List<Double> found = new ArrayList<Double>();
            double previous = 0;
            for (WeightedNode<Double, Integer, Double> n : Hipster.createKShortestPaths(c, k)) {
                assertTrue(n.getCost() >= previous);
                previous = n.getCost();
                found.add(n.getCost());
                assertEquals(Integer.valueOf(0), n.path().get(0).state());
                assertEquals(Integer.valueOf(goal), n.state());
            }
            assertEquals("graph " + i, all.subList(0, Math.min(k, all.size())), found);
        }
    }
}
