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
import java.util.List;

/**
 * Boards of the sliding puzzle, as text: rows separated by '/', one character per cell ('1' to
 * '9', then 'A' to 'F', and '_' for the blank), for example "123/4_6/758". The generated Java code
 * has the same methods, so both find the same moves in the same order.
 */
final class PuzzleBoards {

    private static final int[][] DIRECTIONS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    private PuzzleBoards() {
    }

    /**
     * Boards reached in one move: the blank moves up, down, left or right (the tile there slides
     * into the blank).
     */
    static List<String> moves(String board) {
        int n = board.indexOf('/');
        char[] cells = board.replace("/", "").toCharArray();
        int blank = new String(cells).indexOf('_');
        int row = blank / n;
        int col = blank % n;
        List<String> result = new ArrayList<String>();
        for (int[] d : DIRECTIONS) {
            int r = row + d[0];
            int c = col + d[1];
            if (r < 0 || c < 0 || r >= n || c >= n) continue;
            char[] next = cells.clone();
            next[blank] = next[r * n + c];
            next[r * n + c] = '_';
            result.add(format(next, n));
        }
        return result;
    }

    private static String format(char[] cells, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cells.length; i++) {
            if (i > 0 && i % n == 0) sb.append('/');
            sb.append(cells[i]);
        }
        return sb.toString();
    }

    /**
     * Estimated number of moves between two boards: the tiles out of place ("misplaced"), the sum of
     * the distances of the tiles to their place ("manhattan"), or 0 ("none"). The blank isn't counted,
     * so neither estimate is ever more than the real number of moves.
     */
    static double distance(String a, String b, String heuristic) {
        if (heuristic.equals("none")) return 0;
        String x = a.replace("/", "");
        String y = b.replace("/", "");
        int n = a.indexOf('/');
        double d = 0;
        for (int i = 0; i < x.length(); i++) {
            char tile = x.charAt(i);
            if (tile == '_') continue;
            int j = y.indexOf(tile);
            if (heuristic.equals("misplaced")) {
                if (i != j) d++;
            } else {
                d += Math.abs(i / n - j / n) + Math.abs(i % n - j % n);
            }
        }
        return d;
    }
}
