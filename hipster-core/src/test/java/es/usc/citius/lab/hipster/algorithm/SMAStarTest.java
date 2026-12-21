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
import es.usc.citius.hipster.algorithm.SMAStar;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link SMAStar}.
 */
public class SMAStarTest {

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania(City from) {
        return GraphSearchProblem.startingFrom(from).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    /**
     * Runs the search until the goal is found, checking the memory limit.
     */
    private static WeightedNode<Double, City, Double> solve(City from, City to, int memory) {
        SMAStar<Double, City, Double, WeightedNode<Double, City, Double>>.Iterator it =
                Hipster.createSMAStar(romania(from), memory).iterator();
        WeightedNode<Double, City, Double> found = null;
        int steps = 0;
        while (it.hasNext() && steps++ < 100000) {
            WeightedNode<Double, City, Double> node = it.next();
            assertTrue(it.getNodesInMemory() <= memory);
            if (node.state() == to) {
                found = node;
                break;
            }
        }
        assertTrue("The search must end", steps < 100000);
        assertTrue(it.getMaxNodesInMemory() <= memory);
        return found;
    }

    @Test
    public void testOptimalWithEnoughMemory() {
        WeightedNode<Double, City, Double> goal = solve(City.Arad, City.Bucharest, 1000);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(goal));
        assertEquals(418d, goal.getCost(), 0d);
    }

    @Test
    public void testOptimalWithLittleMemory() {
        // The optimal path has 5 nodes: it can be found keeping only 5 nodes in memory
        for (int memory = 5; memory <= 12; memory++) {
            WeightedNode<Double, City, Double> goal = solve(City.Arad, City.Bucharest, memory);
            assertEquals("memory " + memory, 418d, goal.getCost(), 0d);
        }
    }

    @Test
    public void testBestSolutionThatFitsInMemory() {
        // With 4 nodes, the optimal path (5 nodes) does not fit: it finds Arad-Sibiu-Fagaras-Bucharest
        WeightedNode<Double, City, Double> goal = solve(City.Arad, City.Bucharest, 4);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest),
                Algorithm.recoverStatePath(goal));
        assertEquals(450d, goal.getCost(), 0d);
    }

    @Test
    public void testNoSolutionFitsInMemory() {
        // The shortest path from Arad to Bucharest has 4 nodes
        assertNull(solve(City.Arad, City.Bucharest, 3));
    }

    @Test
    public void testOptimalFromEveryCity() {
        for (City from : City.values()) {
            double dijkstra = Hipster.createDijkstra(romania(from)).search(City.Bucharest).getGoalNode().getCost();
            WeightedNode<Double, City, Double> goal = solve(from, City.Bucharest, 12);
            assertEquals(from.toString(), dijkstra, goal.getCost(), 1e-9);
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void testInvalidMemoryLimit() {
        Hipster.createSMAStar(romania(City.Arad), 1);
    }
}
