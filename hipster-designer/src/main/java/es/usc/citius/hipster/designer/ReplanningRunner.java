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

import es.usc.citius.hipster.algorithm.DStarLite;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.algorithm.LPAStar;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shows how LPA* and D* Lite repair a path instead of searching again: plans on a problem, changes
 * the graph to another problem (edges added, removed, or with other weights), tells the algorithm
 * which transitions changed, and records the nodes it returns while it replans. It also counts the
 * steps of a new search on the changed problem, to compare.
 *
 * <p>Both problems must have the same algorithm, start, goal and heuristic: the incremental
 * searches reuse their previous values, which depend on them.</p>
 */
final class ReplanningRunner {

    /**
     * Edges as successors and predecessors with their weight. Of two edges between the same states,
     * the lightest one counts: it is the only one a shortest path can use.
     */
    static final class Adjacency {
        final Map<String, Map<String, Double>> out = new LinkedHashMap<String, Map<String, Double>>();
        final Map<String, Map<String, Double>> in = new LinkedHashMap<String, Map<String, Double>>();

        static Adjacency of(GraphProblemSpec spec) {
            Adjacency a = new Adjacency();
            for (GraphProblemSpec.Edge e : spec.edges) {
                a.add(e.from, e.to, e.weight);
                if (!spec.directed) a.add(e.to, e.from, e.weight);
            }
            return a;
        }

        private void add(String from, String to, double weight) {
            Double old = weight(from, to);
            if (old == null || weight < old) {
                put(out, from, to, weight);
                put(in, to, from, weight);
            }
        }

        private static void put(Map<String, Map<String, Double>> map, String a, String b, double weight) {
            Map<String, Double> m = map.get(a);
            if (m == null) {
                m = new LinkedHashMap<String, Double>();
                map.put(a, m);
            }
            m.put(b, weight);
        }

        Double weight(String from, String to) {
            Map<String, Double> m = out.get(from);
            return m == null ? null : m.get(to);
        }
    }

    private final GraphProblemSpec before;
    private final GraphProblemSpec after;
    // The graph the components see: the first problem, then the changed one
    private Adjacency current;
    int stepsBefore;
    int stepsFromScratch;
    int changed;

    ReplanningRunner(GraphProblemSpec before, GraphProblemSpec after) {
        this.before = before;
        this.after = after;
    }

    static String run(String beforeText, String afterText) {
        long begin = System.currentTimeMillis();
        try {
            ReplanningRunner runner = new ReplanningRunner(GraphProblemSpec.parse(beforeText), GraphProblemSpec.parse(afterText));
            SearchRecorder recorder = runner.replan();
            long time = System.currentTimeMillis() - begin;
            Json json = new Json();
            json.beginObject();
            recorder.writeFields(json, time);
            json.name("replanning").beginObject();
            json.name("stepsBefore").value(runner.stepsBefore);
            json.name("stepsFromScratch").value(runner.stepsFromScratch);
            json.name("transitionsChanged").value(runner.changed);
            json.endObject();
            json.endObject();
            return json.toString();
        } catch (RuntimeException e) {
            return SearchRecorder.error(GraphSearchRunner.describe(e));
        }
    }

    private void check() {
        if (before.puzzle > 0 || after.puzzle > 0) {
            throw new IllegalArgumentException("Replanning works on graphs and grids, not on puzzles");
        }
        String id = before.algorithm;
        if (!id.equals("lpastar") && !id.equals("dstarlite") && !id.equals("adstar")) {
            throw new IllegalArgumentException("Only LPA*, D* Lite and AD* can replan");
        }
        if (!id.equals(after.algorithm)) throw new IllegalArgumentException("The algorithm changed: run it again");
        if (!before.start.equals(after.start) || !before.goal.equals(after.goal)) {
            throw new IllegalArgumentException("The start or the goal changed, so the previous search can't be reused: run it again");
        }
        // States can appear (a wall removed) or disappear: only the ones in both problems must agree
        boolean sameHeuristic = !id.equals("dstarlite")
                ? agree(before.heuristic, after.heuristic)
                : before.heuristicScale == after.heuristicScale && agreePositions();
        if (!sameHeuristic) {
            throw new IllegalArgumentException("The heuristic changed, so the previous search can't be reused: run it again");
        }
    }

    private static boolean agree(Map<String, Double> a, Map<String, Double> b) {
        for (Map.Entry<String, Double> e : a.entrySet()) {
            Double other = b.get(e.getKey());
            if (other != null && !other.equals(e.getValue())) return false;
        }
        return true;
    }

    private boolean agreePositions() {
        for (Map.Entry<String, double[]> e : before.positions.entrySet()) {
            double[] other = after.positions.get(e.getKey());
            if (other != null && !Arrays.equals(e.getValue(), other)) return false;
        }
        return true;
    }

