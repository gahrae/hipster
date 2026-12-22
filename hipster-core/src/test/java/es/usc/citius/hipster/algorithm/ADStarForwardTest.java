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

package es.usc.citius.hipster.algorithm;

import es.usc.citius.hipster.graph.GraphBuilder;
import es.usc.citius.hipster.graph.GraphSearchProblem;
import es.usc.citius.hipster.graph.HipsterGraph;
import es.usc.citius.hipster.model.function.impl.ADStarNodeExpander;
import es.usc.citius.hipster.model.function.impl.ADStarNodeFactory;
import es.usc.citius.hipster.model.impl.ADStarNodeImpl;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.util.examples.RomanianProblem;
import es.usc.citius.hipster.util.examples.RomanianProblem.City;
import org.junit.Test;

import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.function.HeuristicFunction;

import java.util.*;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ADStarForwardTest {

    static <S> ADStarForward<Double, S, Double, ADStarNodeImpl<Double, S, Double>>.Iterator iterator(
            SearchComponents<Double, S, Double> components, double epsilon) {
        ADStarNodeFactory<Double, S, Double> factory = new ADStarNodeFactory<Double, S, Double>(components);
        ADStarNodeExpander<Double, S, Double, ADStarNodeImpl<Double, S, Double>> expander =
                new ADStarNodeExpander<Double, S, Double, ADStarNodeImpl<Double, S, Double>>(components, factory, epsilon);
        return new ADStarForward<Double, S, Double, ADStarNodeImpl<Double, S, Double>>(
                components.getBegin(), components.getGoal(), expander).iterator();
    }

    static <S> int drain(java.util.Iterator<?> it) {
        int steps = 0;
        while (it.hasNext() && steps < 10000) {
            it.next();
            steps++;
        }
        return steps;
    }

    @Test
    public void endsWhenTheGoalCantBeReached() {
        HipsterGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(1d).connect("C").to("D").withEdge(1d).createDirectedGraph();
        ADStarForward<Double, String, Double, ADStarNodeImpl<Double, String, Double>>.Iterator it = iterator(
                GraphSearchProblem.startingFrom("A").goalAt("D").in(graph).takeCostsFromEdges().components(), 1);
        assertTrue(drain(it) < 10000);
        assertTrue(Collections.min(it.getGoalNodes()).getG().isInfinite());
    }

    @Test
    public void endsOnATinyGraph() {
        HipsterGraph<String, Double> graph = GraphBuilder.<String, Double>create()
                .connect("A").to("B").withEdge(1d).createDirectedGraph();
        ADStarForward<Double, String, Double, ADStarNodeImpl<Double, String, Double>>.Iterator it = iterator(
                GraphSearchProblem.startingFrom("A").goalAt("B").in(graph).takeCostsFromEdges().components(), 1);
        assertTrue(drain(it) < 10000);
        assertEquals(1d, Collections.min(it.getGoalNodes()).getG(), 0);
    }

    @Test
    public void improvesTheCostAsEpsilonGoesDown() {
        SearchComponents<Double, City, Double> components = GraphSearchProblem.startingFrom(City.Arad)
                .goalAt(City.Bucharest).in(RomanianProblem.graph()).takeCostsFromEdges()
                .useHeuristicFunction(RomanianProblem.heuristicFunction()).components();
        ADStarForward<Double, City, Double, ADStarNodeImpl<Double, City, Double>>.Iterator it = iterator(components, 3);
        double previous = Double.POSITIVE_INFINITY;
        for (double epsilon = 3; ; epsilon -= 0.5) {
            if (epsilon < 3) it.setEpsilon(epsilon);
            assertTrue(drain(it) < 10000);
            double cost = Collections.min(it.getGoalNodes()).getG();
            assertTrue(cost <= previous);
            previous = cost;
            if (epsilon <= 1) break;
        }
        assertEquals(418d, previous, 0);
    }

    /** A directed graph whose weights can change between searches; weights[i][j] < 0 means no edge. */
    static final class Mutable {
        final double[][] w;

        Mutable(double[][] w) { this.w = w; }

        SearchComponents<Double, Integer, Double> components(final int goal) {
            TransitionFunction<Double, Integer> succ = new TransitionFunction<Double, Integer>() {
                public Iterable<Transition<Double, Integer>> transitionsFrom(Integer s) {
                    List<Transition<Double, Integer>> r = new ArrayList<Transition<Double, Integer>>();
                    for (int j = 0; j < w.length; j++) if (w[s][j] >= 0) r.add(Transition.<Double, Integer>create(s, null, j));
                    return r;
                }
            };
            TransitionFunction<Double, Integer> pred = new TransitionFunction<Double, Integer>() {
                public Iterable<Transition<Double, Integer>> transitionsFrom(Integer s) {
                    List<Transition<Double, Integer>> r = new ArrayList<Transition<Double, Integer>>();
                    for (int i = 0; i < w.length; i++) if (w[i][s] >= 0) r.add(Transition.<Double, Integer>create(s, null, i));
                    return r;
                }
            };
            CostFunction<Double, Integer, Double> cost = new CostFunction<Double, Integer, Double>() {
                public Double evaluate(Transition<Double, Integer> t) {
                    double c = w[t.getFromState()][t.getState()];
                    return c >= 0 ? c : Double.POSITIVE_INFINITY;
                }
            };
            HeuristicFunction<Integer, Double> zero = new HeuristicFunction<Integer, Double>() {
                public Double estimate(Integer s) { return 0d; }
            };
            return new SearchComponents<Double, Integer, Double>(0, goal, cost, zero, succ, pred,
                    BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());
        }

        double dijkstra(int goal) {
            double[] d = new double[w.length];
            Arrays.fill(d, Double.POSITIVE_INFINITY);
            d[0] = 0;
            boolean[] done = new boolean[w.length];
            for (int k = 0; k < w.length; k++) {
                int u = -1;
                for (int i = 0; i < w.length; i++) if (!done[i] && (u < 0 || d[i] < d[u])) u = i;
                if (Double.isInfinite(d[u])) break;
                done[u] = true;
                for (int j = 0; j < w.length; j++) if (w[u][j] >= 0) d[j] = Math.min(d[j], d[u] + w[u][j]);
            }
            return d[goal];
        }
    }

    /** The cost of the path AD* gives for the goal, from the parents, or -1 if it isn't a path of the graph. */
    static double pathCost(ADStarNodeImpl<Double, Integer, Double> goal, double[][] w) {
        List<Integer> states = new ArrayList<Integer>();
        for (ADStarNodeImpl<Double, Integer, Double> n = goal; n != null; n = n.previousNode()) {
            states.add(0, n.state());
            if (states.size() > w.length) return -1;
        }
        if (states.get(0) != 0) return -1;
        double cost = 0;
        for (int i = 1; i < states.size(); i++) {
            double c = w[states.get(i - 1)][states.get(i)];
            if (c < 0) return -1;
            cost += c;
        }
        return cost;
    }

    @Test
    public void matchesDijkstraBeforeAndAfterCostsChange() {
        Random random = new Random(5);
        int wrong = 0;
        for (int g = 0; g < 1000; g++) {
            int n = 3 + random.nextInt(10);
            double[][] w = new double[n][n];
            for (double[] row : w) Arrays.fill(row, -1);
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (i != j && random.nextDouble() < 0.35) w[i][j] = 1 + random.nextInt(9);
            Mutable graph = new Mutable(w);
            int goal = n - 1;
            ADStarForward<Double, Integer, Double, ADStarNodeImpl<Double, Integer, Double>>.Iterator it =
                    iterator(graph.components(goal), 1);
            for (int round = 0; round < 4; round++) {
                if (round > 0) {
                    // Change a few edges: new costs, new edges and removed edges
                    List<Transition<Double, Integer>> changed = new ArrayList<Transition<Double, Integer>>();
                    for (int c = 0; c < 3; c++) {
                        int i = random.nextInt(n), j = random.nextInt(n);
                        if (i == j) continue;
                        w[i][j] = random.nextDouble() < 0.3 ? -1 : 1 + random.nextInt(9);
                        changed.add(Transition.<Double, Integer>create(i, null, j));
                    }
                    it.addTransitionsChanged(changed);
                }
                assertTrue(drain(it) < 10000);
                ADStarNodeImpl<Double, Integer, Double> best = Collections.min(it.getGoalNodes());
                double expected = graph.dijkstra(goal);
                boolean ok = best.getG() == expected && (Double.isInfinite(expected) || pathCost(best, w) == expected);
                if (!ok) wrong++;
            }
        }
        assertEquals(0, wrong);
    }

    @Test
    public void staysWithinEpsilonOfTheBestCostOnRandomGraphs() {
        Random random = new Random(9);
        int wrong = 0;
        for (int g = 0; g < 500; g++) {
            int n = 3 + random.nextInt(10);
            double[][] w = new double[n][n];
            for (double[] row : w) Arrays.fill(row, -1);
            for (int i = 0; i < n; i++)
                for (int j = 0; j < n; j++)
                    if (i != j && random.nextDouble() < 0.35) w[i][j] = 1 + random.nextInt(9);
            Mutable graph = new Mutable(w);
            int goal = n - 1;
            double best = graph.dijkstra(goal);
            ADStarForward<Double, Integer, Double, ADStarNodeImpl<Double, Integer, Double>>.Iterator it =
                    iterator(graph.components(goal), 3);
            for (double epsilon = 3; epsilon >= 1; epsilon -= 1) {
                if (epsilon < 3) it.setEpsilon(epsilon);
                assertTrue(drain(it) < 10000);
                ADStarNodeImpl<Double, Integer, Double> found = Collections.min(it.getGoalNodes());
                boolean ok = Double.isInfinite(best) ? found.getG().isInfinite()
                        : found.getG() <= epsilon * best && found.getG() >= best && pathCost(found, w) == found.getG();
                if (epsilon == 1 && found.getG() != best) ok = false;
                if (!ok) wrong++;
            }
        }
        assertEquals(0, wrong);
    }
}
