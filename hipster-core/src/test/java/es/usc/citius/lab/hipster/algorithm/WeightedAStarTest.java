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
import es.usc.citius.hipster.algorithm.WeightedAStar;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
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
 * Tests for {@link WeightedAStar}.
 */
public class WeightedAStarTest {
    private static final double OPTIMAL_COST = 418d;

    private static SearchProblem<Double, City, WeightedNode<Double, City, Double>> romania() {
        return GraphSearchProblem.startingFrom(City.Arad).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).build();
    }

    /**
     * States expanded until Bucharest, inclusive.
     */
    private static List<City> expandedUntilGoal(Iterator<WeightedNode<Double, City, Double>> it) {
        List<City> expanded = new ArrayList<City>();
        while (it.hasNext()) {
            City city = it.next().state();
            expanded.add(city);
            if (city == City.Bucharest) break;
        }
        return expanded;
    }

    @Test
    public void testWeightOneIsAStar() {
        assertEquals(
                expandedUntilGoal(Hipster.createAStar(romania()).iterator()),
                expandedUntilGoal(Hipster.createWeightedAStar(romania(), 1d).iterator()));
    }

    @Test
    public void testWeightZeroIsDijkstra() {
        assertEquals(
                expandedUntilGoal(Hipster.createDijkstra(romania()).iterator()),
                expandedUntilGoal(Hipster.createWeightedAStar(romania(), 0d).iterator()));
    }

    @Test
    public void testHighWeightExpandsFewerNodesWithinBound() {
        double weight = 5d;
        List<City> weighted = expandedUntilGoal(Hipster.createWeightedAStar(romania(), weight).iterator());
        List<City> astar = expandedUntilGoal(Hipster.createAStar(romania()).iterator());
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), weighted);
        assertTrue(weighted.size() < astar.size());

        WeightedNode<Double, City, Double> goal =
                Hipster.createWeightedAStar(romania(), weight).search(City.Bucharest).getGoalNode();
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Fagaras, City.Bucharest), Algorithm.recoverStatePath(goal));
        assertEquals(450d, goal.getCost(), 0d);
        assertTrue(goal.getCost() <= weight * OPTIMAL_COST);
    }

    @Test
    public void testSolutionCostWithinBoundForSeveralWeights() {
        for (double weight : new double[]{1d, 1.2d, 1.5d, 2d, 3d, 10d}) {
            WeightedNode<Double, City, Double> goal =
                    Hipster.createWeightedAStar(romania(), weight).search(City.Bucharest).getGoalNode();
            assertEquals(City.Bucharest, goal.state());
            assertTrue("weight " + weight + ": cost " + goal.getCost(), goal.getCost() <= weight * OPTIMAL_COST);
        }
    }

    @Test
    public void testGenericCostOperations() {
        WeightedAStar<Double, City, Double, WeightedNode<Double, City, Double>> search = Hipster.createWeightedAStar(
                romania(), 2d, BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());
        assertEquals(2d, search.getWeight(), 0d);
        assertEquals(City.Bucharest, search.search(City.Bucharest).getGoalNode().state());
    }

    @Test(expected = IllegalArgumentException.class)
    public void testNegativeWeight() {
        Hipster.createWeightedAStar(romania(), -1d);
    }
}
