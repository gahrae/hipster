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

package es.usc.citius.hipster.planning;

import es.usc.citius.hipster.algorithm.Algorithm;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.model.impl.WeightedNode;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Tests for {@link StripsProblem}.
 */
public class StripsProblemTest {

    /** Blocks world: c is on a; build the tower a on b on c. */
    static StripsProblem blocks() {
        return StripsProblem.builder()
                .objectsOfType("block", "a", "b", "c")
                .init("ontable(a)", "ontable(b)", "on(c,a)", "clear(b)", "clear(c)", "handempty")
                .goal("on(a,b)", "on(b,c)")
                .action("pickup(?x - block)")
                    .pre("clear(?x)", "ontable(?x)", "handempty")
                    .add("holding(?x)")
                    .del("clear(?x)", "ontable(?x)", "handempty")
                .action("putdown(?x - block)")
                    .pre("holding(?x)")
                    .add("ontable(?x)", "clear(?x)", "handempty")
                    .del("holding(?x)")
                .action("stack(?x - block, ?y - block)")
                    .pre("holding(?x)", "clear(?y)", "?x != ?y")
                    .add("on(?x,?y)", "clear(?x)", "handempty")
                    .del("holding(?x)", "clear(?y)")
                .action("unstack(?x - block, ?y - block)")
                    .pre("on(?x,?y)", "clear(?x)", "handempty", "?x != ?y")
                    .add("holding(?x)", "clear(?y)")
                    .del("on(?x,?y)", "clear(?x)", "handempty")
                .build();
    }

    private static WeightedNode<StripsAction, StripsState, Double> astar(StripsProblem p, StripsHeuristic h) {
        Algorithm<StripsAction, StripsState, WeightedNode<StripsAction, StripsState, Double>>.SearchResult r =
                Hipster.createAStar(p.searchProblem(h)).search(p.<WeightedNode<StripsAction, StripsState, Double>>goalTest());
        assertTrue(r.isFound());
        return r.getGoalNode();
    }

    @Test
    public void testGrounding() {
        StripsProblem p = blocks();
        // 3 pickup + 3 putdown + 6 stack + 6 unstack (x != y)
        assertEquals(18, p.getActions().size());
        assertTrue(p.getInitialState().has("on(c, a)"));
        assertFalse(p.getInitialState().has("on(a,b)"));
        assertFalse(p.isGoal(p.getInitialState()));
        assertEquals("ontable(a) ontable(b) on(c,a) clear(b) clear(c) handempty", p.getInitialState().toString());
    }

    @Test
    public void testOptimalPlan() {
        StripsProblem p = blocks();
        WeightedNode<StripsAction, StripsState, Double> uniform = astar(p, StripsHeuristic.NONE);
        WeightedNode<StripsAction, StripsState, Double> hmax = astar(p, StripsHeuristic.MAX);
        // The Sussman anomaly: unstack c, put it down, pick up b, stack on c, pick up a, stack on b
        assertEquals(6d, uniform.getCost(), 0d);
        assertEquals(6d, hmax.getCost(), 0d);
        List<StripsAction> plan = Algorithm.recoverActionPath(hmax);
        assertTrue(p.isValidPlan(plan));
        assertEquals("unstack(c,a)", plan.get(0).getName());
    }

    @Test
    public void testHeuristics() {
        StripsProblem p = blocks();
        StripsState s = p.getInitialState();
        assertEquals(0d, p.estimate(s, StripsHeuristic.NONE), 0d);
        assertEquals(2d, p.estimate(s, StripsHeuristic.GOAL_COUNT), 0d);
        double max = p.estimate(s, StripsHeuristic.MAX);
        double add = p.estimate(s, StripsHeuristic.ADD);
        double ff = p.estimate(s, StripsHeuristic.FF);
        assertTrue(max > 0 && max <= 6);
        assertTrue(add >= max);
        assertTrue(ff >= max && ff <= add);
        // The goal estimates 0 with every heuristic
        WeightedNode<StripsAction, StripsState, Double> goal = astar(p, StripsHeuristic.MAX);
        for (StripsHeuristic h : StripsHeuristic.values()) assertEquals(0d, p.estimate(goal.state(), h), 0d);
    }

    @Test
    public void testGreedyWithFF() {
        StripsProblem p = blocks();
        WeightedNode<StripsAction, StripsState, Double> goal = Hipster.createGreedyBestFirstSearch(p.searchProblem(StripsHeuristic.FF))
                .search(p.<WeightedNode<StripsAction, StripsState, Double>>goalTest()).getGoalNode();
        assertTrue(p.isValidPlan(Algorithm.recoverActionPath(goal)));
    }

