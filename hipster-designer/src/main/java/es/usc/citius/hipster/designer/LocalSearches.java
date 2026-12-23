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

import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.localsearch.AnnealingSearch;
import es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.function.NodeExpander;
import es.usc.citius.hipster.model.function.impl.StateTransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Local search on the N-Queens problem: the states are boards, a move puts one queen in another
 * column of its row, and the score to minimize (the estimation of the nodes, with a cost of 0) is
 * the number of pairs of queens that attack each other.
 */
final class LocalSearches {

    private LocalSearches() {
    }

    static SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem(String start) {
        return ProblemBuilder.create()
                .initialState(start)
                .defineProblemWithoutActions()
                .useTransitionFunction(new StateTransitionFunction<String>() {
                    @Override
                    public Iterable<String> successorsOf(String board) {
                        return QueensBoards.moves(board);
                    }
                })
                .useCostFunction(transition -> 0d)
                .useHeuristicFunction(board -> QueensBoards.conflicts(board))
                .build();
    }

    /** The problem of a local search on boards written as strings, and its random boards (for the random restarts). */
    interface Boards {
        SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem(String start);

        String random(Random random);
    }

    static Iterator<? extends Node<?, String, ?>> iterator(GraphProblemSpec spec) {
        final int size = spec.queens;
        return iterator(spec, spec.start, new Boards() {
            @Override
            public SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem(String start) {
                return LocalSearches.problem(start);
            }

            @Override
            public String random(Random random) {
                return QueensBoards.random(size, random);
            }
        });
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Iterator<? extends Node<?, String, ?>> iterator(GraphProblemSpec spec, final String start, final Boards boards) {
        String id = spec.algorithm;
        final Random random = new JdkRandom(spec.seed);
        SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem = boards.problem(start);
        if (id.equals("hillclimbing")) return Hipster.createHillClimbing(problem, false).iterator();
        if (id.equals("enforcedhc")) return Hipster.createHillClimbing(problem, true).iterator();
        if (id.equals("stochastichc")) return Hipster.createStochasticHillClimbing(problem, random).iterator();
        if (id.equals("firstchoicehc")) return Hipster.createFirstChoiceHillClimbing(problem, random).iterator();
        if (id.equals("randomrestart")) {
            RandomRestartHillClimbing.ProblemGenerator<Void, String, WeightedNode<Void, String, Double>> generator =
                    new RandomRestartHillClimbing.ProblemGenerator<Void, String, WeightedNode<Void, String, Double>>() {
                        private boolean first = true;

                        @Override
                        public SearchProblem<Void, String, WeightedNode<Void, String, Double>> generate() {
                            // The first climb starts from the start board, the others from random boards
                            String board = first ? start : boards.random(random);
                            first = false;
                            return boards.problem(board);
                        }
                    };
            return Hipster.createRandomRestartHillClimbing(generator, spec.intParam("restarts", 20)).iterator();
        }
        if (id.equals("tabu")) {
            return Hipster.createTabuSearch(problem, spec.intParam("tenure", 10), spec.intParam("maxIterations", 200))
                    .iterator();
        }
        if (id.equals("annealing")) {
            AnnealingSearch.AcceptanceProbability acceptance = new AnnealingSearch.AcceptanceProbability() {
                @Override
                public Double compute(Double oldScore, Double newScore, Double temp) {
                    // Decided here with the seeded generator: 1 always passes the check of the
                    // algorithm (> Math.random()) and 0 never does
                    double p = newScore < oldScore ? 1 : Math.exp((oldScore - newScore) / temp);
                    return random.nextDouble() < p ? 1d : 0d;
                }
            };
            AnnealingSearch.SuccessorFinder<Void, String, WeightedNode<Void, String, Double>> successor =
                    new AnnealingSearch.SuccessorFinder<Void, String, WeightedNode<Void, String, Double>>() {
                        @Override
                        public WeightedNode<Void, String, Double> estimate(WeightedNode<Void, String, Double> node,
                                NodeExpander<Void, String, WeightedNode<Void, String, Double>> expander) {
                            List<WeightedNode<Void, String, Double>> successors = new ArrayList<>();
                            for (WeightedNode<Void, String, Double> s : expander.expand(node)) successors.add(s);
                            return successors.get(random.nextInt(successors.size()));
                        }
                    };
            return Hipster.createAnnealingSearch(problem, spec.doubleParam("alpha", 0.95),
                    spec.doubleParam("minTemp", 0.001), acceptance, successor).iterator();
        }
        throw new IllegalArgumentException("Unknown local search '" + id + "'");
    }
}
