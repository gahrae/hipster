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

package es.usc.citius.hipster.util.examples;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch;
import es.usc.citius.hipster.algorithm.mapf.JointProblem;
import es.usc.citius.hipster.model.impl.WeightedNode;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

public class ExampleProblemsTest {

    static final String JUGS = String.join("\n",
            "# Measure 4 litres with a 3-litre and a 5-litre jug",
            "var small 0..3",
            "var big 0..5",
            "start small=0 big=0",
            "goal big == 4",
            "action fill_small: small < 3 -> small = 3",
            "action fill_big: big < 5 -> big = 5",
            "action empty_small: small > 0 -> small = 0",
            "action empty_big: big > 0 -> big = 0",
            "action pour_small_big: small > 0 && big < 5 -> big = min(5, big + small), small = small - min(small, 5 - big)",
            "action pour_big_small: big > 0 && small < 3 -> small = min(3, small + big), big = big - min(big, 3 - small)");

    static final String HANOI = String.join("\n",
            "# peg[d] is the peg of disc d (1 is the smallest)",
            "var peg[1..3] 1..3",
            "start peg=1",
            "goal all(d in 1..3: peg[d] == 3)",
            "action move(d in 1..3, to in 1..3): peg[d] != to && all(e in 1..d-1: peg[e] != peg[d] && peg[e] != to) -> peg[d] = to",
            "heuristic count(d in 1..3: peg[d] != 3)");

    static final String PANCAKES = String.join("\n",
            "var p[1..5] 1..5",
            "start p=[3,1,5,2,4]",
            "goal all(i in 1..5: p[i] == i)",
            "action flip(k in 2..5): true -> for i in 1..k: p[i] = p[k + 1 - i]",
            "# gap heuristic: adjacent pancakes that aren't consecutive (the plate is 6)",
            "heuristic count(i in 1..4: abs(p[i] - p[i + 1]) != 1) + (p[5] != 5)");

    @Test
    public void testWaterJugs() {
        StateMachine m = StateMachine.parse(JUGS);
        Algorithm<StateMachine.Move, StateMachine.State, WeightedNode<StateMachine.Move, StateMachine.State, Double>>.SearchResult r =
                Hipster.createBreadthFirstSearch(m.searchProblem(false)).search(m.<WeightedNode<StateMachine.Move, StateMachine.State, Double>>goalTest());
        WeightedNode<StateMachine.Move, StateMachine.State, Double> goal = r.getGoalNode();
        assertTrue(m.isGoal(goal.state()));
        assertEquals(6, goal.pathSize() - 1);
        assertEquals("small=0 big=0", m.getInitialState().toString());
        assertEquals(4, goal.state().get("big"));
    }

    @Test
    public void testHanoiWithParametersAndAggregates() {
        StateMachine m = StateMachine.parse(HANOI);
        WeightedNode<StateMachine.Move, StateMachine.State, Double> goal = Hipster.createAStar(m.searchProblem(true))
                .search(m.<WeightedNode<StateMachine.Move, StateMachine.State, Double>>goalTest()).getGoalNode();
        assertEquals(7, goal.getCost(), 0);
        assertEquals("move(1,3)", goal.path().get(1).action().toString());
        assertEquals("peg=[3,3,3]", goal.state().toString());
    }

    @Test
    public void testPancakesWithLoopEffects() {
        StateMachine m = StateMachine.parse(PANCAKES);
        WeightedNode<StateMachine.Move, StateMachine.State, Double> astar = Hipster.createAStar(m.searchProblem(true))
                .search(m.<WeightedNode<StateMachine.Move, StateMachine.State, Double>>goalTest()).getGoalNode();
        WeightedNode<StateMachine.Move, StateMachine.State, Double> bfs = Hipster.createBreadthFirstSearch(m.searchProblem(false))
                .search(m.<WeightedNode<StateMachine.Move, StateMachine.State, Double>>goalTest()).getGoalNode();
        assertEquals(bfs.getCost(), astar.getCost(), 0);
        // A flip of the 2 top pancakes reverses them, using the values before the action
        StateMachine.State s = m.getInitialState();
        assertEquals("p=[1,3,5,2,4]", m.transitionsFrom(s).get(0).getState().toString());
    }

