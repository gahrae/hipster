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

import es.usc.citius.hipster.util.Function;

import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * A grid for multi-agent path finding, written as text, one row per line: {@code .} free, {@code #} wall, a
 * lowercase letter {@code a}-{@code h} the start of an agent and the same letter in upper case its goal. The
 * agents are numbered in the order of their letters. Cells are named {@code x,y} (column, row, from 0 at the
 * top left) and agents move up, down, left or right (see
 * {@link es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch} and
 * {@link es.usc.citius.hipster.algorithm.mapf.JointProblem}).
 * </p>
 */
public final class AgentGrid {
    private final List<String> rows;
    private final List<String> starts = new ArrayList<String>();
    private final List<String> goals = new ArrayList<String>();

    private AgentGrid(List<String> rows) {
        this.rows = rows;
    }

    /**
     * @throws IllegalArgumentException if an agent misses its start or goal, or a character is unknown
     */
    public static AgentGrid parse(String text) {
        List<String> rows = new ArrayList<String>();
        for (String row : text.split("\r?\n")) {
            if (!row.trim().isEmpty()) rows.add(row.trim());
        }
        AgentGrid g = new AgentGrid(rows);
        String[] s = new String[8];
        String[] t = new String[8];
        for (int y = 0; y < rows.size(); y++) {
            for (int x = 0; x < rows.get(y).length(); x++) {
                char ch = rows.get(y).charAt(x);
                if (ch >= 'a' && ch <= 'h') s[ch - 'a'] = setOnce(s[ch - 'a'], x + "," + y, ch);
                else if (ch >= 'A' && ch <= 'H') t[ch - 'A'] = setOnce(t[ch - 'A'], x + "," + y, ch);
                else if (ch != '.' && ch != '#') throw new IllegalArgumentException("Unknown character '" + ch + "' in row " + (y + 1));
            }
        }
        for (int i = 0; i < 8; i++) {
            char name = (char) ('a' + i);
            if (s[i] == null && t[i] == null) continue;
            if (s[i] == null) throw new IllegalArgumentException("Agent " + name + " has a goal but no start");
            if (t[i] == null) throw new IllegalArgumentException("Agent " + name + " has a start but no goal");
            if (g.starts.size() != i) throw new IllegalArgumentException("Name the agents a, b, c... without skipping letters");
            g.starts.add(s[i]);
            g.goals.add(t[i]);
        }
        if (g.starts.isEmpty()) throw new IllegalArgumentException("The grid has no agents (a for the start of an agent, A for its goal)");
        return g;
    }

    private static String setOnce(String current, String cell, char ch) {
        if (current != null) throw new IllegalArgumentException("'" + ch + "' appears more than once");
        return cell;
    }

    public List<String> getStarts() {
        return starts;
    }

    public List<String> getGoals() {
        return goals;
    }

    private boolean free(int x, int y) {
        return y >= 0 && y < rows.size() && x >= 0 && x < rows.get(y).length() && rows.get(y).charAt(x) != '#';
    }

    /** @return the free cells next to a cell: right, down, left, up */
    public List<String> moves(String cell) {
        int comma = cell.indexOf(',');
        int x = Integer.parseInt(cell.substring(0, comma));
        int y = Integer.parseInt(cell.substring(comma + 1));
        List<String> result = new ArrayList<String>();
        int[][] d = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int[] m : d) {
            if (free(x + m[0], y + m[1])) result.add((x + m[0]) + "," + (y + m[1]));
        }
        return result;
    }

    /** @return {@link #moves} as a function */
    public Function<String, Iterable<String>> moveFunction() {
        return new Function<String, Iterable<String>>() {
            @Override
            public Iterable<String> apply(String cell) {
                return moves(cell);
            }
        };
    }
}
