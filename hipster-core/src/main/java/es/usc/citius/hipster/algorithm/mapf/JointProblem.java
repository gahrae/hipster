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

package es.usc.citius.hipster.algorithm.mapf;

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Function;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * <p>
 * Multi-agent path finding as a single search problem: a state has the state of every agent, and each step
 * moves all the agents at the same time (each one moves to a neighbour or waits). Two agents can't be in the
 * same state, nor swap their states, in a step. It can be searched with A* or any other algorithm of Hipster,
 * and finds plans of minimum sum of costs, like {@link ConflictBasedSearch}: each agent pays 1 per time step
 * until it arrives at its goal for the last time.
 * </p>
 *
 * <p>
 * To count that exactly, an agent at its goal can <i>finish</i>: it stays there for the rest of the plan and
 * pays nothing more. Until it finishes, an agent pays 1 per step, also when it waits at its goal (in case it
 * has to leave it later to let another agent pass). The goal is a state where every agent has finished.
 * </p>
 *
 * <p>
 * The number of joint moves grows exponentially with the number of agents (up to 5<sup>k</sup> on a grid
 * with k agents), which makes this formulation impractical beyond a few agents, and is the reason for
 * algorithms like Conflict-Based Search.
 * </p>
 *
 * @param <S> type of the states of each agent
 */
public final class JointProblem<S> {
    private final List<S> starts;
    private final List<S> goals;
    private final Function<S, Iterable<S>> moves;
    private final List<Distances<S>> distances = new ArrayList<Distances<S>>();

    /**
     * A joint state: the state of each agent and whether it has finished.
     */
    public static final class State<S> {
        private final List<S> agents;
        private final boolean[] finished;
        private final int hash;

        State(List<S> agents, boolean[] finished) {
            this.agents = Collections.unmodifiableList(new ArrayList<S>(agents));
            this.finished = finished.clone();
            this.hash = 31 * this.agents.hashCode() + Arrays.hashCode(finished);
        }

        /** @return the state of each agent */
        public List<S> getAgents() {
            return agents;
        }

