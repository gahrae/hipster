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
import es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch;
import es.usc.citius.hipster.algorithm.mapf.JointProblem;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.planning.StripsHeuristic;
import es.usc.citius.hipster.planning.StripsProblem;
import es.usc.citius.hipster.planning.StripsState;
import es.usc.citius.hipster.util.examples.AgentGrid;
import es.usc.citius.hipster.util.examples.SequenceAlignment;
import es.usc.citius.hipster.util.examples.Sokoban;
import es.usc.citius.hipster.util.examples.StateMachine;
import es.usc.citius.hipster.util.examples.Sudoku;
import es.usc.citius.hipster.util.examples.TravellingSalesman;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Runs an algorithm on a problem written as text (the "problem" line of a {@link GraphProblemSpec}): a state
 * machine, a STRIPS planning problem, a Sokoban level, a Sudoku, a travelling salesman problem, a sequence
 * alignment or a multi-agent path finding grid. The problems are the classes of
 * {@code es.usc.citius.hipster.util.examples} and {@code es.usc.citius.hipster.planning}, which the generated
 * code uses too.
 */
final class ProblemRunner {

    private final GraphProblemSpec spec;
    private SearchRecorder recorder;
    /** Extra fields of the result: the paths of the agents of a MAPF problem. */
    private List<List<String>> agentPaths;

    ProblemRunner(GraphProblemSpec spec) {
        this.spec = spec;
    }

    /** Whether the algorithm uses the heuristic of the problem. */
    private boolean usesHeuristic() {
        return !spec.option("heuristic", "none").equals("none");
    }

    /** The algorithms that go on after the first solution. */
    private boolean runsToTheEnd() {
        return spec.algorithm.equals("bellmanford") || spec.algorithm.equals("dfbnb");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Iterator<? extends Node<?, ?, ?>> iterator(GraphProblemSpec spec, SearchProblem problem) {
        String id = spec.algorithm;
        if (id.equals("bfs")) return Hipster.createBreadthFirstSearch(problem).iterator();
        if (id.equals("dfs")) return Hipster.createDepthFirstSearch(problem).iterator();
        if (id.equals("dls")) return Hipster.createDepthLimitedSearch(problem, spec.intParam("depth", 5)).iterator();
        if (id.equals("iddfs")) {
            return Hipster.createIterativeDeepeningSearch(problem, spec.intParam("maxDepth", Integer.MAX_VALUE),
                    spec.booleanParam("prune", false)).iterator();
        }
        if (id.equals("dijkstra")) return Hipster.createDijkstra(problem).iterator();
        if (id.equals("bellmanford")) return Hipster.createBellmanFord(problem).iterator();
        if (id.equals("astar")) return Hipster.createAStar(problem).iterator();
        if (id.equals("wastar")) return Hipster.createWeightedAStar(problem, spec.doubleParam("weight", 2d)).iterator();
        if (id.equals("gbfs")) return Hipster.createGreedyBestFirstSearch(problem).iterator();
        if (id.equals("beam")) return Hipster.createBeamSearch(problem, spec.intParam("width", 3)).iterator();
        if (id.equals("idastar")) return Hipster.createIDAStar(problem, spec.booleanParam("prune", false)).iterator();
        if (id.equals("rbfs")) return Hipster.createRecursiveBestFirstSearch(problem).iterator();
        if (id.equals("smastar")) return Hipster.createSMAStar(problem, spec.intParam("memory", 100)).iterator();
        if (id.equals("fringe")) return Hipster.createFringeSearch(problem).iterator();
        throw new IllegalArgumentException("The algorithm '" + id + "' can't search this kind of problem");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Iterator<? extends Node<?, ?, ?>> pathIterator(SearchProblem problem, Object goal) {
        if (spec.algorithm.equals("dfbnb")) {
            final SearchRecorder.GoalTest test = goalTest;
            return branchAndBound(problem, test, spec.booleanParam("prune", true));
        }
        return iterator(spec, problem);
    }

    private SearchRecorder.GoalTest goalTest;

    private static <A, S, N extends es.usc.citius.hipster.model.HeuristicNode<A, S, Double, N>> Iterator<N> branchAndBound(
            SearchProblem<A, S, N> problem, final SearchRecorder.GoalTest test, boolean prune) {
        es.usc.citius.hipster.util.Predicate<N> goal = new es.usc.citius.hipster.util.Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return test.isGoal(node.state());
            }
        };
        return Hipster.createDepthFirstBranchAndBound(problem, goal, prune).iterator();
    }

