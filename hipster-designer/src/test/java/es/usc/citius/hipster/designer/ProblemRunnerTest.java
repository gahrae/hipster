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

package es.usc.citius.hipster.designer;

import es.usc.citius.hipster.model.CostNode;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ProblemRunnerTest {

    static String spec(String kind, String algorithm, String text, String... options) {
        StringBuilder sb = new StringBuilder("problem ").append(kind).append('\n');
        for (int i = 0; i < options.length; i += 2) sb.append("option ").append(options[i]).append(' ').append(options[i + 1]).append('\n');
        sb.append("algorithm ").append(algorithm).append('\n');
        for (String line : text.split("\n", -1)) sb.append('|').append(line).append('\n');
        return sb.toString();
    }

    static double cost(String spec) {
        ProblemRunner runner = new ProblemRunner(GraphProblemSpec.parse(spec));
        String json = runner.execute(0);
        assertTrue(json, json.contains("\"found\":true"));
        return 0;
    }

    static String json(String spec) {
        return GraphSearchRunner.run(spec);
    }

    static double goalCost(String json) {
        // The cost of the goal node: the third number of its entry in "nodes"
        int goal = Integer.parseInt(json.replaceAll("(?s).*\"goalNode\":(\\d+).*", "$1"));
        String[] nodes = json.replaceAll("(?s).*\"nodes\":\\[([^\\]]*)\\].*", "$1").split(",");
        return Double.parseDouble(nodes[goal * 4 + 2]);
    }

    static final String JUGS = String.join("\n", "var small 0..3", "var big 0..5", "start small=0 big=0", "goal big == 4",
            "action fill_small: small < 3 -> small = 3", "action fill_big: big < 5 -> big = 5",
            "action empty_small: small > 0 -> small = 0", "action empty_big: big > 0 -> big = 0",
            "action pour_small_big: small > 0 && big < 5 -> big = min(5, big + small), small = small - min(small, 5 - big)",
            "action pour_big_small: big > 0 && small < 3 -> small = min(3, small + big), big = big - min(big, 3 - small)");

    @Test
    public void testStateMachine() {
        for (String algorithm : new String[]{"bfs", "dijkstra", "astar", "idastar", "dfbnb"}) {
            String json = json(spec("machine", algorithm, JUGS, "heuristic", "on"));
            assertTrue(algorithm + json, json.contains("\"found\":true"));
            assertEquals(algorithm, 6, goalCost(json), 0);
            assertTrue(json.contains("\"labels\":[null,"));
        }
    }

    @Test
    public void testPlanning() {
        String blocks = String.join("\n", "objects block: a b c",
                "init ontable(a) ontable(b) on(c,a) clear(b) clear(c) handempty", "goal on(a,b) on(b,c)",
                "action pickup(?x - block)", "pre clear(?x) ontable(?x) handempty", "add holding(?x)",
                "del clear(?x) ontable(?x) handempty", "action putdown(?x - block)", "pre holding(?x)",
                "add ontable(?x) clear(?x) handempty", "del holding(?x)", "action stack(?x - block, ?y - block)",
                "pre holding(?x) clear(?y) ?x != ?y", "add on(?x,?y) clear(?x) handempty", "del holding(?x) clear(?y)",
                "action unstack(?x - block, ?y - block)", "pre on(?x,?y) clear(?x) handempty ?x != ?y",
                "add holding(?x) clear(?y)", "del on(?x,?y) clear(?x) handempty");
        for (String h : new String[]{"none", "goalcount", "max", "add", "ff"}) {
            String json = json(spec("planning", "astar", blocks, "heuristic", h));
            assertTrue(h + json, json.contains("\"found\":true"));
            if (h.equals("none") || h.equals("max")) assertEquals(h, 6, goalCost(json), 0);
        }
    }

    @Test
    public void testSokobanSudokuAlignment() {
        String level = "#######\n#     #\n# $@$ #\n#.   .#\n#######";
        double bfs = goalCost(json(spec("sokoban", "bfs", level)));
        assertEquals(bfs, goalCost(json(spec("sokoban", "astar", level, "heuristic", "on", "deadlocks", "true"))), 0);
        String sudoku = json(spec("sudoku", "dfs", "1...\n..2.\n.3..\n...4", "mrv", "true", "forward", "true"));
        assertTrue(sudoku, sudoku.contains("\"found\":true"));
        assertEquals(4, goalCost(json(spec("alignment", "astar", "GATTACA\nGCATGCU", "heuristic", "on", "mismatch", "1", "gap", "1"))), 0);
    }

    @Test
    public void testTravellingSalesman() {
        String cities = "A 0 0\nB 4 1\nC 7 4\nD 5 8\nE 1 6";
        double optimal = goalCost(json(spec("tsp", "dijkstra", cities)));
        assertEquals(optimal, goalCost(json(spec("tsp", "astar", cities, "heuristic", "on"))), 1e-9);
        assertEquals(optimal, goalCost(json(spec("tsp", "dfbnb", cities, "heuristic", "on"))), 1e-9);
        String local = json(spec("tsp", "hillclimbing", cities, "formulation", "tour"));
        assertTrue(local, local.contains("\"found\":true"));
        String restarts = json(spec("tsp", "randomrestart", cities, "formulation", "tour") + "param restarts 3\n");
        assertTrue(restarts, restarts.contains("\"found\":true"));
    }

    @Test
    public void testAgents() {
        String grid = "a..B\n.##.\nb..A";
        String cbs = json(spec("mapf", "cbs", grid));
        assertTrue(cbs, cbs.contains("\"found\":true"));
        assertEquals(10, goalCost(cbs), 0);
        assertTrue(cbs, cbs.contains("\"agentPaths\":[[\"0,0\""));
        String joint = json(spec("mapf", "astar", grid, "heuristic", "on"));
        assertEquals(10, goalCost(joint), 0);
        assertTrue(joint, joint.contains("\"agentPaths\":[[\"0,0\""));
    }

    @Test
    public void testErrors() {
        String json = json(spec("machine", "bfs", "var x 0..3\nstart x=0\ngoal y == 1\naction a: -> x = 1"));
        assertTrue(json, json.contains("\"error\":\"Line 3: unknown name y\""));
        json = json(spec("mapf", "bidirectional", "aA"));
        assertTrue(json, json.contains("can't search this kind of problem"));
    }

    @Test
    public void testNewGraphAlgorithms() {
        for (String id : new String[]{"dfbnb", "ksp", "lrtastar"}) {
            GraphSearchRunner runner = GraphSearchRunnerTest.run(GraphSearchRunnerTest.romania(id));
            assertEquals(id, 418d, (Double) ((CostNode<?, ?, ?, ?>) runner.getGoalNode()).getCost(), 0);
            assertEquals(id, GraphSearchRunnerTest.ROMANIA_OPTIMAL_PATH, GraphSearchRunnerTest.path(runner.getGoalNode()));
        }
        GraphSearchRunner ksp = GraphSearchRunnerTest.run(GraphSearchRunnerTest.romania("ksp") + "param k 3\n");
        assertEquals(3, ksp.getSolutions().size());
    }
}