        /** @return whether an agent has finished (it stays at its goal) */
        public boolean isFinished(int agent) {
            return finished[agent];
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof State)) return false;
            State<?> s = (State<?>) o;
            return hash == s.hash && agents.equals(s.agents) && Arrays.equals(finished, s.finished);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        /** @return the states of the agents separated by spaces, with a * after the agents that have finished */
        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < agents.size(); i++) {
                if (i > 0) sb.append(' ');
                sb.append(agents.get(i));
                if (finished[i]) sb.append('*');
            }
            return sb.toString();
        }
    }

    /**
     * @param starts initial state of each agent
     * @param goals goal of each agent
     * @param moves states reachable by an agent in one move (without waiting)
     * @param reverseMoves states from which an agent reaches a state in one move (the same as {@code moves}
     *                     when moves can be undone)
     */
    public JointProblem(List<S> starts, List<S> goals, Function<S, Iterable<S>> moves, Function<S, Iterable<S>> reverseMoves) {
        if (starts.size() != goals.size()) throw new IllegalArgumentException("Each agent needs a start and a goal");
        this.starts = Collections.unmodifiableList(new ArrayList<S>(starts));
        this.goals = Collections.unmodifiableList(new ArrayList<S>(goals));
        this.moves = moves;
        for (S g : goals) distances.add(new Distances<S>(g, reverseMoves));
    }

    /** @return the initial state: every agent at its start, none finished */
    public State<S> getInitialState() {
        return new State<S>(starts, new boolean[starts.size()]);
    }

    public List<S> getGoals() {
        return goals;
    }

    /** @return true if every agent has finished */
    public boolean isGoal(State<S> state) {
        for (boolean f : state.finished) if (!f) return false;
        return true;
    }

    /** @return a goal test for {@link es.usc.citius.hipster.algorithm.Algorithm#search(Predicate)} */
    public <N extends Node<?, State<S>, N>> Predicate<N> goalTest() {
        return new Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return isGoal(node.state());
            }
        };
    }

    /**
     * @return the joint moves from a joint state: every combination of the choices of the agents (wait,
     * finish at its goal, or move), without two agents in the same state or swapping states. The first
     * agent's choice changes slowest; for each agent, the order is: finish (at its goal), wait, then its moves.
     */
    public TransitionFunction<Void, State<S>> transitionFunction() {
        return new TransitionFunction<Void, State<S>>() {
            @Override
            public Iterable<Transition<Void, State<S>>> transitionsFrom(State<S> state) {
                List<Transition<Void, State<S>>> result = new ArrayList<Transition<Void, State<S>>>();
                combine(state, 0, new ArrayList<S>(), new boolean[state.agents.size()], new HashSet<S>(), result);
                return result;
            }
        };
    }

    private void combine(State<S> from, int agent, List<S> chosen, boolean[] finished, Set<S> used,
                         List<Transition<Void, State<S>>> out) {
        int n = from.agents.size();
        if (agent == n) {
            out.add(Transition.create(from, new State<S>(chosen, finished)));
            return;
        }
        S here = from.agents.get(agent);
        // Options: (state, finished)
        List<S> options = new ArrayList<S>();
        List<Boolean> finishes = new ArrayList<Boolean>();
        if (from.finished[agent]) {
            options.add(here);
            finishes.add(true);
        } else {
            if (here.equals(goals.get(agent))) {
                options.add(here);
                finishes.add(true);
            }
            options.add(here);
            finishes.add(false);
            for (S s : moves.apply(here)) {
                options.add(s);
                finishes.add(false);
            }
        }
        for (int i = 0; i < options.size(); i++) {
            S next = options.get(i);
            if (used.contains(next)) continue;
            boolean swap = false;
            for (int other = 0; other < agent; other++) {
                if (from.agents.get(other).equals(next) && chosen.get(other).equals(here) && !next.equals(here)) {
                    swap = true;
                    break;
                }
            }
            if (swap) continue;
            chosen.add(next);
            used.add(next);
            finished[agent] = finishes.get(i);
            combine(from, agent + 1, chosen, finished, used, out);
            finished[agent] = false;
            chosen.remove(chosen.size() - 1);
            used.remove(next);
        }
    }

    /**
     * @return the cost of a joint move: the number of agents that hadn't finished and don't finish in it
     */
    public double cost(State<S> from, State<S> to) {
        double c = 0;
        for (int i = 0; i < from.finished.length; i++) {
            if (!to.finished[i]) c++;
        }
        return c;
    }

    /**
     * @return the sum of the distances of the agents that haven't finished to their goals (admissible), or
     * infinity when an agent can't reach its goal
     */
    public HeuristicFunction<State<S>, Double> heuristic() {
        return new HeuristicFunction<State<S>, Double>() {
            @Override
            public Double estimate(State<S> state) {
                double h = 0;
                for (int i = 0; i < state.agents.size(); i++) {
                    if (state.finished[i]) continue;
                    int d = distances.get(i).to(state.agents.get(i));
                    if (d < 0) return Double.POSITIVE_INFINITY;
                    h += d;
                }
                return h;
            }
        };
    }

    /**
     * @return the search problem, with the heuristic if {@code useHeuristic}
     */
    public SearchProblem<Void, State<S>, WeightedNode<Void, State<S>, Double>> searchProblem(boolean useHeuristic) {
        HeuristicFunction<State<S>, Double> h = useHeuristic ? heuristic() : new HeuristicFunction<State<S>, Double>() {
            @Override
            public Double estimate(State<S> state) {
                return 0d;
            }
        };
        return ProblemBuilder.create()
                .initialState(getInitialState())
                .defineProblemWithExplicitActions()
                .useTransitionFunction(transitionFunction())
                .useCostFunction(t -> cost(t.getFromState(), t.getState()))
                .useHeuristicFunction(h)
                .build();
    }
}
