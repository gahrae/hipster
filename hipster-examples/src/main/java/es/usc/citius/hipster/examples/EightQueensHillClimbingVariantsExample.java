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

package es.usc.citius.hipster.examples;

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing;
import es.usc.citius.hipster.examples.problem.NQueens;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;

import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

/**
 * Example that solves the 8-Queens problem with three variants of hill climbing
 * (stochastic, first-choice and random-restart) and with tabu search. The score of a state is the number of
 * attacked queens, so a solution has score 0.
 *
 * Stochastic and first-choice hill climbing often get stuck in a local minimum (a board
 * where no single move reduces the number of attacked queens). Random-restart hill climbing
 * starts again from a new random board when that happens, and almost always finds a solution.
 * Tabu search escapes local minima by moving to the best board not visited recently, even
 * if it is worse.
 */
public class EightQueensHillClimbingVariantsExample {

    /**
     * Creates the N-Queens problem: a move changes the column of one queen, the cost of a
     * move is 0 and the heuristic is the number of attacked queens.
     */
    public static SearchProblem<Void, NQueens, WeightedNode<Void, NQueens, Double>> problem(NQueens initial) {
        final int size = initial.getQueens().length;
        return ProblemBuilder.create()
                .initialState(initial)
                .defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<NQueens>() {
                    @Override
                    public Iterable<NQueens> successorsOf(NQueens state) {
                        // Ordered set so that the order of the successors is deterministic
                        Set<NQueens> states = new LinkedHashSet<NQueens>();
                        for (int i = 0; i < size; i++) {
                            for (int j = 0; j < size; j++) {
                                if (state.getQueens()[i] != j) {
                                    int[] queens = Arrays.copyOf(state.getQueens(), size);
                                    queens[i] = j;
                                    states.add(new NQueens(queens));
                                }
                            }
                        }
                        return states;
                    }
                })
                .useCostFunction(new CostFunction<Void, NQueens, Double>() {
                    @Override
                    public Double evaluate(Transition<Void, NQueens> transition) {
                        return 0d;
                    }
                })
                .useHeuristicFunction(new HeuristicFunction<NQueens, Double>() {
                    @Override
                    public Double estimate(NQueens state) {
                        return (double) state.attackedQueens();
                    }
                }).build();
    }

    /**
     * @return a board with one queen per row in a random column.
     */
    public static NQueens randomBoard(int size, Random random) {
        int[] queens = new int[size];
        for (int i = 0; i < size; i++) {
            queens[i] = random.nextInt(size);
        }
        return new NQueens(queens);
    }

    /**
     * Runs an iterator until it ends and returns the last node (the local optimum).
     */
    public static WeightedNode<Void, NQueens, Double> lastNode(Iterator<WeightedNode<Void, NQueens, Double>> it) {
        WeightedNode<Void, NQueens, Double> node = null;
        while (it.hasNext()) {
            node = it.next();
        }
        return node;
    }

    /**
     * Solves the problem with random-restart hill climbing.
     */
    public static WeightedNode<Void, NQueens, Double> solveWithRandomRestarts(final int size, final Random random,
                                                                              int maxRestarts) {
        return Hipster.createRandomRestartHillClimbing(
                new RandomRestartHillClimbing.ProblemGenerator<Void, NQueens, WeightedNode<Void, NQueens, Double>>() {
                    @Override
                    public SearchProblem<Void, NQueens, WeightedNode<Void, NQueens, Double>> generate() {
                        return problem(randomBoard(size, random));
                    }
                }, maxRestarts).search(new Predicate<WeightedNode<Void, NQueens, Double>>() {
                    @Override
                    public boolean apply(WeightedNode<Void, NQueens, Double> node) {
                        return node.getScore() == 0d;
                    }
                }).getGoalNode();
    }

    /**
     * Solves the problem with tabu search, stopping at the first solution found.
     */
    public static WeightedNode<Void, NQueens, Double> solveWithTabuSearch(NQueens initial, int tenure, int maxIterations) {
        return Hipster.createTabuSearch(problem(initial), tenure, maxIterations)
                .search(new Predicate<WeightedNode<Void, NQueens, Double>>() {
                    @Override
                    public boolean apply(WeightedNode<Void, NQueens, Double> node) {
                        return node.getScore() == 0d;
                    }
                }).getGoalNode();
    }

    public static void main(String[] args) {
        final int size = 8;
        Random random = new Random();
        NQueens initial = randomBoard(size, random);
        System.out.println("Random initial board (" + initial.attackedQueens() + " attacked queens):");
        System.out.println(initial);

        WeightedNode<Void, NQueens, Double> stochastic =
                lastNode(Hipster.createStochasticHillClimbing(problem(initial), random).iterator());
        System.out.println("Stochastic hill climbing stopped with " + stochastic.state().attackedQueens()
                + " attacked queens:" + stochastic.state());

        WeightedNode<Void, NQueens, Double> firstChoice =
                lastNode(Hipster.createFirstChoiceHillClimbing(problem(initial), random).iterator());
        System.out.println("First-choice hill climbing stopped with " + firstChoice.state().attackedQueens()
                + " attacked queens:" + firstChoice.state());

        WeightedNode<Void, NQueens, Double> restart = solveWithRandomRestarts(size, random, 100);
        System.out.println("Random-restart hill climbing stopped with " + restart.state().attackedQueens()
                + " attacked queens:" + restart.state());

        WeightedNode<Void, NQueens, Double> tabu = solveWithTabuSearch(initial, 10, 1000);
        System.out.println("Tabu search stopped with " + tabu.state().attackedQueens()
                + " attacked queens:" + tabu.state());
    }
}