    void search() {
        String kind = spec.problem;
        String text = spec.text.toString();
        if (kind.equals("machine")) {
            final StateMachine m = StateMachine.parse(text);
            goalTest = state -> m.isGoal((StateMachine.State) state);
            run(m.searchProblem(usesHeuristic() && m.hasHeuristic()));
        } else if (kind.equals("planning")) {
            final StripsProblem p = StripsProblem.parse(text);
            goalTest = state -> p.isGoal((StripsState) state);
            run(p.searchProblem(heuristic(spec.option("heuristic", "none"))));
        } else if (kind.equals("sokoban")) {
            final Sokoban s = Sokoban.parse(text);
            goalTest = state -> s.isGoal((String) state);
            run(s.searchProblem(usesHeuristic(), spec.option("deadlocks", "true").equals("true")));
        } else if (kind.equals("sudoku")) {
            final Sudoku s = Sudoku.parse(text);
            goalTest = state -> s.isGoal((String) state);
            run(s.searchProblem(usesHeuristic(), spec.option("mrv", "false").equals("true"),
                    spec.option("forward", "false").equals("true")));
        } else if (kind.equals("tsp")) {
            searchTsp(text);
        } else if (kind.equals("alignment")) {
            String[] lines = text.trim().split("\\s*\n\\s*");
            if (lines.length != 2) throw new IllegalArgumentException("Write the two sequences, one per line");
            SequenceAlignment a = new SequenceAlignment(lines[0], lines[1], spec.doubleParamOption("mismatch", 1),
                    spec.doubleParamOption("gap", 1));
            final String goal = a.getGoal();
            goalTest = state -> state.equals(goal);
            run(a.searchProblem(usesHeuristic()));
        } else if (kind.equals("mapf")) {
            searchAgents(text);
        } else {
            throw new IllegalArgumentException("Unknown kind of problem '" + kind + "'");
        }
    }

    static StripsHeuristic heuristic(String name) {
        if (name.equals("goalcount")) return StripsHeuristic.GOAL_COUNT;
        if (name.equals("max")) return StripsHeuristic.MAX;
        if (name.equals("add")) return StripsHeuristic.ADD;
        if (name.equals("ff")) return StripsHeuristic.FF;
        return StripsHeuristic.NONE;
    }

    @SuppressWarnings("rawtypes")
    private void run(SearchProblem problem) {
        recorder = new SearchRecorder(goalTest, spec.limit);
        recorder.search(pathIterator(problem, null), runsToTheEnd());
    }

    // ---------------------------------------------------------------- travelling salesman

    static TravellingSalesman tsp(String text) {
        List<String> names = new ArrayList<String>();
        List<double[]> positions = new ArrayList<double[]>();
        String[] lines = text.split("\n");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\\s+");
            if (f.length != 3) throw new IllegalArgumentException("Line " + (i + 1) + ": write a city as \"name x y\"");
            if (names.contains(f[0])) throw new IllegalArgumentException("Line " + (i + 1) + ": the city " + f[0] + " is repeated");
            if (!f[0].matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("Line " + (i + 1) + ": use letters, digits and _ in the names");
            try {
                positions.add(new double[]{Double.parseDouble(f[1]), Double.parseDouble(f[2])});
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": invalid position");
            }
            names.add(f[0]);
        }
        double[] x = new double[names.size()];
        double[] y = new double[names.size()];
        for (int i = 0; i < x.length; i++) {
            x[i] = positions.get(i)[0];
            y[i] = positions.get(i)[1];
        }
        return new TravellingSalesman(names, x, y);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void searchTsp(String text) {
        final TravellingSalesman tsp = tsp(text);
        if (!spec.option("formulation", "path").equals("tour")) {
            goalTest = state -> tsp.isClosed((String) state);
            run(tsp.pathProblem(usesHeuristic()));
            return;
        }
        // Local search on full tours: the result is the shortest tour seen
        recorder = new SearchRecorder(state -> false, spec.limit);
        final List<String> cities = tsp.getCities();
        Iterator<? extends Node<?, String, ?>> it = LocalSearches.iterator(spec, tsp.getInitialTour(), new LocalSearches.Boards() {
            @Override
            public SearchProblem<Void, String, WeightedNode<Void, String, Double>> problem(String start) {
                return tsp.tourProblem(start);
            }

            @Override
            public String random(Random random) {
                List<String> tour = new ArrayList<String>(cities.subList(1, cities.size()));
                // Fisher-Yates with the seeded generator (Collections.shuffle draws differently in TeaVM)
                for (int i = tour.size() - 1; i > 0; i--) {
                    int j = random.nextInt(i + 1);
                    String t = tour.get(i);
                    tour.set(i, tour.get(j));
                    tour.set(j, t);
                }
                StringBuilder sb = new StringBuilder(cities.get(0));
                for (String c : tour) sb.append(',').append(c);
                return sb.toString();
            }
        });
        Best best = new Best(it);
        recorder.search(best, true);
        recorder.setGoalNode(best.best);
    }

    /** Remembers the node with the lowest estimation (the score of a local search). */
    private static final class Best implements Iterator<Node<?, ?, ?>> {
        private final Iterator<? extends Node<?, ?, ?>> it;
        Node<?, ?, ?> best;
        private double score = Double.POSITIVE_INFINITY;

        Best(Iterator<? extends Node<?, ?, ?>> it) {
            this.it = it;
        }

        @Override
        public boolean hasNext() {
            return it.hasNext();
        }