    @Test
    public void testCostsAndRangeChecks() {
        StateMachine m = StateMachine.parse("var x 0..3\nstart x=0\ngoal x == 3\naction up cost 2: -> x = x + 1\naction jump: -> x = x + 3\ncost 10");
        List<es.usc.citius.hipster.model.Transition<StateMachine.Move, StateMachine.State>> t = m.transitionsFrom(m.getInitialState());
        assertEquals(2, t.size());
        assertEquals(2, t.get(0).getAction().getCost(), 0);
        assertEquals(10, t.get(1).getAction().getCost(), 0);
        // From x=1 the jump leaves the range of x: it doesn't apply
        assertEquals(1, m.transitionsFrom(t.get(0).getState()).size());
    }

    @Test
    public void testParseErrors() {
        assertError("Line 2: unknown name y", "var x 0..3\ngoal y == 1\nstart x=0\naction a: -> x = 1");
        assertError("No goal", "var x 0..3\nstart x=0\naction a: -> x = 1");
        assertError("The start doesn't give a value to x", "var x 0..3\ngoal x == 1\naction a: -> x = 1");
        assertError("Line 4: an effect assigns with '=', not '=='", "var x 0..3\nstart x=0\ngoal x == 1\naction a: -> x == 1");
        assertError("Line 2: the start value 5 of x is out of its range (0..3)", "var x 0..3\nstart x=5\ngoal x == 1\naction a: -> x = 1");
        assertError("Line 1: unknown line 'variable'", "variable x 0..3");
    }

