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
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * <p>
 * Sokoban: the player walks on a grid and pushes boxes (one at a time, never pulls them) until every box is
 * on a goal square. Levels are written in the usual text format, one row per line: {@code #} wall, space (or
 * {@code -} or {@code _}) floor, {@code @} player, {@code +} player on a goal, {@code $} box, {@code *} box on a
 * goal, {@code .} goal.
 * </p>
 *
 * <p>
 * A state is the cell of the player and the cells of the boxes (cells are numbered row by row from 0),
 * written {@code player;box,box,...} with the boxes in increasing order. Each move (up, down, left, right)
 * costs 1; the actions are named {@code u d l r} for walks and {@code U D L R} for pushes. The heuristic is
 * the sum of the Manhattan distances of the boxes to their closest goal (never more than the pushes left).
 * Optionally, states where a box that isn't on a goal is stuck in a corner (a dead end: it can never be
 * moved again) are not generated.
 * </p>
 */
public final class Sokoban {
    private final int width;
    private final int height;
    private final boolean[] walls;
    private final boolean[] goals;
    private final String start;

    private Sokoban(int width, int height, boolean[] walls, boolean[] goals, String start) {
        this.width = width;
        this.height = height;
        this.walls = walls;
        this.goals = goals;
        this.start = start;
    }

    /**
     * Reads a level.
     *
     * @throws IllegalArgumentException if the level doesn't have one player, or it has a different number of
     *                                  boxes and goals
     */
    public static Sokoban parse(String level) {
        List<String> rows = new ArrayList<String>();
        for (String row : level.split("\r?\n")) {
            if (!row.trim().isEmpty()) rows.add(row);
        }
        int width = 0;
        for (String row : rows) width = Math.max(width, row.length());
        int height = rows.size();
        boolean[] walls = new boolean[width * height];
        boolean[] goals = new boolean[width * height];
        int player = -1;
        List<Integer> boxes = new ArrayList<Integer>();
        int goalCount = 0;
        for (int y = 0; y < height; y++) {
            String row = rows.get(y);
            for (int x = 0; x < width; x++) {
                char ch = x < row.length() ? row.charAt(x) : ' ';
                int cell = y * width + x;
                switch (ch) {
                    case '#': walls[cell] = true; break;
                    case '@': player = setPlayer(player, cell); break;
                    case '+': player = setPlayer(player, cell); goals[cell] = true; break;
                    case '$': boxes.add(cell); break;
                    case '*': boxes.add(cell); goals[cell] = true; break;
                    case '.': goals[cell] = true; break;
                    case ' ': case '-': case '_': break;
                    default: throw new IllegalArgumentException("Unknown character '" + ch + "' in row " + (y + 1));
                }
                if (goals[cell]) goalCount++;
            }
        }
        if (player < 0) throw new IllegalArgumentException("The level has no player (@)");
        if (boxes.isEmpty()) throw new IllegalArgumentException("The level has no boxes ($)");
        if (boxes.size() != goalCount) {
            throw new IllegalArgumentException("The level has " + boxes.size() + " boxes and " + goalCount + " goals");
        }
        int[] b = new int[boxes.size()];
        for (int i = 0; i < b.length; i++) b[i] = boxes.get(i);
        return new Sokoban(width, height, walls, goals, format(player, b));
    }

    private static int setPlayer(int player, int cell) {
        if (player >= 0) throw new IllegalArgumentException("The level has more than one player");
        return cell;
    }

    static String format(int player, int[] boxes) {
        int[] sorted = boxes.clone();
        Arrays.sort(sorted);
        StringBuilder sb = new StringBuilder().append(player).append(';');
        for (int i = 0; i < sorted.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(sorted[i]);
        }
        return sb.toString();
    }

    static int player(String state) {
        return Integer.parseInt(state.substring(0, state.indexOf(';')));
    }

    static int[] boxes(String state) {
        String[] parts = state.substring(state.indexOf(';') + 1).split(",");
        int[] b = new int[parts.length];
        for (int i = 0; i < parts.length; i++) b[i] = Integer.parseInt(parts[i]);
        return b;
    }

    public String getInitialState() {
        return start;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    private boolean wall(int x, int y) {
        return x < 0 || y < 0 || x >= width || y >= height || walls[y * width + x];
    }

    private static final int[][] DIRECTIONS = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
    private static final String NAMES = "udlr";

    /**
     * @param pruneDeadlocks skip the states with a box stuck in a corner outside a goal
     * @return the moves of the player from a state (up, down, left, right), with the states they lead to
     */
    public List<Transition<String, String>> transitionsFrom(String state, boolean pruneDeadlocks) {
        int player = player(state);
        int[] boxes = boxes(state);
        int px = player % width;
        int py = player / width;
        List<Transition<String, String>> result = new ArrayList<Transition<String, String>>();
        for (int d = 0; d < 4; d++) {
            int nx = px + DIRECTIONS[d][0];
            int ny = py + DIRECTIONS[d][1];
            if (wall(nx, ny)) continue;
            int next = ny * width + nx;
            int box = Arrays.binarySearch(boxes, next);
            if (box < 0) {
                result.add(Transition.create(state, String.valueOf(NAMES.charAt(d)), format(next, boxes)));
                continue;
            }
            int bx = nx + DIRECTIONS[d][0];
            int by = ny + DIRECTIONS[d][1];
            int behind = by * width + bx;
            if (wall(bx, by) || Arrays.binarySearch(boxes, behind) >= 0) continue;
            int[] moved = boxes.clone();
            moved[box] = behind;
            if (pruneDeadlocks && cornered(bx, by)) continue;
            result.add(Transition.create(state, String.valueOf(Character.toUpperCase(NAMES.charAt(d))), format(next, moved)));
        }
        return result;
    }

    /** A box outside a goal with walls on two sides that touch can never be moved again. */
    private boolean cornered(int x, int y) {
        if (goals[y * width + x]) return false;
        boolean vertical = wall(x, y - 1) || wall(x, y + 1);
        boolean horizontal = wall(x - 1, y) || wall(x + 1, y);
        return vertical && horizontal;
    }

    /** @return true if every box is on a goal */
    public boolean isGoal(String state) {
        for (int b : boxes(state)) {
            if (!goals[b]) return false;
        }
        return true;
    }

    /** @return the sum of the Manhattan distances of the boxes to their closest goal */
    public double estimate(String state) {
        double total = 0;
        for (int b : boxes(state)) {
            int best = Integer.MAX_VALUE;
            for (int g = 0; g < goals.length; g++) {
                if (!goals[g]) continue;
                best = Math.min(best, Math.abs(g % width - b % width) + Math.abs(g / width - b / width));
            }
            total += best;
        }
        return total;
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
     * @param useHeuristic whether to estimate with the distances of the boxes (otherwise 0)
     * @param pruneDeadlocks skip the states with a box stuck in a corner
     */
    public SearchProblem<String, String, WeightedNode<String, String, Double>> searchProblem(final boolean useHeuristic,
                                                                                            final boolean pruneDeadlocks) {
        return ProblemBuilder.create()
                .initialState(start)
                .defineProblemWithExplicitActions()
                .useTransitionFunction((String s) -> transitionsFrom(s, pruneDeadlocks))
                .useCostFunction(t -> 1d)
                .useHeuristicFunction(s -> useHeuristic ? estimate(s) : 0d)
                .build();
    }
}
