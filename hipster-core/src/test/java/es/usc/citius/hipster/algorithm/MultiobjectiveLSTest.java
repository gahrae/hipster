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
import es.usc.citius.hipster.graph.HipsterDirectedGraph;
import es.usc.citius.hipster.model.function.BinaryFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.impl.WeightedNode;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.assertEquals;

public class MultiobjectiveLSTest {

    /** Two costs; a cost is less than another when it dominates it (Pareto). */
    static class Cost implements Comparable<Cost> {
        final double c1;
        final double c2;

        Cost(double c1, double c2) {
            this.c1 = c1;
            this.c2 = c2;
        }

        boolean dominates(Cost o) {
            return c1 <= o.c1 && c2 <= o.c2 && (c1 < o.c1 || c2 < o.c2);
        }

        @Override
        public int compareTo(Cost o) {
            if (dominates(o)) return -1;
            if (o.dominates(this)) return 1;
            return 0;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Cost && ((Cost) o).c1 == c1 && ((Cost) o).c2 == c2;
        }

        @Override
        public int hashCode() {
            return (int) (c1 * 31 + c2);
        }

        @Override
        public String toString() {
            return "(" + (int) c1 + "," + (int) c2 + ")";
        }
    }

    static final BinaryOperation<Cost> ALGEBRA = new BinaryOperation<Cost>(new BinaryFunction<Cost>() {
        @Override
        public Cost apply(Cost a, Cost b) {
            return new Cost(a.c1 + b.c1, a.c2 + b.c2);
        }
    }, new Cost(0, 0), new Cost(Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY));

    static class Edge {
        final int from;
        final int to;
        final Cost cost;

        Edge(int from, int to, Cost cost) {
            this.from = from;
            this.to = to;
            this.cost = cost;
        }
    }

    /** Costs of the Pareto front, found by listing every simple path. */
    static Set<String> bruteForce(int n, List<Edge> edges) {
        List<Cost> all = new ArrayList<Cost>();
        paths(0, n - 1, new boolean[n], new Cost(0, 0), edges, all);
        Set<String> front = new TreeSet<String>();
        for (Cost c : all) {
            boolean dominated = false;
            for (Cost d : all) if (d.dominates(c)) dominated = true;
            if (!dominated) front.add(c.toString());
        }
        return front;
    }

    static void paths(int at, int goal, boolean[] seen, Cost cost, List<Edge> edges, List<Cost> out) {
        if (at == goal) {
            out.add(cost);
            return;
        }
        seen[at] = true;
        for (Edge e : edges) {
            if (e.from == at && !seen[e.to]) paths(e.to, goal, seen, ALGEBRA.apply(cost, e.cost), edges, out);
        }
        seen[at] = false;
    }

    /** Costs of the paths the algorithm keeps for the goal, in order, with repeats. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static List<String> algorithm(int n, List<Edge> edges) {
        GraphBuilder<String, Cost> builder = GraphBuilder.create();
        for (Edge e : edges) builder.connect(String.valueOf(e.from)).to(String.valueOf(e.to)).withEdge(e.cost);
        HipsterDirectedGraph<String, Cost> graph = builder.createDirectedGraph();
        MultiobjectiveLS<Cost, String, Cost, WeightedNode<Cost, String, Cost>> ls = Hipster.createMultiobjectiveLS(
                GraphSearchProblem.startingFrom("0").in(graph).useGenericCosts(ALGEBRA).build());
        MultiobjectiveLS.Iterator it = (MultiobjectiveLS.Iterator) ls.iterator();
        while (it.hasNext()) it.next();
        Collection<WeightedNode<Cost, String, Cost>> nodes =
                (Collection<WeightedNode<Cost, String, Cost>>) it.getNonDominated().get(String.valueOf(n - 1));
        List<String> costs = new ArrayList<String>();
        if (nodes != null) for (WeightedNode<Cost, String, Cost> node : nodes) costs.add(node.getCost().toString());
        return costs;
    }

    @Test
    public void findsTheParetoFrontOfRandomGraphs() {
        Random random = new Random(3);
        int wrong = 0;
        int repeated = 0;
        String first = null;
        for (int g = 0; g < 300; g++) {
            int n = 4 + random.nextInt(4);
            List<Edge> edges = new ArrayList<Edge>();
            for (int a = 0; a < n; a++) {
                for (int b = 0; b < n; b++) {
                    if (a != b && random.nextDouble() < 0.4) {
                        edges.add(new Edge(a, b, new Cost(1 + random.nextInt(5), 1 + random.nextInt(5))));
                    }
                }
            }
            Set<String> expected = bruteForce(n, edges);
            List<String> found = algorithm(n, edges);
            Set<String> distinct = new TreeSet<String>(found);
            if (distinct.size() < found.size()) repeated++;
            if (!distinct.equals(expected)) {
                wrong++;
                if (first == null) first = "graph " + g + ": expected " + expected + ", found " + found;
            }
        }
        assertEquals(first, 0, wrong);
        // Different paths can have the same costs: they are all kept
        assertEquals(3, repeated);
    }
}
