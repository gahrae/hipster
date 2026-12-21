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
import es.usc.citius.hipster.algorithm.DStarLite;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link DStarLite}.
 */
public class DStarLiteTest {

    /**
     * Runs the iterator until the search ends, and returns the goal node (null if not reachable).
     */
    private static <S> WeightedNode<Void, S, Double> plan(DStarLite<Void, S, Double>.Iterator it) {
        WeightedNode<Void, S, Double> last = null;
        while (it.hasNext()) {
            last = it.next();
        }
        // The solution is the last node returned
        if (it.getGoalNode() != null) assertEquals(it.getGoalNode(), last);
        return it.getGoalNode();
    }

    private static DStarLite.Heuristic<Integer, Double> manhattan(final GridWorld grid) {
        return new DStarLite.Heuristic<Integer, Double>() {
            @Override
            public Double estimate(Integer from, Integer to) {
                return grid.manhattan(from, to);
            }
        };
    }

    @Test
    public void testRomaniaOptimalPath() {
        DStarLite<Double, City, Double>.Iterator it = Hipster.createDStarLite(GraphSearchProblem.startingFrom(City.Arad)
                .goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges().components(), null).iterator();
        WeightedNode<Double, City, Double> node = null;
        int goals = 0;
        while (it.hasNext()) {
            node = it.next();
            if (node.state() == City.Bucharest) goals++;
        }
        assertEquals(1, goals);
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(node));
        assertEquals(418d, node.getCost(), 0d);
        // Moving to the next city of the path: the path from there is the rest of it
        it.moveTo(City.Sibiu);
        node = null;
        while (it.hasNext()) node = it.next();
        assertEquals(Arrays.asList(City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(node));
        assertEquals(418d - 140d, node.getCost(), 0d);
    }

    @Test
    public void testAgentFindsObstaclesOnTheWay() {
        // The agent only sees the obstacles next to it, and replans when it finds them
        Random random = new Random(3);
        for (int run = 0; run < 20; run++) {
            GridWorld world = new GridWorld(20, 20);
            int start = world.cell(0, 0), goal = world.cell(19, 19);
            for (int i = 0; i < 120; i++) {
                int cell = random.nextInt(400);
                if (cell != start && cell != goal) world.blocked.add(cell);
            }
            // The map known by the agent, initially without obstacles
            GridWorld known = new GridWorld(20, 20);
            DStarLite<Void, Integer, Double>.Iterator it =
                    Hipster.createDStarLite(known.components(start, goal), manhattan(known)).iterator();
            int current = start;
            int moves = 0;
            boolean reachable = world.distance(start, goal) >= 0;
            while (current != goal) {
                // Sense the neighbours
                for (Integer n : known.neighbours(current)) {
                    if (world.blocked.contains(n) && known.blocked.add(n)) {
                        it.addTransitionsChanged(known.transitionsOf(n));
                    }
                }
                WeightedNode<Void, Integer, Double> node = plan(it);
                int expected = known.distance(current, goal);
                if (expected < 0) {
                    assertNull(node);
                    break;
                }
                assertNotNull(node);
                assertEquals("run " + run, expected, node.getCost(), 0d);
                List<Integer> path = Algorithm.recoverStatePath(node);
                assertEquals(current, (int) path.get(0));
                assertEquals(goal, (int) path.get(path.size() - 1));
                assertTrue(known.isValidPath(path));
                // Move one step
                current = path.get(1);
                it.moveTo(current);
                assertEquals(current, (int) it.getCurrentState());
                moves++;
                assertTrue(moves < 400);
            }
            assertEquals("run " + run, reachable, current == goal);
        }
    }

    @Test
    public void testReplanningExpandsFewerStatesThanFromScratch() {
        GridWorld grid = new GridWorld(30, 30);
        int start = grid.cell(0, 15), goal = grid.cell(29, 15);
        DStarLite<Void, Integer, Double>.Iterator it =
                Hipster.createDStarLite(grid.components(start, goal), manhattan(grid)).iterator();
        WeightedNode<Void, Integer, Double> node = plan(it);
        assertEquals(29d, node.getCost(), 0d);
        // Move 3 steps, then a cell in front of the agent is blocked
        List<Integer> path = Algorithm.recoverStatePath(node);
        it.moveTo(path.get(3));
        int blocked = path.get(4);
        grid.blocked.add(blocked);
        it.addTransitionsChanged(grid.transitionsOf(blocked));
        node = plan(it);
        assertEquals(grid.distance(path.get(3), goal), node.getCost(), 0d);
        int replan = it.getExpanded();

        DStarLite<Void, Integer, Double>.Iterator fresh = Hipster.createDStarLite(
                grid.components(path.get(3), goal), manhattan(grid)).iterator();
        assertEquals(node.getCost(), plan(fresh).getCost(), 0d);
        assertTrue("replan=" + replan + ", from scratch=" + fresh.getExpanded(), replan < fresh.getExpanded());
    }
}
