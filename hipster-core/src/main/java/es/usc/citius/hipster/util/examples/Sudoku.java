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
import java.util.List;

/**
 * <p>
 * Sudoku as a constraint satisfaction problem solved by search: a state is a partly filled board, and each
 * step fills one empty cell with a value that doesn't repeat in its row, column or box. The goal is a full
 * board. Depth-first search over these states is backtracking.
 * </p>
 *
 * <p>
 * Boards are 4 x 4 (boxes of 2 x 2) or 9 x 9 (boxes of 3 x 3), written row by row with digits and {@code .}
 * for the empty cells, rows separated by {@code /} or new lines. A state is the board as a single string of
 * cells, like {@code 1.3...........}.
 * </p>
 *
 * <p>
 * Two options change the search, as in CSP solvers: with <b>MRV</b> (minimum remaining values) the cell
 * filled is the one with the fewest values left (the first such cell), instead of the first empty cell; with
 * <b>forward checking</b>, a value is not tried when it leaves some empty cell without values. The heuristic
 * is the number of empty cells, which is exactly the number of steps left on any path to a solution.
 * </p>
 */
public final class Sudoku {
    private final int size;
    private final int box;
    private final String start;

    private Sudoku(int size, String start) {
        this.size = size;
        this.box = size == 4 ? 2 : 3;
        this.start = start;
    }

    /**
     * Reads a board of 4 or 9 rows.
     *
     * @throws IllegalArgumentException if the board isn't 4 x 4 or 9 x 9, has invalid characters, or repeats a
     *                                  value in a row, column or box
     */
    public static Sudoku parse(String board) {
        List<String> rows = new ArrayList<String>();
        for (String row : board.trim().split("[/\r\n]+")) {
            if (!row.trim().isEmpty()) rows.add(row.trim());
        }
        int size = rows.size();
        if (size != 4 && size != 9) throw new IllegalArgumentException("A board has 4 or 9 rows, not " + size);
        StringBuilder cells = new StringBuilder();
        for (int r = 0; r < size; r++) {
            String row = rows.get(r);
            if (row.length() != size) {
                throw new IllegalArgumentException("Row " + (r + 1) + " has " + row.length() + " cells instead of " + size);
            }
            for (char ch : row.toCharArray()) {
                if (ch != '.' && (ch < '1' || ch > '0' + size)) {
                    throw new IllegalArgumentException("Row " + (r + 1) + ": use 1 to " + size + " and . for empty cells");
                }
            }
            cells.append(row);
        }
        Sudoku s = new Sudoku(size, cells.toString());
        String conflict = s.conflict(s.start);
        if (conflict != null) throw new IllegalArgumentException(conflict);
        return s;
    }

    public String getInitialState() {
        return start;
    }

    public int getSize() {
        return size;
    }

    /** @return a description of a value repeated in a row, column or box, or null */
    public String conflict(String state) {
        for (int i = 0; i < size * size; i++) {
            char v = state.charAt(i);
            if (v == '.') continue;
            for (int j = i + 1; j < size * size; j++) {
                if (state.charAt(j) == v && sees(i, j)) {
                    return "The value " + v + " is repeated (row " + (i / size + 1) + ", column " + (i % size + 1)
                            + " and row " + (j / size + 1) + ", column " + (j % size + 1) + ")";
                }
            }
        }
        return null;
    }

    private boolean sees(int i, int j) {
        int ri = i / size, ci = i % size, rj = j / size, cj = j % size;
        return ri == rj || ci == cj || (ri / box == rj / box && ci / box == cj / box);
    }

    /** @return the values that can go in an empty cell, in increasing order */
    List<Character> candidates(String state, int cell) {
        boolean[] used = new boolean[size + 1];
        for (int j = 0; j < size * size; j++) {
            char v = state.charAt(j);
            if (v != '.' && j != cell && sees(cell, j)) used[v - '0'] = true;
        }
        List<Character> result = new ArrayList<Character>();
        for (int v = 1; v <= size; v++) {
            if (!used[v]) result.add((char) ('0' + v));
        }
        return result;
    }

    /**
     * @param mrv fill the cell with the fewest values left (otherwise the first empty cell)
     * @param forwardChecking skip values that leave an empty cell without values
     * @return the boards with one more cell filled
     */
    public List<String> successors(String state, boolean mrv, boolean forwardChecking) {
        int cell = -1;
        int fewest = Integer.MAX_VALUE;
        for (int i = 0; i < size * size; i++) {
            if (state.charAt(i) != '.') continue;
            if (!mrv) {
                cell = i;
                break;
            }
            int n = candidates(state, i).size();
            if (n < fewest) {
                fewest = n;
                cell = i;
            }
        }
        List<String> result = new ArrayList<String>();
        if (cell < 0) return result;
        for (char v : candidates(state, cell)) {
            String next = state.substring(0, cell) + v + state.substring(cell + 1);
            if (forwardChecking && hasEmptyCellWithoutValues(next)) continue;
            result.add(next);
        }
        return result;
    }

    private boolean hasEmptyCellWithoutValues(String state) {
        for (int i = 0; i < size * size; i++) {
            if (state.charAt(i) == '.' && candidates(state, i).isEmpty()) return true;
        }
        return false;
    }

    /** @return true if the board is full (the values placed never conflict) */
    public boolean isGoal(String state) {
        return state.indexOf('.') < 0;
    }

    /** @return the number of empty cells */
    public double estimate(String state) {
        int n = 0;
        for (int i = 0; i < state.length(); i++) if (state.charAt(i) == '.') n++;
        return n;
    }

    /** @return a goal test for {@link es.usc.citius.hipster.algorithm.Algorithm#search(Predicate)} */
    public <N extends Node<?, String, N>> Predicate<N> goalTest() {
        return new Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return isGoal(node.state());
            }
        };
    }

    /**
     * Each step costs 1.
     *
     * @param useHeuristic estimate with the number of empty cells (otherwise 0)
     */
    public SearchProblem<Void, String, WeightedNode<Void, String, Double>> searchProblem(final boolean useHeuristic,
                                                                                        final boolean mrv,
                                                                                        final boolean forwardChecking) {
        return ProblemBuilder.create()
                .initialState(start)
                .defineProblemWithoutActions()
                .useTransitionFunction(new es.usc.citius.hipster.model.function.impl.StateTransitionFunction<String>() {
                    @Override
                    public Iterable<String> successorsOf(String state) {
                        return successors(state, mrv, forwardChecking);
                    }
                })
                .useCostFunction(t -> 1d)
                .useHeuristicFunction(s -> useHeuristic ? estimate(s) : 0d)
                .build();
    }
}
