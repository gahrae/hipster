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
import es.usc.citius.hipster.algorithm.LPAStar;
import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link LPAStar}.
 */
public class LPAStarTest {

    /**
     * Runs the iterator until the search ends, and returns the goal node (null if not reachable).
     */
    private static <S> WeightedNode<Void, S, Double> plan(LPAStar<Void, S, Double>.Iterator it) {
        WeightedNode<Void, S, Double> last = null;
        while (it.hasNext()) {
            last = it.next();
        }
        // The solution is the last node returned
        if (it.getGoalNode() != null) assertEquals(it.getGoalNode(), last);
        return it.getGoalNode();
    }

    @Test
    public void testRomaniaOptimalPath() {
        SearchComponents<Double, City, Double> components = GraphSearchProblem.startingFrom(City.Arad)
                .goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).components();
        LPAStar<Double, City, Double>.Iterator it = Hipster.createLPAStar(components).iterator();
        WeightedNode<Double, City, Double> node = null;
        int goals = 0;
        while (it.hasNext()) {
            node = it.next();
            if (node.state() == City.Bucharest) goals++;
        }
        // The goal is only returned once, with the solution
        assertEquals(1, goals);
        assertEquals(node, it.getGoalNode());
        assertEquals(Arrays.asList(City.Arad, City.Sibiu, City.Rimnicu_Vilcea, City.Pitesti, City.Bucharest),
                Algorithm.recoverStatePath(node));
        assertEquals(418d, node.getCost(), 0d);
        assertEquals(418d, Hipster.createLPAStar(components).search(City.Bucharest).getGoalNode().getCost(), 0d);
    }

    @Test
    public void testExpandsLikeAStar() {
        // The first search expands the same states as A*: no more than the 5 of A* plus the start
        SearchComponents<Double, City, Double> components = GraphSearchProblem.startingFrom(City.Arad)
                .goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).components();
        LPAStar<Double, City, Double>.Iterator it = Hipster.createLPAStar(components).iterator();
        while (it.hasNext()) it.next();
        assertTrue("expanded " + it.getExpanded(), it.getExpanded() <= 6);
    }

    @Test
    public void testReplanAfterBlockingAndUnblocking() {
        GridWorld grid = new GridWorld(10, 10);
        int start = grid.cell(0, 5), goal = grid.cell(9, 5);
        LPAStar<Void, Integer, Double>.Iterator it = Hipster.createLPAStar(grid.components(start, goal)).iterator();
        assertEquals(9d, plan(it).getCost(), 0d);
        assertFalse(it.hasNext());

        // A wall in the middle, with a gap at the top
        for (int y = 1; y < 10; y++) {
            grid.blocked.add(grid.cell(5, y));
            it.addTransitionsChanged(grid.transitionsOf(grid.cell(5, y)));
        }
        WeightedNode<Void, Integer, Double> node = plan(it);
        assertEquals(grid.distance(start, goal), node.getCost(), 0d);
        // Up to the gap, through it and down again
        assertEquals(19d, node.getCost(), 0d);
        assertTrue(grid.isValidPath(Algorithm.recoverStatePath(node)));

        // Closing the gap: the goal is not reachable
        grid.blocked.add(grid.cell(5, 0));
        it.addTransitionsChanged(grid.transitionsOf(grid.cell(5, 0)));
        assertNull(plan(it));
        assertNull(it.getGoalNode());

        // Opening a gap in the middle again
        grid.blocked.remove(grid.cell(5, 5));
        it.addTransitionsChanged(grid.transitionsOf(grid.cell(5, 5)));
        node = plan(it);
        assertEquals(9d, node.getCost(), 0d);
        assertTrue(grid.isValidPath(Algorithm.recoverStatePath(node)));
    }

    @Test
    public void testRandomChangesMatchBreadthFirstSearch() {
        Random random = new Random(7);
        GridWorld grid = new GridWorld(15, 15);
        int start = grid.cell(0, 0), goal = grid.cell(14, 14);
        LPAStar<Void, Integer, Double>.Iterator it = Hipster.createLPAStar(grid.components(start, goal)).iterator();
        int incremental = 0, scratch = 0;
        for (int round = 0; round < 60; round++) {
            WeightedNode<Void, Integer, Double> node = plan(it);
            incremental += it.getExpanded();
            int expected = grid.distance(start, goal);
            if (expected < 0) {
                assertNull("round " + round, node);
            } else {
                assertNotNull("round " + round, node);
                List<Integer> path = Algorithm.recoverStatePath(node);
                assertEquals("round " + round, expected, node.getCost(), 0d);
                assertEquals(expected + 1, path.size());
                assertTrue(grid.isValidPath(path));
                assertEquals(start, (int) path.get(0));
            }
            // The same search from scratch
            LPAStar<Void, Integer, Double>.Iterator fresh = Hipster.createLPAStar(grid.components(start, goal)).iterator();
            plan(fresh);
            scratch += fresh.getExpanded();
            // Toggle a few random cells (not the start or the goal)
            for (int i = 0; i < 3; i++) {
                int cell = random.nextInt(grid.width * grid.height);
                if (cell == start || cell == goal) continue;
                if (!grid.blocked.remove(cell)) grid.blocked.add(cell);
                it.addTransitionsChanged(grid.transitionsOf(cell));
            }
        }
        assertTrue("incremental=" + incremental + ", from scratch=" + scratch, incremental < scratch);
    }

    @Test
    public void testDirectedGraph() {
        HipsterDirectedGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(1d)
                .connect("B").to("C").withEdge(1d)
                .connect("A").to("C").withEdge(5d)
                .connect("C").to("D").withEdge(1d)
                .connect("D").to("A").withEdge(1d)
                .createDirectedGraph();
        WeightedNode<Double, String, Double> goal = Hipster.createLPAStar(GraphSearchProblem.startingFrom("A")
                .goalAt("D").in(graph).takeCostsFromEdges().components()).search("D").getGoalNode();
        assertEquals(Arrays.asList("A", "B", "C", "D"), Algorithm.recoverStatePath(goal));
        assertEquals(3d, goal.getCost(), 0d);
    }
}
