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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Graph search problem sent by the designer page, with the algorithm to run.
 *
 * <p>The page sends it as plain text, one item per line, with the fields separated by spaces
 * (vertex names never contain spaces):</p>
 * <pre>
 * graph directed|undirected
 * edge FROM TO WEIGHT        (in the order they were defined)
 * start STATE
 * goal STATE
 * h STATE VALUE              (heuristic table; missing states estimate 0)
 * pos STATE X Y              (positions, for the heuristic between two states of D* Lite)
 * hscale FACTOR              (D* Lite: estimate = FACTOR * straight-line distance)
 * algorithm ID
 * param NAME VALUE
 * limit STEPS
 * </pre>
 */
final class GraphProblemSpec {

    static final class Edge {
        final String from;
        final String to;
        final double weight;
        /** Second cost, for multiobjective search ("objectives" line). */
        final double weight2;

        Edge(String from, String to, double weight) {
            this(from, to, weight, 0);
        }

        Edge(String from, String to, double weight, double weight2) {
            this.from = from;
            this.to = to;
            this.weight = weight;
            this.weight2 = weight2;
        }
    }

    boolean directed;
    final List<Edge> edges = new ArrayList<Edge>();
    String start;
    String goal;
    final Map<String, Double> heuristic = new HashMap<String, Double>();
    final Map<String, double[]> positions = new HashMap<String, double[]>();
    double heuristicScale = 0;
    String algorithm;
    final Map<String, String> params = new LinkedHashMap<String, String>();
    int limit = 200000;
    /** Size of the sliding puzzle (3 for the 8-puzzle), or 0 for a graph. States are boards like "123/4_6/758". */
    int puzzle = 0;
    /** Multiobjective search: the edges have two costs ("edge A B cost1 cost2"). */
    boolean multiobjective;
    /** Number of queens of an N-Queens problem (searched with local search), or 0. */
    int queens = 0;
    /** Seed of the random numbers of the stochastic local searches and the random restarts. */
    long seed = 1;
    /** Heuristic of a puzzle: none, misplaced or manhattan. */
    String heuristicName = "none";
    /** Kind of a problem written as text (machine, planning, sokoban, sudoku, tsp, alignment, mapf), or null. */
    String problem;
    /** Text of the problem: the lines that start with "|", without it. */
    final StringBuilder text = new StringBuilder();
    /** Options of a problem written as text. */
    final Map<String, String> options = new LinkedHashMap<String, String>();

    static GraphProblemSpec parse(String text) {
        GraphProblemSpec spec = new GraphProblemSpec();
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("|")) {
                // A line of the problem's text, kept as it is (Sokoban levels start with spaces)
                spec.text.append(lines[i].substring(1)).append('\n');
                continue;
            }
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            String[] f = line.split("\\s+");
            String key = f[0];
            try {
                if (key.equals("graph")) {
                    expect(f, 2);
                    spec.directed = f[1].equals("directed");
                } else if (key.equals("edge")) {
                    if (f.length == 5) {
                        spec.edges.add(new Edge(f[1], f[2], Double.parseDouble(f[3]), Double.parseDouble(f[4])));
                    } else {
                        expect(f, 4);
                        spec.edges.add(new Edge(f[1], f[2], Double.parseDouble(f[3])));
                    }
                } else if (key.equals("objectives")) {
                    expect(f, 2);
                    spec.multiobjective = f[1].equals("2");
                } else if (key.equals("start")) {
                    expect(f, 2);
                    spec.start = f[1];
                } else if (key.equals("goal")) {
                    expect(f, 2);
                    spec.goal = f[1];
                } else if (key.equals("h")) {
                    expect(f, 3);
                    spec.heuristic.put(f[1], Double.parseDouble(f[2]));
                } else if (key.equals("pos")) {
                    expect(f, 4);
                    spec.positions.put(f[1], new double[]{Double.parseDouble(f[2]), Double.parseDouble(f[3])});
                } else if (key.equals("hscale")) {
                    expect(f, 2);
                    spec.heuristicScale = Double.parseDouble(f[1]);
                } else if (key.equals("algorithm")) {
                    expect(f, 2);
                    spec.algorithm = f[1];
                } else if (key.equals("param")) {
                    expect(f, 3);
                    spec.params.put(f[1], f[2]);
                } else if (key.equals("puzzle")) {
                    expect(f, 2);
                    spec.puzzle = Integer.parseInt(f[1]);
                } else if (key.equals("queens")) {
                    expect(f, 2);
                    spec.queens = Integer.parseInt(f[1]);
                } else if (key.equals("seed")) {
                    expect(f, 2);
                    spec.seed = Long.parseLong(f[1]);
                } else if (key.equals("heuristic")) {
                    expect(f, 2);
                    spec.heuristicName = f[1];
                } else if (key.equals("problem")) {
                    expect(f, 2);
                    spec.problem = f[1];
                } else if (key.equals("option")) {
                    expect(f, 3);
                    spec.options.put(f[1], f[2]);
                } else if (key.equals("limit")) {
                    expect(f, 2);
                    spec.limit = Integer.parseInt(f[1]);
                } else {
                    throw new IllegalArgumentException("unknown item '" + key + "'");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": invalid number in '" + line + "'");
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": " + e.getMessage());
            }
        }
        if (spec.problem != null) {
            if (spec.algorithm == null) throw new IllegalArgumentException("No algorithm");
            return spec;
        }
        if (spec.start == null) throw new IllegalArgumentException("No start state");
        if (spec.goal == null && spec.queens == 0) throw new IllegalArgumentException("No goal state");
        if (spec.algorithm == null) throw new IllegalArgumentException("No algorithm");
        return spec;
    }

    private static void expect(String[] fields, int count) {
        if (fields.length != count) {
            throw new IllegalArgumentException("'" + fields[0] + "' needs " + (count - 1) + " values");
        }
    }

    double doubleParam(String name, double defaultValue) {
        String value = params.get(name);
        return value == null ? defaultValue : Double.parseDouble(value);
    }

    int intParam(String name, int defaultValue) {
        String value = params.get(name);
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    double doubleParamOption(String name, double defaultValue) {
        String value = options.get(name);
        try {
            return value == null ? defaultValue : Double.parseDouble(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid number '" + value + "' for " + name);
        }
    }

    String option(String name, String defaultValue) {
        String value = options.get(name);
        return value == null ? defaultValue : value;
    }

    boolean booleanParam(String name, boolean defaultValue) {
        String value = params.get(name);
        return value == null ? defaultValue : value.equals("true");
    }
}