        @Override
        public Node<?, ?, ?> next() {
            Node<?, ?, ?> n = it.next();
            Object e = ((HeuristicNode<?, ?, ?, ?>) n).getEstimation();
            if (e instanceof Double && (Double) e < score) {
                score = (Double) e;
                best = n;
            }
            return n;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }
    }

    // ---------------------------------------------------------------- multi-agent path finding

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void searchAgents(String text) {
        AgentGrid grid = AgentGrid.parse(text);
        if (spec.algorithm.equals("cbs")) {
            searchCbs(grid);
            return;
        }
        final JointProblem<String> joint = new JointProblem<String>(grid.getStarts(), grid.getGoals(),
                grid.moveFunction(), grid.moveFunction());
        goalTest = state -> joint.isGoal((JointProblem.State<String>) state);
        run(joint.searchProblem(usesHeuristic()));
        Node<?, ?, ?> goal = recorder.getGoalNode();
        if (goal == null) return;
        agentPaths = new ArrayList<List<String>>();
        for (int a = 0; a < grid.getStarts().size(); a++) agentPaths.add(new ArrayList<String>());
        for (Object n : goal.path()) {
            JointProblem.State<String> s = (JointProblem.State<String>) ((Node) n).state();
            for (int a = 0; a < agentPaths.size(); a++) {
                List<String> path = agentPaths.get(a);
                // An agent that finished stays at its goal: its path ends when it arrives for the last time
                if (!(s.isFinished(a) && !path.isEmpty() && path.get(path.size() - 1).equals(s.getAgents().get(a)))) {
                    path.add(s.getAgents().get(a));
                }
            }
        }
        // Remove the waits at the goal at the end of each path (they are not moves)
        for (List<String> path : agentPaths) {
            while (path.size() > 1 && path.get(path.size() - 1).equals(path.get(path.size() - 2))) path.remove(path.size() - 1);
        }
    }

    /**
     * CBS: records the nodes of its constraint tree as search nodes, with the constraint added by the node as
     * its state and action, and the sum of the costs of the agents' paths as its cost.
     */
    private void searchCbs(AgentGrid grid) {
        ConflictBasedSearch<String> cbs = new ConflictBasedSearch<String>(grid.getStarts(), grid.getGoals(),
                grid.moveFunction(), grid.moveFunction());
        final ConflictBasedSearch<String>.TreeIterator it = cbs.iterator();
        final Map<ConflictBasedSearch<String>.TreeNode, WeightedNode<String, String, Double>> wrapped =
                new IdentityHashMap<ConflictBasedSearch<String>.TreeNode, WeightedNode<String, String, Double>>();
        final List<String> solved = new ArrayList<String>();
        Iterator<WeightedNode<String, String, Double>> nodes = new Iterator<WeightedNode<String, String, Double>>() {
            @Override
            public boolean hasNext() {
                return it.hasNext();
            }

            @Override
            public WeightedNode<String, String, Double> next() {
                ConflictBasedSearch<String>.TreeNode n = it.next();
                WeightedNode<String, String, Double> w = wrap(n, wrapped);
                if (n.isSolution()) solved.add(w.state());
                return w;
            }

            @Override
            public void remove() {
                throw new UnsupportedOperationException();
            }
        };
        recorder = new SearchRecorder(state -> solved.contains(state), spec.limit);
        recorder.search(nodes, false);
        ConflictBasedSearch<String>.TreeNode solution = it.getSolution();
        if (solution != null) agentPaths = solution.getPaths();
    }

    private static WeightedNode<String, String, Double> wrap(ConflictBasedSearch<String>.TreeNode n,
            Map<ConflictBasedSearch<String>.TreeNode, WeightedNode<String, String, Double>> wrapped) {
        WeightedNode<String, String, Double> w = wrapped.get(n);
        if (w != null) return w;
        WeightedNode<String, String, Double> parent = n.getParent() == null ? null : wrap(n.getParent(), wrapped);
        String constraint = n.getConstraint() == null ? null : n.getConstraint().toString();
        String conflict = n.getConflict() == null ? "no conflicts" : n.getConflict().toString();
        // The state names the node (several nodes can add the same constraint) and its first conflict
        String state = "#" + wrapped.size() + " " + (constraint == null ? "root" : constraint) + " | " + conflict;
        w = new WeightedNode<String, String, Double>(parent, state, constraint, n.getCost(), (double) n.getConflictCount(),
                n.getCost());
        wrapped.put(n, w);
        return w;
    }

    String execute(long begin) {
        search();
        long time = System.currentTimeMillis() - begin;
        Json json = new Json();
        json.beginObject();
        recorder.writeFields(json, time);
        if (agentPaths != null) {
            json.name("agentPaths").beginArray();
            for (List<String> path : agentPaths) {
                json.beginArray();
                for (String cell : path) json.value(cell);
                json.endArray();
            }
            json.endArray();
        }
        json.endObject();
        return json.toString();
    }
}
