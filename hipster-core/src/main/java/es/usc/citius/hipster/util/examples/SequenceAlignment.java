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

import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;

import java.util.ArrayList;
import java.util.List;

/**
 * <p>
 * Global alignment of two sequences (DNA, proteins, text) as a shortest path. A state {@code i,j} means that
 * the first i characters of the first sequence are aligned with the first j of the second. From it, the
 * next characters can be aligned with each other (cost 0 if they are equal, {@code mismatch} if not), or a
 * character of one sequence can be aligned with a gap in the other (cost {@code gap}). The goal is
 * {@code n,m}: the cheapest path is the optimal alignment (the edit distance with these costs).
 * </p>
 *
 * <p>
 * The heuristic {@code gap * |(n - i) - (m - j)|} counts the gaps needed to make the rest of the sequences
 * the same length, so it never overestimates. A* with it explores a band around the diagonal instead of the
 * whole dynamic programming matrix, which is how exact aligners like A*PA work, with stronger heuristics.
 * </p>
 */
public final class SequenceAlignment {
    private final String a;
    private final String b;
    private final double mismatch;
    private final double gap;

    /**
     * @param a first sequence
     * @param b second sequence
     * @param mismatch cost of aligning two different characters
     * @param gap cost of aligning a character with a gap
     */
    public SequenceAlignment(String a, String b, double mismatch, double gap) {
        if (mismatch < 0 || gap < 0) throw new IllegalArgumentException("Costs can't be negative");
        this.a = a;
        this.b = b;
        this.mismatch = mismatch;
        this.gap = gap;
    }

    public String getStart() {
        return "0,0";
    }

    /** @return the goal state, {@code n,m} */
    public String getGoal() {
        return a.length() + "," + b.length();
    }

    private static int[] parse(String state) {
        int comma = state.indexOf(',');
        return new int[]{Integer.parseInt(state.substring(0, comma)), Integer.parseInt(state.substring(comma + 1))};
    }

    /**
     * @return the steps from a state: align the next characters (action like {@code A/G}), or a character of the
     * first sequence with a gap ({@code A/-}), or of the second ({@code -/G})
     */
    public List<Transition<String, String>> transitionsFrom(String state) {
        int[] p = parse(state);
        int i = p[0];
        int j = p[1];
        List<Transition<String, String>> result = new ArrayList<Transition<String, String>>();
        if (i < a.length() && j < b.length()) {
            result.add(Transition.create(state, a.charAt(i) + "/" + b.charAt(j), (i + 1) + "," + (j + 1)));
        }
        if (i < a.length()) result.add(Transition.create(state, a.charAt(i) + "/-", (i + 1) + "," + j));
        if (j < b.length()) result.add(Transition.create(state, "-/" + b.charAt(j), i + "," + (j + 1)));
        return result;
    }

    /** @return the cost of a step, from its action */
    public double cost(String action) {
        if (action.indexOf('-') >= 0) return gap;
        return action.charAt(0) == action.charAt(2) ? 0 : mismatch;
    }

    /** @return the gaps needed to finish: {@code gap * |(n - i) - (m - j)|} */
    public double estimate(String state) {
        int[] p = parse(state);
        return gap * Math.abs((a.length() - p[0]) - (b.length() - p[1]));
    }

    /**
     * @return the two aligned sequences (with {@code -} for the gaps) of the actions of a path
     */
    public static String[] alignment(List<String> actions) {
        StringBuilder x = new StringBuilder();
        StringBuilder y = new StringBuilder();
        for (String action : actions) {
            x.append(action.charAt(0));
            y.append(action.charAt(2));
        }
        return new String[]{x.toString(), y.toString()};
    }

    /** @param useHeuristic estimate with the gaps needed (otherwise 0) */
    public SearchProblem<String, String, WeightedNode<String, String, Double>> searchProblem(final boolean useHeuristic) {
        return ProblemBuilder.create()
                .initialState(getStart())
                .defineProblemWithExplicitActions()
                .useTransitionFunction(this::transitionsFrom)
                .useCostFunction(t -> cost(t.getAction()))
                .useHeuristicFunction(s -> useHeuristic ? estimate(s) : 0d)
                .build();
    }
}
