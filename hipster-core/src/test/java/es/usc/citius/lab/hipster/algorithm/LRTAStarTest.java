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

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.LRTAStar;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link LRTAStar}.
 */
public class LRTAStarTest {

    private static SearchComponents<Double, City, Double> romania(boolean heuristic) {
        GraphSearchProblem.FromVertex<City>.CostType<Double>.HeuristicType<Double> h = GraphSearchProblem
                .startingFrom(City.Arad).goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges();
        return heuristic ? h.useHeuristicFunction(RomanianProblem.heuristicFunction()).components() : h.components();
    }

    @Test
    public void testOneTrialReachesTheGoal() {
        WeightedNode<Double, City, Double> last = null;
        for (WeightedNode<Double, City, Double> n : Hipster.createLRTAStar(romania(true))) last = n;
        assertEquals(City.Bucharest, last.state());
        assertTrue(last.getCost() >= 418d);
    }

    @Test
    public void testTrialsConvergeToTheOptimalPath() {
        for (boolean heuristic : new boolean[]{true, false}) {
            LRTAStar<Double, City, Double>.Iterator it = Hipster.createLRTAStar(romania(heuristic), 1000).iterator();
            WeightedNode<Double, City, Double> last = null;
            while (it.hasNext()) last = it.next();
            assertTrue(it.hasConverged());
            assertEquals(City.Bucharest, last.state());
            assertEquals(418d, last.getCost(), 1e-9);
            assertTrue(it.getTrial() > 1);
        }
    }

    @Test
    public void testLearnsOnlyHigherEstimates() {
        LRTAStar<Double, City, Double>.Iterator it = Hipster.createLRTAStar(romania(true), 3).iterator();
        while (it.hasNext()) it.next();
        assertFalse(it.getLearned().isEmpty());
        for (City c : it.getLearned().keySet()) {
            assertTrue(it.getLearned().get(c) > RomanianProblem.heuristicFunction().estimate(c));
        }
    }

    @Test
    public void testSearchWithALimit() {
        assertTrue(Hipster.createLRTAStar(romania(false), 100).search(City.Bucharest, 3).isLimitReached());
    }
}