    private static void assertError(String expected, String text) {
        try {
            StateMachine.parse(text);
            fail("No error for " + text);
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage(), e.getMessage().startsWith(expected));
        }
    }

    @Test
    public void testSokoban() {
        Sokoban s = Sokoban.parse(String.join("\n",
                "#######",
                "#     #",
                "# $@$ #",
                "#.   .#",
                "#######"));
        WeightedNode<String, String, Double> bfs = Hipster.createBreadthFirstSearch(s.searchProblem(false, false))
                .search(s.<WeightedNode<String, String, Double>>goalTest()).getGoalNode();
        WeightedNode<String, String, Double> astar = Hipster.createAStar(s.searchProblem(true, true))
                .search(s.<WeightedNode<String, String, Double>>goalTest()).getGoalNode();
        assertTrue(s.isGoal(bfs.state()));
        assertEquals(bfs.getCost(), astar.getCost(), 0);
        try {
            Sokoban.parse("#@$#");
            fail();
        } catch (IllegalArgumentException e) {
            assertEquals("The level has 1 boxes and 0 goals", e.getMessage());
        }
    }

    @Test
    public void testSudoku() {
        Sudoku s = Sudoku.parse("1...\n..2.\n.3..\n...4");
        for (boolean mrv : new boolean[]{false, true}) {
            for (boolean fc : new boolean[]{false, true}) {
                WeightedNode<Void, String, Double> goal = Hipster.createDepthFirstSearch(s.searchProblem(false, mrv, fc))
                        .search(s.<WeightedNode<Void, String, Double>>goalTest()).getGoalNode();
                assertNotNull(goal);
                assertNull(s.conflict(goal.state()));
                assertTrue(s.isGoal(goal.state()));
                assertEquals(12, goal.getCost(), 0);
            }
        }
        Sudoku hard = Sudoku.parse("53..7..../6..195.../.98....6./8...6...3/4..8.3..1/7...2...6/.6....28./...419..5/....8..79");
        String solved = Hipster.createDepthFirstSearch(hard.searchProblem(false, true, true))
                .search(hard.<WeightedNode<Void, String, Double>>goalTest()).getGoalNode().state();
        assertEquals("534678912672195348198342567859761423426853791713924856961537284287419635345286179", solved);
        try {
            Sudoku.parse("11../..../..../....");
            fail();
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().startsWith("The value 1 is repeated"));
        }
    }

    @Test
    public void testTravellingSalesman() {
        TravellingSalesman tsp = new TravellingSalesman(Arrays.asList("A", "B", "C", "D", "E", "F"),
                new double[]{0, 4, 7, 5, 1, 3}, new double[]{0, 1, 4, 8, 6, 3});
        WeightedNode<Void, String, Double> astar = Hipster.createAStar(tsp.pathProblem(true))
                .search(tsp.<WeightedNode<Void, String, Double>>closedTour()).getGoalNode();
        WeightedNode<Void, String, Double> dijkstra = Hipster.createDijkstra(tsp.pathProblem(false))
                .search(tsp.<WeightedNode<Void, String, Double>>closedTour()).getGoalNode();
        assertEquals(dijkstra.getCost(), astar.getCost(), 1e-9);
        String tour = astar.state();
        assertEquals(astar.getCost(), tsp.length(tour.substring(0, tour.lastIndexOf(','))), 1e-9);
        // Hill climbing with 2-opt moves can't do better than the optimum
        WeightedNode<Void, String, Double> local = null;
        for (WeightedNode<Void, String, Double> n : Hipster.createHillClimbing(tsp.tourProblem(tsp.getInitialTour()), false)) {
            local = n;
            if (local.pathSize() > 50) break;
        }
        assertTrue(tsp.length(local.state()) >= astar.getCost() - 1e-9);
    }

    @Test
    public void testSequenceAlignment() {
        SequenceAlignment a = new SequenceAlignment("GATTACA", "GCATGCU", 1, 1);
        WeightedNode<String, String, Double> astar = Hipster.createAStar(a.searchProblem(true)).search(a.getGoal()).getGoalNode();
        WeightedNode<String, String, Double> dijkstra = Hipster.createDijkstra(a.searchProblem(false)).search(a.getGoal()).getGoalNode();
        // Levenshtein distance of GATTACA and GCATGCU
        assertEquals(4, astar.getCost(), 0);
        assertEquals(4, dijkstra.getCost(), 0);
        String[] aligned = SequenceAlignment.alignment(actions(astar));
        assertEquals("GATTACA", aligned[0].replace("-", ""));
        assertEquals("GCATGCU", aligned[1].replace("-", ""));
    }

    private static List<String> actions(WeightedNode<String, String, Double> node) {
        List<String> result = new java.util.ArrayList<String>();
        for (WeightedNode<String, String, Double> n : node.path()) if (n.action() != null) result.add(n.action());
        return result;
    }

    @Test
    public void testAgentGrid() {
        AgentGrid g = AgentGrid.parse(String.join("\n",
                "a..B",
                ".##.",
                "b..A"));
        assertEquals(Arrays.asList("0,0", "0,2"), g.getStarts());
        assertEquals(Arrays.asList("3,2", "3,0"), g.getGoals());
        ConflictBasedSearch<String> cbs = new ConflictBasedSearch<String>(g.getStarts(), g.getGoals(), g.moveFunction(), g.moveFunction());
        ConflictBasedSearch<String>.TreeNode solution = cbs.solve();
        JointProblem<String> joint = new JointProblem<String>(g.getStarts(), g.getGoals(), g.moveFunction(), g.moveFunction());
        WeightedNode<Void, JointProblem.State<String>, Double> best = Hipster.createAStar(joint.searchProblem(true))
                .search(joint.<WeightedNode<Void, JointProblem.State<String>, Double>>goalTest()).getGoalNode();
        assertEquals(best.getCost(), solution.getCost(), 0);
        assertEquals(10, solution.getCost(), 0);
    }
}
