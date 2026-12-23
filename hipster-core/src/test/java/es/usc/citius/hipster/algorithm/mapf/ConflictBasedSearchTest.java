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

package es.usc.citius.hipster.algorithm.mapf;

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.util.Function;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link ConflictBasedSearch} and {@link JointProblem}, on grids.
 */
public class ConflictBasedSearchTest {

    /** Moves on a grid of rows (". " free, "#" wall); states are "x,y". */
    public static Function<String, Iterable<String>> grid(final String... rows) {
        return new Function<String, Iterable<String>>() {
            @Override
            public Iterable<String> apply(String state) {
                String[] p = state.split(",");
                int x = Integer.parseInt(p[0]);
                int y = Integer.parseInt(p[1]);
                List<String> next = new ArrayList<String>();
                int[][] d = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
                for (int[] m : d) {
                    int nx = x + m[0];
                    int ny = y + m[1];
                    if (ny < 0 || ny >= rows.length || nx < 0 || nx >= rows[ny].length() || rows[ny].charAt(nx) == '#') continue;
                    next.add(nx + "," + ny);
                }
                return next;
            }
        };
    }

    private static double joint(List<String> starts, List<String> goals, Function<String, Iterable<String>> moves) {
        JointProblem<String> p = new JointProblem<String>(starts, goals, moves, moves);
        es.usc.citius.hipster.algorithm.Algorithm<Void, JointProblem.State<String>, WeightedNode<Void, JointProblem.State<String>, Double>>.SearchResult r =
                Hipster.createAStar(p.searchProblem(true)).search(p.<WeightedNode<Void, JointProblem.State<String>, Double>>goalTest());
        return r.isFound() ? r.getGoalNode().getCost() : -1;
    }

    private static void checkSolution(ConflictBasedSearch<String> cbs, List<String> starts, List<String> goals,
                                      ConflictBasedSearch<String>.TreeNode solution, Function<String, Iterable<String>> moves) {
        assertTrue(cbs.conflicts(solution.getPaths()).isEmpty());
        for (int a = 0; a < starts.size(); a++) {
            List<String> path = solution.getPaths().get(a);
            assertEquals(starts.get(a), path.get(0));
            assertEquals(goals.get(a), path.get(path.size() - 1));
            for (int t = 1; t < path.size(); t++) {
                boolean ok = path.get(t).equals(path.get(t - 1));
                for (String n : moves.apply(path.get(t - 1))) ok |= n.equals(path.get(t));
                assertTrue(ok);
            }
        }
    }

    @Test
    public void testCorridorWithAPocket() {
        // Two agents swap the ends of a corridor; one waits in the pocket
        Function<String, Iterable<String>> moves = grid(
                ".....",
                "##.##");
        List<String> starts = Arrays.asList("0,0", "4,0");
        List<String> goals = Arrays.asList("4,0", "0,0");
        ConflictBasedSearch<String> cbs = Hipster.createConflictBasedSearch(starts, goals, moves);
        ConflictBasedSearch<String>.TreeNode solution = cbs.solve();
        assertNotNull(solution);
        checkSolution(cbs, starts, goals, solution, moves);
        assertEquals(joint(starts, goals, moves), solution.getCost(), 0d);
        // One agent arrives at time 5 (it waits once to let the other one into the pocket), the other one at
        // time 6 (4 moves and 2 more into and out of the pocket)
        assertEquals(11d, solution.getCost(), 0d);
    }

    @Test
    public void testNoSolution() {
        // A corridor without a pocket: the agents can't pass each other
        Function<String, Iterable<String>> moves = grid("...");
        ConflictBasedSearch<String> cbs = Hipster.createConflictBasedSearch(Arrays.asList("0,0", "2,0"),
                Arrays.asList("2,0", "0,0"), moves);
        ConflictBasedSearch<String>.TreeIterator it = cbs.iterator();
        int n = 0;
        while (it.hasNext() && n < 2000) {
            it.next();
            n++;
        }
        assertNull(it.getSolution());
    }

    @Test
    public void testRandomGridsAgainstJointAStar() {
        Random random = new Random(3);
        int compared = 0;
        int limited = 0;
        for (int i = 0; i < 60; i++) {
            int w = 4 + random.nextInt(2);
            int h = 3 + random.nextInt(2);
            String[] rows = new String[h];
            List<String> free = new ArrayList<String>();
            for (int y = 0; y < h; y++) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < w; x++) {
                    boolean wall = random.nextDouble() < 0.2;
                    row.append(wall ? '#' : '.');
                    if (!wall) free.add(x + "," + y);
                }
                rows[y] = row.toString();
            }
            int agents = 2 + random.nextInt(2);
            if (free.size() < 2 * agents) continue;
            Collections.shuffle(free, random);
            List<String> starts = new ArrayList<String>(free.subList(0, agents));
            List<String> goals = new ArrayList<String>(free.subList(agents, 2 * agents));
            Function<String, Iterable<String>> moves = grid(rows);
            double expected = joint(starts, goals, moves);
            ConflictBasedSearch<String> cbs = Hipster.createConflictBasedSearch(starts, goals, moves);
            ConflictBasedSearch<String>.TreeIterator it = cbs.iterator();
            int n = 0;
            while (it.hasNext() && n < 5000) {
                it.next();
                n++;
            }
            ConflictBasedSearch<String>.TreeNode solution = it.getSolution();
            if (it.hasNext()) {
                // Limit reached: CBS can need very many nodes when agents block narrow passages (corridor
                // symmetry); the joint search doesn't have that problem
                limited++;
                continue;
            }
            compared++;
            if (expected < 0) {
                assertNull("grid " + i, solution);
            } else {
                assertNotNull("grid " + i + " " + Arrays.toString(rows) + starts + goals, solution);
                checkSolution(cbs, starts, goals, solution, moves);
                assertEquals("grid " + i + " " + Arrays.toString(rows) + starts + goals, expected, solution.getCost(), 0d);
            }
        }
        assertTrue("compared " + compared + ", limited " + limited, compared >= 40 && limited <= 3);
    }
}
