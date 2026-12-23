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

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * <p>
 * The travelling salesman problem on cities with positions (straight-line distances): the shortest tour that
 * visits every city once and returns to the first one. Two formulations:
 * </p>
 * <ul>
 *     <li><b>As a path</b> ({@link #pathProblem}): a state is a partial tour from the first city, like
 *     {@code A,C,B}; each step goes to a city not visited yet (in the order of the cities), and the last one
 *     returns to the first city. Its cost is the distance. A state is a goal when the tour is closed. The
 *     heuristic is the weight of a minimum spanning tree of the cities not visited, the current one and the
 *     first one, which never overestimates the rest of the tour. Search it with A* or depth-first branch and
 *     bound.</li>
 *     <li><b>For local search</b> ({@link #tourProblem}): a state is a full tour, like {@code A,C,B,D}; its
 *     neighbours reverse a part of it (2-opt moves) and the score to minimise is its length.</li>
 * </ul>
 */
public final class TravellingSalesman {
    private final List<String> names;
    private final Map<String, Integer> indexes = new HashMap<String, Integer>();
    private final double[][] distance;

    /**
     * @param names names of the cities (the first one is where the tour starts)
     * @param x horizontal position of each city
     * @param y vertical position of each city
     */
    public TravellingSalesman(List<String> names, double[] x, double[] y) {
        if (names.size() < 3) throw new IllegalArgumentException("The problem needs at least 3 cities");
        this.names = new ArrayList<String>(names);
        int n = names.size();
        for (int i = 0; i < n; i++) indexes.put(names.get(i), i);
        distance = new double[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double dx = x[i] - x[j];
                double dy = y[i] - y[j];
                distance[i][j] = Math.sqrt(dx * dx + dy * dy);
            }
        }
    }

    public List<String> getCities() {
        return names;
    }

    private int index(String city) {
        Integer i = indexes.get(city);
        if (i == null) throw new IllegalArgumentException("Unknown city " + city);
        return i;
    }

    /** @return the straight-line distance between two cities */
    public double distance(String a, String b) {
        return distance[index(a)][index(b)];
    }

    private static List<String> split(String tour) {
        return Arrays.asList(tour.split(","));
    }

    private static String join(List<String> cities) {
        StringBuilder sb = new StringBuilder();
        for (String c : cities) {
            if (sb.length() > 0) sb.append(',');
            sb.append(c);
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- path formulation

    /** @return the partial tour with only the first city */
    public String getFirstCity() {
        return names.get(0);
    }

    /** @return the partial tours one step longer */
    public List<String> extensions(String partial) {
        List<String> tour = split(partial);
        List<String> result = new ArrayList<String>();
        if (isClosed(partial)) return result;
        if (tour.size() == names.size()) {
            result.add(partial + "," + names.get(0));
            return result;
        }
        for (String city : names) {
            if (!tour.contains(city)) result.add(partial + "," + city);
        }
        return result;
    }

    /** @return true if the partial tour visits every city and is back at the first one */
    public boolean isClosed(String partial) {
        return split(partial).size() == names.size() + 1;
    }

    /**
     * @return the weight of a minimum spanning tree of the cities not visited, the last city of the partial tour
     * and the first city (0 for a closed tour)
     */
    public double spanningTree(String partial) {
        List<String> tour = split(partial);
        if (tour.size() == names.size() + 1) return 0;
        List<Integer> nodes = new ArrayList<Integer>();
        for (int i = 0; i < names.size(); i++) {
            if (!tour.contains(names.get(i))) nodes.add(i);
        }
        int last = index(tour.get(tour.size() - 1));
        nodes.add(last);
        if (last != 0) nodes.add(0);
        // Prim's algorithm
        int n = nodes.size();
        double[] best = new double[n];
        boolean[] in = new boolean[n];
        Arrays.fill(best, Double.POSITIVE_INFINITY);
        best[0] = 0;
        double total = 0;
        for (int k = 0; k < n; k++) {
            int u = -1;
            for (int i = 0; i < n; i++) {
                if (!in[i] && (u < 0 || best[i] < best[u])) u = i;
            }
            in[u] = true;
            total += best[u];
            for (int i = 0; i < n; i++) {
                if (!in[i]) best[i] = Math.min(best[i], distance[nodes.get(u)][nodes.get(i)]);
            }
        }
        return total;
    }

    /** @return a goal test for the path formulation: the tour is closed */
    public <N extends Node<?, String, N>> Predicate<N> closedTour() {
        return new Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return isClosed(node.state());
            }
        };
    }

    /**
     * @param useHeuristic estimate with the minimum spanning tree (otherwise 0)
     * @return the path formulation: partial tours from the first city
     */
    public SearchProblem<Void, String, WeightedNode<Void, String, Double>> pathProblem(final boolean useHeuristic) {
        return ProblemBuilder.create()
                .initialState(getFirstCity())
                .defineProblemWithoutActions()
                .useTransitionFunction(new es.usc.citius.hipster.model.function.impl.StateTransitionFunction<String>() {
                    @Override
                    public Iterable<String> successorsOf(String state) {
                        return extensions(state);
                    }
                })
                .useCostFunction(t -> {
                    List<String> to = split(t.getState());
                    return distance(to.get(to.size() - 2), to.get(to.size() - 1));
                })
                .useHeuristicFunction(s -> useHeuristic ? spanningTree(s) : 0d)
                .build();
    }

    // ---------------------------------------------------------------- local search formulation

    /** @return the tour that visits the cities in their order */
    public String getInitialTour() {
        return join(names);
    }

    /** @return the length of a full tour, back to its first city */
    public double length(String tour) {
        List<String> t = split(tour);
        double total = 0;
        for (int i = 0; i < t.size(); i++) total += distance(t.get(i), t.get((i + 1) % t.size()));
        return total;
    }

    /** @return the tours where the part from position i to position j (1 &lt;= i &lt; j) is reversed, i first */
    public List<String> twoOptMoves(String tour) {
        List<String> t = split(tour);
        List<String> result = new ArrayList<String>();
        for (int i = 1; i < t.size() - 1; i++) {
            for (int j = i + 1; j < t.size(); j++) {
                List<String> next = new ArrayList<String>(t);
                java.util.Collections.reverse(next.subList(i, j + 1));
                result.add(join(next));
            }
        }
        return result;
    }

    /**
     * @param tour initial tour
     * @return the local search formulation: the score of a tour (its estimation) is its length, and moves cost 0
     */
    public SearchProblem<Void, String, WeightedNode<Void, String, Double>> tourProblem(String tour) {
        return ProblemBuilder.create()
                .initialState(tour)
                .defineProblemWithoutActions()
                .useTransitionFunction(new es.usc.citius.hipster.model.function.impl.StateTransitionFunction<String>() {
                    @Override
                    public Iterable<String> successorsOf(String state) {
                        return twoOptMoves(state);
                    }
                })
                .useCostFunction(t -> 0d)
                .useHeuristicFunction(this::length)
                .build();
    }
}