    /** Logistics: a package moves between two cities by truck and plane. */
    @Test
    public void testLogistics() {
        StripsProblem p = StripsProblem.builder()
                .objectsOfType("truck", "t1", "t2")
                .objectsOfType("plane", "p1")
                .objectsOfType("place", "home", "airport1", "airport2", "office")
                .objectsOfType("package", "box")
                .init("at(t1,home)", "at(t2,airport2)", "at(p1,airport1)", "at(box,home)",
                        "road(home,airport1)", "road(airport1,home)", "road(airport2,office)", "road(office,airport2)",
                        "air(airport1,airport2)", "air(airport2,airport1)", "in-city-1(t1)")
                .goal("at(box,office)")
                .action("drive(?t - truck, ?from - place, ?to - place)")
                    .pre("at(?t,?from)", "road(?from,?to)").add("at(?t,?to)").del("at(?t,?from)")
                .action("fly(?p - plane, ?from - place, ?to - place)")
                    .pre("at(?p,?from)", "air(?from,?to)").add("at(?p,?to)").del("at(?p,?from)").cost(3)
                .action("load-truck(?b - package, ?t - truck, ?l - place)")
                    .pre("at(?b,?l)", "at(?t,?l)").add("in(?b,?t)").del("at(?b,?l)")
                .action("unload-truck(?b - package, ?t - truck, ?l - place)")
                    .pre("in(?b,?t)", "at(?t,?l)").add("at(?b,?l)").del("in(?b,?t)")
                .action("load-plane(?b - package, ?p - plane, ?l - place)")
                    .pre("at(?b,?l)", "at(?p,?l)").add("in(?b,?p)").del("at(?b,?l)")
                .action("unload-plane(?b - package, ?p - plane, ?l - place)")
                    .pre("in(?b,?p)", "at(?p,?l)").add("at(?b,?l)").del("in(?b,?p)")
                .build();
        WeightedNode<StripsAction, StripsState, Double> uniform = astar(p, StripsHeuristic.NONE);
        WeightedNode<StripsAction, StripsState, Double> hmax = astar(p, StripsHeuristic.MAX);
        assertEquals(uniform.getCost(), hmax.getCost(), 0d);
        // load, drive, unload, load-plane, fly (3), unload-plane, load, drive, unload
        assertEquals(11d, hmax.getCost(), 0d);
        assertTrue(p.isValidPlan(Algorithm.recoverActionPath(hmax)));
        // Unreachable actions (drive t1 to the office) are not grounded
        for (StripsAction a : p.getActions()) assertFalse(a.getName(), a.getName().equals("drive(t1,airport2,office)"));
    }

    @Test
    public void testParseText() {
        StripsProblem p = StripsProblem.parse(String.join("\n",
                "# Sussman anomaly",
                "objects block: a b c",
                "init ontable(a) ontable(b) on(c, a) clear(b) clear(c) handempty",
                "goal on(a,b) on(b,c)",
                "action pickup(?x - block)",
                "  pre clear(?x) ontable(?x) handempty",
                "  add holding(?x)",
                "  del clear(?x) ontable(?x) handempty",
                "action putdown(?x - block)",
                "  pre holding(?x)",
                "  add ontable(?x) clear(?x) handempty",
                "  del holding(?x)",
                "action stack(?x - block, ?y - block)",
                "  pre holding(?x) clear(?y) ?x != ?y",
                "  add on(?x,?y) clear(?x) handempty",
                "  del holding(?x) clear(?y)",
                "action unstack(?x - block, ?y - block)",
                "  pre on(?x,?y) clear(?x) handempty ?x != ?y",
                "  add holding(?x) clear(?y)",
                "  del on(?x,?y) clear(?x) handempty",
                "  cost 1"));
        assertEquals(blocks().getActions().size(), p.getActions().size());
        WeightedNode<StripsAction, StripsState, Double> goal = Hipster.createAStar(p.searchProblem(StripsHeuristic.MAX))
                .search(p.<WeightedNode<StripsAction, StripsState, Double>>goalTest()).getGoalNode();
        assertEquals(6d, goal.getCost(), 0d);
        try {
            StripsProblem.parse("objects a\npre p(a)");
            org.junit.Assert.fail();
        } catch (IllegalArgumentException e) {
            assertEquals("Line 2: 'pre' before the first action", e.getMessage());
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void testUnknownParameter() {
        StripsProblem.builder().objects("a").init("p(a)").goal("q(a)")
                .action("go(?x)").pre("p(?y)").add("q(?x)").build();
    }

    @Test
    public void testDeadEndsAreInfinite() {
        StripsProblem p = StripsProblem.builder().objects("a").init("p(a)").goal("q(a)")
                .action("go(?x)").pre("r(?x)").add("q(?x)").build();
        assertEquals(0, p.getActions().size());
        assertEquals(Double.POSITIVE_INFINITY, p.estimate(p.getInitialState(), StripsHeuristic.FF), 0d);
        assertEquals(Double.POSITIVE_INFINITY, p.estimate(p.getInitialState(), StripsHeuristic.MAX), 0d);
    }
}
