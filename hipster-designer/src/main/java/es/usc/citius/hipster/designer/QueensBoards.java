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
import java.util.Random;

/**
 * Boards of the N-Queens problem, as text: the column of the queen of each row, separated by
 * commas ("1,3,0,2" for 4 queens). The generated Java code has the same methods, so both find the
 * same successors in the same order.
 */
final class QueensBoards {

    private QueensBoards() {
    }

    static int[] parse(String board) {
        String[] parts = board.split(",");
        int[] queens = new int[parts.length];
        for (int i = 0; i < parts.length; i++) queens[i] = Integer.parseInt(parts[i].trim());
        return queens;
    }

    static String format(int[] queens) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < queens.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(queens[i]);
        }
        return sb.toString();
    }

    /** Boards where one queen moved to another column of its row, row by row, column by column. */
    static List<String> moves(String board) {
        int[] queens = parse(board);
        List<String> result = new ArrayList<String>();
        for (int row = 0; row < queens.length; row++) {
            for (int col = 0; col < queens.length; col++) {
                if (col == queens[row]) continue;
                int[] next = queens.clone();
                next[row] = col;
                result.add(format(next));
            }
        }
        return result;
    }

    /** Pairs of queens that attack each other (same column or diagonal): 0 for a solution. */
    static double conflicts(String board) {
        int[] queens = parse(board);
        int pairs = 0;
        for (int i = 0; i < queens.length; i++) {
            for (int j = i + 1; j < queens.length; j++) {
                if (queens[i] == queens[j] || Math.abs(queens[i] - queens[j]) == j - i) pairs++;
            }
        }
        return pairs;
    }

    static String random(int size, Random random) {
        int[] queens = new int[size];
        for (int i = 0; i < size; i++) queens[i] = random.nextInt(size);
        return format(queens);
    }
}