    /**
     * The problem the searches use: the heuristic values and positions of both problems, so a state
     * that only exists in one of them is estimated like in that one.
     */
    private GraphProblemSpec merged(GraphProblemSpec spec) {
        GraphProblemSpec m = new GraphProblemSpec();
        m.directed = spec.directed;
        m.start = spec.start;
        m.goal = spec.goal;
        m.algorithm = spec.algorithm;
        m.limit = spec.limit;
        m.heuristicScale = spec.heuristicScale;
        m.params.putAll(spec.params);
        m.heuristic.putAll(before.heuristic);
        m.heuristic.putAll(after.heuristic);
        m.positions.putAll(before.positions);
        m.positions.putAll(after.positions);
        return m;
    }

    private SearchComponents<Void, String, Double> components(GraphProblemSpec spec) {
        TransitionFunction<Void, String> successors = new TransitionFunction<Void, String>() {
            @Override
            public Iterable<Transition<Void, String>> transitionsFrom(String state) {
                return transitions(state, current.out.get(state));
            }
        };
        TransitionFunction<Void, String> predecessors = new TransitionFunction<Void, String>() {
            @Override
            public Iterable<Transition<Void, String>> transitionsFrom(String state) {
                return transitions(state, current.in.get(state));
            }
        };
        CostFunction<Void, String, Double> cost = new CostFunction<Void, String, Double>() {
            @Override
            public Double evaluate(Transition<Void, String> transition) {
                Double w = current.weight(transition.getFromState(), transition.getState());
                return w != null ? w : Double.POSITIVE_INFINITY;
            }
        };
        return new SearchComponents<Void, String, Double>(spec.start, spec.goal, cost, GraphSearchRunner.heuristic(spec),
                successors, predecessors, BinaryOperation.doubleAdditionOp(), ScalarOperation.doubleMultiplicationOp());
    }

    private static List<Transition<Void, String>> transitions(String from, Map<String, Double> neighbours) {
        List<Transition<Void, String>> result = new ArrayList<Transition<Void, String>>();
        if (neighbours != null) {
            for (String to : neighbours.keySet()) result.add(Transition.<String>create(from, to));
        }
        return result;
    }

    private Iterator<? extends Node<?, String, ?>> iterator(GraphProblemSpec spec) {
        if (spec.algorithm.equals("lpastar")) return Hipster.createLPAStar(components(spec)).iterator();
        if (spec.algorithm.equals("adstar")) {
            return new AnytimeADStar(components(spec), spec.doubleParam("epsilon", 3d), spec.doubleParam("decrement", 0.5d));
        }
        return Hipster.createDStarLite(components(spec), GraphSearchRunner.pairHeuristic(spec)).iterator();
    }

    private static int drain(Iterator<? extends Node<?, String, ?>> it, int limit) {
        int steps = 0;
        while (it.hasNext() && steps < limit) {
            it.next();
            steps++;
        }
        return steps;
    }

    /**
     * Transitions whose weight differs between the two graphs (absent counts as infinite).
     */
    static List<Transition<Void, String>> changedTransitions(Adjacency a, Adjacency b) {
        Set<String> sources = new LinkedHashSet<String>(a.out.keySet());
        sources.addAll(b.out.keySet());
        List<Transition<Void, String>> result = new ArrayList<Transition<Void, String>>();
        for (String from : sources) {
            Set<String> targets = new LinkedHashSet<String>();
            if (a.out.containsKey(from)) targets.addAll(a.out.get(from).keySet());
            if (b.out.containsKey(from)) targets.addAll(b.out.get(from).keySet());
            for (String to : targets) {
                Double wa = a.weight(from, to);
                Double wb = b.weight(from, to);
                if (wa == null ? wb != null : !wa.equals(wb)) result.add(Transition.<String>create(from, to));
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    SearchRecorder replan() {
        check();
        Adjacency first = Adjacency.of(before);
        Adjacency second = Adjacency.of(after);
        current = first;
        Iterator<? extends Node<?, String, ?>> it = iterator(merged(before));
        stepsBefore = drain(it, before.limit);
        if (it.hasNext()) throw new IllegalArgumentException("The first search reached the step limit");

        current = second;
        Collection<Transition<Void, String>> transitions = changedTransitions(first, second);
        changed = transitions.size();
        if (it instanceof AnytimeADStar) {
            // AD* repairs the path with the last epsilon (1), and returns the best goal node at the end
            ((AnytimeADStar) it).addTransitionsChanged(transitions);
        } else if (it instanceof LPAStar.Iterator) {
            ((LPAStar<Void, String, Double>.Iterator) (Object) it).addTransitionsChanged(transitions);
        } else {
            ((DStarLite<Void, String, Double>.Iterator) (Object) it).addTransitionsChanged(transitions);
        }
        SearchRecorder recorder = new SearchRecorder(after.goal, after.limit);
        recorder.search(it, it instanceof AnytimeADStar);

        stepsFromScratch = drain(iterator(merged(after)), after.limit);
        return recorder;
    }
}
