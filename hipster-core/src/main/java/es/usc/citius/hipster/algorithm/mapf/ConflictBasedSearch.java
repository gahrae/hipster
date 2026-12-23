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

import es.usc.citius.hipster.util.Function;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * <p>
 * Conflict-Based Search (CBS) for multi-agent path finding. Agents move at the same time, one move or one
 * wait per time step, and can't be in the same state at the same time nor swap their states. CBS plans each
 * agent alone (a low-level A* in space and time), looks for the first conflict between two agents, and
 * branches: in one child the first agent can't be there at that time (a constraint), in the other the
 * second one can't. The high level is a best-first search over this tree of constraints, ordered by the sum
 * of the costs of the paths; the first node without conflicts is an optimal solution. Unlike a search in the
 * joint space ({@link JointProblem}), CBS only coordinates agents where their paths conflict, so it scales
 * to many more agents when conflicts are few.
 * </p>
 *
 * <p>
 * Costs (sum of costs): each agent pays 1 for each time step until it arrives at its goal for the last time
 * (moves and waits, including waits at its goal before it leaves it again). An agent stays at its goal after
 * its path ends.
 * </p>
 *
 * <p>
 * The iterator returns the nodes of the constraint tree in the order they are expanded; the last one, if
 * it has no conflict, is the solution (see {@link #solve()}). The search ends when no node is left (no
 * solution). Without a solution, the tree can be infinite in rare cases, so use a limit on the number of
 * nodes taken from the iterator.
 * </p>
 *
 * Guni Sharon, Roni Stern, Ariel Felner and Nathan R. Sturtevant. <b>"Conflict-Based Search for Optimal
 * Multi-Agent Pathfinding"</b>. <i>Artificial Intelligence</i> 219:40-66, 2015.
 *
 * @param <S> type of the states of each agent
 */
public class ConflictBasedSearch<S> implements Iterable<ConflictBasedSearch<S>.TreeNode> {
    private final List<S> starts;
    private final List<S> goals;
    private final Function<S, Iterable<S>> moves;
    private final List<Distances<S>> distances = new ArrayList<Distances<S>>();

    /**
     * @param starts initial state of each agent
     * @param goals goal of each agent
     * @param moves states reachable by an agent in one move (without waiting)
     * @param reverseMoves states from which an agent reaches a state in one move (the same as {@code moves}
     *                     when moves can be undone)
     */
    public ConflictBasedSearch(List<S> starts, List<S> goals, Function<S, Iterable<S>> moves,
                               Function<S, Iterable<S>> reverseMoves) {
        if (starts.size() != goals.size()) throw new IllegalArgumentException("Each agent needs a start and a goal");
        this.starts = new ArrayList<S>(starts);
        this.goals = new ArrayList<S>(goals);
        this.moves = moves;
        for (S g : goals) distances.add(new Distances<S>(g, reverseMoves));
    }

    /** A constraint: the agent can't be in {@code state} at {@code time} (or at {@code time} and later, with
     * {@code fromTimeOn}), or, if {@code from} isn't null, can't move from {@code from} to {@code state}
     * arriving at {@code time}. */
    public static final class Constraint<S> {
        public final int agent;
        public final S from;
        public final S state;
        public final int time;
        public final boolean fromTimeOn;
        /** A length constraint: the agent arrives at its goal (to stay) after {@code time}. */
        public final boolean arrivesAfter;

        Constraint(int agent, S from, S state, int time) {
            this(agent, from, state, time, false, false);
        }

        Constraint(int agent, S from, S state, int time, boolean fromTimeOn, boolean arrivesAfter) {
            this.agent = agent;
            this.from = from;
            this.state = state;
            this.time = time;
            this.fromTimeOn = fromTimeOn;
            this.arrivesAfter = arrivesAfter;
        }

        @Override
        public String toString() {
            if (arrivesAfter) return "agent " + agent + " arrives at " + state + " after time " + time;
            return "agent " + agent + (from != null ? " not " + from + "->" + state : " not at " + state)
                    + (fromTimeOn ? " from time " : " at time ") + time;
        }
    }

    /** A conflict between two agents at a time: both in the same state, or swapping states. */
    public static final class Conflict<S> {
        public final int first;
        public final int second;
        public final S state;
        /** For a swap: the state of the first agent before the swap (the second one moves to it); otherwise null. */
        public final S from;
        public final int time;

        Conflict(int first, int second, S from, S state, int time) {
            this.first = first;
            this.second = second;
            this.from = from;
            this.state = state;
            this.time = time;
        }

        @Override
        public String toString() {
            return from == null ? "agents " + first + " and " + second + " at " + state + " at time " + time
                    : "agents " + first + " and " + second + " swap " + from + " and " + state + " at time " + time;
        }
    }

    /** A node of the constraint tree: the constraints, the path of each agent under them, and the first conflict. */
    public final class TreeNode {
        private final TreeNode parent;
        private final Constraint<S> constraint;
        private final List<List<S>> paths;
        private final double cost;
        private final Conflict<S> conflict;
        private final int conflicts;
        private final int depth;
        private final long order;

        TreeNode(TreeNode parent, Constraint<S> constraint, List<List<S>> paths, long order) {
            this.parent = parent;
            this.constraint = constraint;
            this.paths = paths;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.order = order;
            double c = 0;
            for (int i = 0; i < paths.size(); i++) c += pathCost(i, paths.get(i));
            this.cost = c;
            List<Conflict<S>> all = conflicts(paths);
            this.conflict = all.isEmpty() ? null : all.get(0);
            this.conflicts = all.size();
        }

        /** @return the path of each agent: its state at each time, until it stays at its goal */
        public List<List<S>> getPaths() {
            return paths;
        }

        /** @return the sum of the costs of the paths */
        public double getCost() {
            return cost;
        }

        /** @return the first conflict (earliest), or null if the paths are a solution */
        public Conflict<S> getConflict() {
            return conflict;
        }

        /** @return number of conflicts between the paths */
        public int getConflictCount() {
            return conflicts;
        }

        /** @return the constraint added by this node (null at the root) */
        public Constraint<S> getConstraint() {
            return constraint;
        }

        public TreeNode getParent() {
            return parent;
        }

        public int getDepth() {
            return depth;
        }

        /** @return the constraints of this node and its ancestors */
        public List<Constraint<S>> getConstraints() {
            List<Constraint<S>> list = new ArrayList<Constraint<S>>();
            for (TreeNode n = this; n != null; n = n.parent) {
                if (n.constraint != null) list.add(n.constraint);
            }
            Collections.reverse(list);
            return list;
        }

        public boolean isSolution() {
            return conflict == null;
        }

        @Override
        public String toString() {
            return "cost " + cost + ", " + conflicts + " conflicts" + (constraint != null ? ", " + constraint : "");
        }
    }

    /** Cost of a path: the time of the arrival at the goal (the path ends there). */
    double pathCost(int agent, List<S> path) {
        return path.size() - 1;
    }

    private static <S> S at(List<S> path, int t) {
        return path.get(Math.min(t, path.size() - 1));
    }

    /** All the conflicts between the paths, from the earliest. */
    List<Conflict<S>> conflicts(List<List<S>> paths) {
        List<Conflict<S>> result = new ArrayList<Conflict<S>>();
        int horizon = 0;
        for (List<S> p : paths) horizon = Math.max(horizon, p.size());
        for (int t = 0; t < horizon; t++) {
            for (int a = 0; a < paths.size(); a++) {
                for (int b = a + 1; b < paths.size(); b++) {
                    S sa = at(paths.get(a), t);
                    S sb = at(paths.get(b), t);
                    if (sa.equals(sb)) {
                        result.add(new Conflict<S>(a, b, null, sa, t));
                    } else if (t > 0) {
                        S pa = at(paths.get(a), t - 1);
                        S pb = at(paths.get(b), t - 1);
                        if (pa.equals(sb) && pb.equals(sa)) result.add(new Conflict<S>(a, b, pa, sa, t));
                    }
                }
            }
        }
        return result;
    }

    /** Entry of the low-level search: a state at a time. */
    private final class Step {
        final S state;
        final int time;
        final double g;
        final double f;
        final Step parent;
        final long order;

        Step(S state, int time, double g, double f, Step parent, long order) {
            this.state = state;
            this.time = time;
            this.g = g;
            this.f = f;
            this.parent = parent;
            this.order = order;
        }
    }

    /**
     * Low level: A* in space and time for one agent under the constraints, or null if it can't reach its goal.
     */
    List<S> plan(int agent, List<Constraint<S>> constraints) {
        S goal = goals.get(agent);
        Distances<S> d = distances.get(agent);
        if (d.to(starts.get(agent)) < 0) return null;
        // Forbidden (state, time) and (from, to, time, "edge") keys
        Set<Object> vertexKeys = new HashSet<Object>();
        // States forbidden from a time on (target reasoning)
        final Map<S, Integer> forbiddenFrom = new HashMap<S, Integer>();
        int lastGoalConstraint = -1;
        int maxTime = 0;
        for (Constraint<S> c : constraints) {
            if (c.agent != agent) continue;
            maxTime = Math.max(maxTime, c.time);
            if (c.arrivesAfter) {
                lastGoalConstraint = Math.max(lastGoalConstraint, c.time);
            } else if (c.fromTimeOn) {
                Integer known = forbiddenFrom.get(c.state);
                if (known == null || c.time < known) forbiddenFrom.put(c.state, c.time);
                // The agent can't stay at its goal: no path
                if (c.state.equals(goal)) return null;
            } else if (c.from == null) {
                vertexKeys.add(java.util.Arrays.asList(c.state, c.time));
                if (c.state.equals(goal)) lastGoalConstraint = Math.max(lastGoalConstraint, c.time);
            } else {
                vertexKeys.add(java.util.Arrays.asList(c.from, c.state, c.time, "edge"));
            }
        }
        PriorityQueue<Step> open = new PriorityQueue<Step>(11, new java.util.Comparator<Step>() {
            @Override
            public int compare(Step a, Step b) {
                int c = Double.compare(a.f, b.f);
                if (c != 0) return c;
                // Prefer later times (deeper) on ties, then the order of insertion
                c = Integer.compare(b.time, a.time);
                return c != 0 ? c : Long.compare(a.order, b.order);
            }
        });
        // After the last constraint time, time doesn't matter: states are merged with time maxTime + 1
        Map<Object, Double> best = new HashMap<Object, Double>();
        long order = 0;
        Step root = new Step(starts.get(agent), 0, 0, d.to(starts.get(agent)), null, order++);
        if (vertexKeys.contains(java.util.Arrays.asList(root.state, 0))) return null;
        open.add(root);
        Set<Object> closed = new HashSet<Object>();
        while (!open.isEmpty()) {
            Step s = open.poll();
            Object key = java.util.Arrays.asList(s.state, Math.min(s.time, maxTime + 1));
            if (closed.contains(key)) continue;
            closed.add(key);
            if (s.state.equals(goal) && s.time > lastGoalConstraint) {
                List<S> path = new ArrayList<S>();
                for (Step x = s; x != null; x = x.parent) path.add(x.state);
                Collections.reverse(path);
                return path;
            }
            List<S> options = new ArrayList<S>();
            options.add(s.state);
            for (S n : moves.apply(s.state)) options.add(n);
            int t = s.time + 1;
            for (S next : options) {
                int h = d.to(next);
                if (h < 0) continue;
                if (vertexKeys.contains(java.util.Arrays.asList(next, t))) continue;
                Integer from = forbiddenFrom.get(next);
                if (from != null && t >= from) continue;
                if (!next.equals(s.state) && vertexKeys.contains(java.util.Arrays.asList(s.state, next, t, "edge"))) continue;
                double g = s.g + 1;
                Object k = java.util.Arrays.asList(next, Math.min(t, maxTime + 1));
                if (closed.contains(k)) continue;
                Double known = best.get(k);
                if (known != null && known <= g) continue;
                best.put(k, g);
                open.add(new Step(next, t, g, g + h, s, order++));
            }
        }
        return null;
    }

    /**
     * Iterator of the nodes of the constraint tree, in the order they are expanded.
     */
    public class TreeIterator implements Iterator<TreeNode> {
        private final PriorityQueue<TreeNode> open = new PriorityQueue<TreeNode>(11, new java.util.Comparator<TreeNode>() {
            @Override
            public int compare(TreeNode a, TreeNode b) {
                int c = Double.compare(a.cost, b.cost);
                if (c != 0) return c;
                c = Integer.compare(a.conflicts, b.conflicts);
                // Then the newest node: among equal nodes, go deeper first
                return c != 0 ? c : Long.compare(b.order, a.order);
            }
        });
        private long order;
        private TreeNode next;
        private TreeNode solution;
        private int generated;

        TreeIterator() {
            List<List<S>> paths = new ArrayList<List<S>>();
            for (int a = 0; a < starts.size(); a++) {
                List<S> p = plan(a, Collections.<Constraint<S>>emptyList());
                if (p == null) return;
                paths.add(p);
            }
            open.add(new TreeNode(null, null, paths, order++));
            generated = 1;
        }

        @Override
        public boolean hasNext() {
            if (next == null && solution == null && !open.isEmpty()) next = expand();
            return next != null;
        }

        @Override
        public TreeNode next() {
            if (!hasNext()) throw new NoSuchElementException();
            TreeNode n = next;
            next = null;
            return n;
        }

        @Override
        public void remove() {
            throw new UnsupportedOperationException();
        }

        private TreeNode expand() {
            TreeNode node = open.poll();
            if (node.isSolution()) {
                solution = node;
                return node;
            }
            Conflict<S> c = node.conflict;
            List<Constraint<S>> base = node.getConstraints();
            // Target conflict: an agent that has already arrived at its goal is in the way of the other one.
            // Either it arrives later, or (as it stays at its goal from then on) the other one never goes there again.
            int finished = -1;
            if (c.from == null) {
                for (int a : new int[]{c.first, c.second}) {
                    if (goals.get(a).equals(c.state) && node.paths.get(a).size() - 1 <= c.time) finished = a;
                }
            }
            for (int side = 0; side < 2; side++) {
                int agent = side == 0 ? c.first : c.second;
                Constraint<S> constraint;
                if (finished >= 0) {
                    // The finished agent arrives later, or the other one never goes there from now on
                    constraint = agent == finished ? new Constraint<S>(agent, null, c.state, c.time, false, true)
                            : new Constraint<S>(agent, null, c.state, c.time, true, false);
                } else if (c.from == null) {
                    constraint = new Constraint<S>(agent, null, c.state, c.time);
                } else if (side == 0) {
                    // The first agent moves from c.from to c.state
                    constraint = new Constraint<S>(agent, c.from, c.state, c.time);
                } else {
                    constraint = new Constraint<S>(agent, c.state, c.from, c.time);
                }
                List<Constraint<S>> all = new ArrayList<Constraint<S>>(base);
                all.add(constraint);
                List<S> path = plan(agent, all);
                if (path == null) continue;
                List<List<S>> paths = new ArrayList<List<S>>(node.paths);
                paths.set(agent, path);
                open.add(new TreeNode(node, constraint, paths, order++));
                generated++;
            }
            return node;
        }

        /** @return the solution, once returned by the iterator, or null */
        public TreeNode getSolution() {
            return solution;
        }

        /** @return number of nodes of the constraint tree created */
        public int getGenerated() {
            return generated;
        }
    }

    @Override
    public TreeIterator iterator() {
        return new TreeIterator();
    }

    /**
     * Runs the search until it finds a solution or no node is left.
     *
     * @return the node with the solution (its paths), or null if there is none
     */
    public TreeNode solve() {
        TreeIterator it = iterator();
        while (it.hasNext()) it.next();
        return it.getSolution();
    }
}
