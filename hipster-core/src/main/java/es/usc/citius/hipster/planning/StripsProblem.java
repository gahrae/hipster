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

package es.usc.citius.hipster.planning;

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.CostFunction;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * <p>
 * A classical (STRIPS) planning problem: a set of facts, an initial state (the facts that are true), a goal
 * (facts that must be true) and ground actions with preconditions, add and delete lists and a cost. It is
 * written with action schemas whose parameters range over typed objects, and grounded by
 * {@link Builder#build()}:
 * </p>
 *
 * <pre class="prettyprint">
 * {@code
 * StripsProblem blocks = StripsProblem.builder()
 *     .objectsOfType("block", "a", "b", "c")
 *     .init("ontable(a)", "ontable(b)", "on(c,a)", "clear(b)", "clear(c)", "handempty")
 *     .goal("on(a,b)", "on(b,c)")
 *     .action("pickup(?x - block)")
 *         .pre("clear(?x)", "ontable(?x)", "handempty")
 *         .add("holding(?x)")
 *         .del("clear(?x)", "ontable(?x)", "handempty")
 *     .action("stack(?x - block, ?y - block)")
 *         .pre("holding(?x)", "clear(?y)", "?x != ?y")
 *         .add("on(?x,?y)", "clear(?x)", "handempty")
 *         .del("holding(?x)", "clear(?y)")
 *     // ... putdown and unstack
 *     .build();
 * SearchProblem<StripsAction, StripsState, WeightedNode<StripsAction, StripsState, Double>> p =
 *     blocks.searchProblem(StripsHeuristic.FF);
 * WeightedNode<StripsAction, StripsState, Double> goal =
 *     Hipster.createGreedyBestFirstSearch(p).search(blocks.<WeightedNode<StripsAction, StripsState, Double>>goalTest()).getGoalNode();
 * }
 * </pre>
 *
 * <p>
 * Facts are written {@code name(arg1,arg2)} or {@code name}; parameters start with {@code ?}. A precondition
 * {@code ?x != ?y} skips the groundings where both parameters are the same object. Parameters without a type
 * range over every object. Grounding keeps only the actions whose preconditions can all become true
 * (relaxed reachability from the initial state), in the order of the schemas and, within a schema, of the
 * objects. That is also the order of the successors of a state.
 * </p>
 */
public final class StripsProblem {
    private final List<String> facts;
    private final Map<String, Integer> factIds;
    private final List<StripsAction> actions;
    private final StripsState initial;
    private final int[] goal;
    // For each fact, the actions that have it as a precondition (for the relaxed heuristics)
    private final int[][] consumers;

    private StripsProblem(List<String> facts, Map<String, Integer> factIds, List<StripsAction> actions,
                          Set<Integer> init, int[] goal) {
        this.facts = facts;
        this.factIds = factIds;
        this.actions = actions;
        this.goal = goal;
        long[] bits = new long[(facts.size() + 63) / 64 + 1];
        for (int f : init) bits[f >>> 6] |= 1L << (f & 63);
        this.initial = new StripsState(this, bits);
        List<List<Integer>> c = new ArrayList<List<Integer>>();
        for (int f = 0; f < facts.size(); f++) c.add(new ArrayList<Integer>());
        for (int a = 0; a < actions.size(); a++) {
            for (int p : actions.get(a).preconditions()) c.get(p).add(a);
        }
        consumers = new int[facts.size()][];
        for (int f = 0; f < facts.size(); f++) {
            consumers[f] = new int[c.get(f).size()];
            for (int i = 0; i < consumers[f].length; i++) consumers[f][i] = c.get(f).get(i);
        }
    }

    /**
     * Reads a problem written as text, one item per line (lines starting with {@code #} are comments):
     *
     * <pre>
     * objects block: a b c          # or "objects a b c" for untyped objects
     * init clear(b) clear(c) on(c,a) ontable(a) ontable(b) handempty
     * goal on(a,b) on(b,c)
     * action stack(?x - block, ?y - block)
     *   pre holding(?x) clear(?y) ?x != ?y
     *   add on(?x,?y) clear(?x) handempty
     *   del holding(?x) clear(?y)
     *   cost 1                      # optional
     * </pre>
     *
     * Facts are separated by spaces; the {@code pre}, {@code add}, {@code del} and {@code cost} lines belong
     * to the last action.
     *
     * @throws IllegalArgumentException with the line and the reason, if the text is not valid
     */
    public static StripsProblem parse(String text) {
        Builder builder = builder();
        ActionSchema action = null;
        String[] lines = text.split("\r?\n");
        java.util.regex.Pattern token = java.util.regex.Pattern.compile(
                "\\?[A-Za-z0-9_-]+\\s*!=\\s*\\?[A-Za-z0-9_-]+|[A-Za-z][A-Za-z0-9_-]*(\\s*\\([^)]*\\))?|\\S+");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash);
            line = line.trim();
            if (line.isEmpty() || line.equals("planning")) continue;
            String keyword = line.split("\\s+")[0];
            String rest = line.substring(keyword.length()).trim();
            List<String> items = new ArrayList<String>();
            java.util.regex.Matcher m = token.matcher(rest);
            while (m.find()) items.add(m.group().replaceAll("\\s+", ""));
            String[] facts = items.toArray(new String[0]);
            try {
                if (keyword.equals("objects")) {
                    int colon = rest.indexOf(':');
                    if (colon >= 0) {
                        String type = rest.substring(0, colon).trim();
                        String names = rest.substring(colon + 1).trim();
                        if (names.isEmpty()) throw new IllegalArgumentException("no objects of type " + type);
                        builder.objectsOfType(type, names.split("\\s+"));
                    } else {
                        builder.objects(rest.split("\\s+"));
                    }
                } else if (keyword.equals("init")) {
                    builder.init(facts);
                } else if (keyword.equals("goal")) {
                    builder.goal(facts);
                } else if (keyword.equals("action")) {
                    action = builder.action(rest);
                } else if (keyword.equals("pre") || keyword.equals("add") || keyword.equals("del") || keyword.equals("cost")) {
                    if (action == null) throw new IllegalArgumentException("'" + keyword + "' before the first action");
                    if (keyword.equals("pre")) action.pre(facts);
                    else if (keyword.equals("add")) action.add(facts);
                    else if (keyword.equals("del")) action.del(facts);
                    else action.cost(Double.parseDouble(rest));
                } else {
                    throw new IllegalArgumentException("unknown line '" + keyword
                            + "': lines start with objects, init, goal, action, pre, add, del or cost");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": invalid cost '" + rest + "'");
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Line " + (i + 1) + ": " + e.getMessage());
            }
        }
        return builder.build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public int factCount() {
        return facts.size();
    }

    /**
     * @return the fact with this number, like {@code on(a,b)}
     */
    public String fact(int id) {
        return facts.get(id);
    }

    /**
     * @return the number of a fact, or null if the problem doesn't have it
     */
    public Integer factId(String fact) {
        return factIds.get(normalize(fact));
    }

    public List<String> getFacts() {
        return Collections.unmodifiableList(facts);
    }

    /**
     * @return the ground actions, in the order they are tried
     */
    public List<StripsAction> getActions() {
        return Collections.unmodifiableList(actions);
    }

    public StripsState getInitialState() {
        return initial;
    }

    /**
     * @return the goal facts
     */
    public List<String> getGoal() {
        List<String> g = new ArrayList<String>();
        for (int f : goal) g.add(facts.get(f));
        return g;
    }

    public boolean isGoal(StripsState state) {
        for (int f : goal) {
            if (!state.has(f)) return false;
        }
        return true;
    }

    /**
     * @return a goal test for {@link es.usc.citius.hipster.algorithm.Algorithm#search(Predicate)}
     */
    public <N extends Node<?, StripsState, N>> Predicate<N> goalTest() {
        return new Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return isGoal(node.state());
            }
        };
    }

    /**
     * @return the actions applicable in each state, with the states they lead to
     */
    public TransitionFunction<StripsAction, StripsState> transitionFunction() {
        return new TransitionFunction<StripsAction, StripsState>() {
            @Override
            public Iterable<Transition<StripsAction, StripsState>> transitionsFrom(StripsState state) {
                List<Transition<StripsAction, StripsState>> result = new ArrayList<Transition<StripsAction, StripsState>>();
                for (StripsAction a : actions) {
                    if (a.isApplicable(state)) result.add(Transition.create(state, a, a.apply(state)));
                }
                return result;
            }
        };
    }

    /**
     * @return the cost of each action
     */
    public CostFunction<StripsAction, StripsState, Double> costFunction() {
        return new CostFunction<StripsAction, StripsState, Double>() {
            @Override
            public Double evaluate(Transition<StripsAction, StripsState> transition) {
                return transition.getAction().getCost();
            }
        };
    }

    /**
     * @return the search problem from the initial state, with the given heuristic
     */
    public SearchProblem<StripsAction, StripsState, WeightedNode<StripsAction, StripsState, Double>> searchProblem(
            StripsHeuristic heuristic) {
        return ProblemBuilder.create()
                .initialState(initial)
                .defineProblemWithExplicitActions()
                .useTransitionFunction(transitionFunction())
                .useCostFunction(costFunction())
                .useHeuristicFunction(heuristic(heuristic))
                .build();
    }

    /**
     * @return true if the plan can be applied from the initial state, action after action, and reaches the goal
     */
    public boolean isValidPlan(List<StripsAction> plan) {
        StripsState state = initial;
        for (StripsAction a : plan) {
            if (!a.isApplicable(state)) return false;
            state = a.apply(state);
        }
        return isGoal(state);
    }

    /**
     * @return the heuristic function; dead ends (states from which the relaxed problem can't reach the goal)
     * estimate {@link Double#POSITIVE_INFINITY}
     */
    public HeuristicFunction<StripsState, Double> heuristic(final StripsHeuristic kind) {
        return new HeuristicFunction<StripsState, Double>() {
            @Override
            public Double estimate(StripsState state) {
                return StripsProblem.this.estimate(state, kind);
            }
        };
    }

    /**
     * @return the estimate of a state with one of the heuristics
     */
    public double estimate(StripsState state, StripsHeuristic kind) {
        switch (kind) {
            case NONE:
                return 0;
            case GOAL_COUNT: {
                int n = 0;
                for (int f : goal) if (!state.has(f)) n++;
                return n;
            }
            case MAX:
                return relaxed(state, true, false);
            case ADD:
                return relaxed(state, false, false);
            default:
                return relaxed(state, false, true);
        }
    }

    /**
     * Costs of the facts in the delete relaxation (generalised Dijkstra), then h_max, h_add or h_FF.
     */
    private double relaxed(StripsState state, final boolean max, boolean ff) {
        final double[] cost = new double[facts.size()];
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        int[] supporter = new int[facts.size()];
        Arrays.fill(supporter, -1);
        int[] missing = new int[actions.size()];
        double[] value = new double[actions.size()];
        PriorityQueue<double[]> queue = new PriorityQueue<double[]>(11, new java.util.Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(a[0], b[0]);
            }
        });
        for (int f = 0; f < facts.size(); f++) {
            if (state.has(f)) {
                cost[f] = 0;
                queue.add(new double[]{0, f});
            }
        }
        for (int a = 0; a < actions.size(); a++) {
            missing[a] = actions.get(a).preconditions().length;
            if (missing[a] == 0) reach(a, 0, cost, supporter, queue);
        }
        boolean[] done = new boolean[facts.size()];
        while (!queue.isEmpty()) {
            double[] top = queue.poll();
            int f = (int) top[1];
            if (done[f] || top[0] > cost[f]) continue;
            done[f] = true;
            for (int a : consumers[f]) {
                value[a] = max ? Math.max(value[a], cost[f]) : value[a] + cost[f];
                if (--missing[a] == 0) reach(a, value[a], cost, supporter, queue);
            }
        }
        if (!ff) {
            double h = 0;
            for (int g : goal) h = max ? Math.max(h, cost[g]) : h + cost[g];
            return h;
        }
        // Relaxed plan: the best supporters of the goals and, recursively, of their preconditions
        boolean[] inPlan = new boolean[actions.size()];
        boolean[] seen = new boolean[facts.size()];
        List<Integer> stack = new ArrayList<Integer>();
        double h = 0;
        for (int g : goal) {
            if (cost[g] == Double.POSITIVE_INFINITY) return Double.POSITIVE_INFINITY;
            stack.add(g);
        }
        while (!stack.isEmpty()) {
            int f = stack.remove(stack.size() - 1);
            if (seen[f] || state.has(f)) continue;
            seen[f] = true;
            int a = supporter[f];
            if (!inPlan[a]) {
                inPlan[a] = true;
                h += actions.get(a).getCost();
                for (int p : actions.get(a).preconditions()) stack.add(p);
            }
        }
        return h;
    }

    private void reach(int a, double preconditionCost, double[] cost, int[] supporter, PriorityQueue<double[]> queue) {
        double c = preconditionCost + actions.get(a).getCost();
        for (int f : actions.get(a).addList()) {
            if (c < cost[f]) {
                cost[f] = c;
                supporter[f] = a;
                queue.add(new double[]{c, f});
            }
        }
    }

    /** Removes spaces: "on(a, b)" becomes "on(a,b)", and "handempty()" becomes "handempty". */
    static String normalize(String fact) {
        String s = fact.replaceAll("\\s+", "");
        if (s.endsWith("()")) s = s.substring(0, s.length() - 2);
        return s;
    }

    /**
     * Builder of a {@link StripsProblem}: objects, initial facts, goal facts and action schemas.
     */
    public static final class Builder {
        private final Map<String, List<String>> objectsByType = new LinkedHashMap<String, List<String>>();
        private final List<String> allObjects = new ArrayList<String>();
        private final List<String> init = new ArrayList<String>();
        private final List<String> goals = new ArrayList<String>();
        private final List<ActionSchema> schemas = new ArrayList<ActionSchema>();

        private Builder() {
        }

        /**
         * Adds objects without a type (parameters without a type range over every object).
         */
        public Builder objects(String... names) {
            return objectsOfType("object", names);
        }

        /**
         * Adds objects of a type.
         *
         * @param type name of the type
         * @param names objects
         */
        public Builder objectsOfType(String type, String... names) {
            List<String> list = objectsByType.get(type);
            if (list == null) {
                list = new ArrayList<String>();
                objectsByType.put(type, list);
            }
            for (String n : names) {
                if (!list.contains(n)) list.add(n);
                if (!allObjects.contains(n)) allObjects.add(n);
            }
            return this;
        }

        /** Facts true in the initial state. */
        public Builder init(String... facts) {
            for (String f : facts) init.add(normalize(f));
            return this;
        }

        /** Facts that must be true in a goal state. */
        public Builder goal(String... facts) {
            for (String f : facts) goals.add(normalize(f));
            return this;
        }

        /**
         * Starts an action schema, like {@code stack(?x - block, ?y - block)} or {@code move(?from, ?to)}.
         */
        public ActionSchema action(String signature) {
            ActionSchema s = new ActionSchema(this, signature);
            schemas.add(s);
            return s;
        }

        /**
         * Grounds the schemas and builds the problem.
         *
         * @throws IllegalArgumentException if a fact or a schema is malformed, or a type has no objects
         */
        public StripsProblem build() {
            Map<String, Integer> ids = new HashMap<String, Integer>();
            List<String> facts = new ArrayList<String>();
            Set<Integer> initIds = new LinkedHashSet<Integer>();
            for (String f : init) initIds.add(intern(f, ids, facts));
            int[] goalIds = new int[goals.size()];
            for (int i = 0; i < goals.size(); i++) goalIds[i] = intern(goals.get(i), ids, facts);
            // Ground every schema, then keep the actions reachable in the delete relaxation
            List<StripsAction> ground = new ArrayList<StripsAction>();
            for (ActionSchema s : schemas) s.ground(this, ids, facts, ground);
            Set<Integer> reached = new LinkedHashSet<Integer>(initIds);
            boolean[] usable = new boolean[ground.size()];
            boolean changed = true;
            while (changed) {
                changed = false;
                for (int a = 0; a < ground.size(); a++) {
                    if (usable[a]) continue;
                    boolean ok = true;
                    for (int p : ground.get(a).preconditions()) {
                        if (!reached.contains(p)) {
                            ok = false;
                            break;
                        }
                    }
                    if (ok) {
                        usable[a] = true;
                        changed = true;
                        for (int f : ground.get(a).addList()) reached.add(f);
                    }
                }
            }
            List<StripsAction> actions = new ArrayList<StripsAction>();
            for (int a = 0; a < ground.size(); a++) if (usable[a]) actions.add(ground.get(a));
            return new StripsProblem(facts, ids, actions, initIds, goalIds);
        }

        static int intern(String fact, Map<String, Integer> ids, List<String> facts) {
            String f = normalize(fact);
            if (!f.matches("[A-Za-z][A-Za-z0-9_-]*(\\([A-Za-z0-9_-]+(,[A-Za-z0-9_-]+)*\\))?")) {
                throw new IllegalArgumentException("Invalid fact '" + fact + "': write name or name(arg1,arg2)");
            }
            Integer id = ids.get(f);
            if (id == null) {
                id = facts.size();
                facts.add(f);
                ids.put(f, id);
            }
            return id;
        }

        List<String> objectsOf(String type) {
            if (type == null) return allObjects;
            List<String> list = objectsByType.get(type);
            if (list == null || list.isEmpty()) throw new IllegalArgumentException("No objects of type '" + type + "'");
            return list;
        }
    }

    /**
     * An action schema: its parameters, preconditions, add and delete lists, and cost.
     */
    public static final class ActionSchema {
        private final Builder builder;
        private final String name;
        private final List<String> parameters = new ArrayList<String>();
        private final List<String> types = new ArrayList<String>();
        private final List<String> pre = new ArrayList<String>();
        private final List<String[]> different = new ArrayList<String[]>();
        private final List<String> add = new ArrayList<String>();
        private final List<String> del = new ArrayList<String>();
        private double cost = 1;

        ActionSchema(Builder builder, String signature) {
            this.builder = builder;
            String s = signature.trim();
            int open = s.indexOf('(');
            if (open < 0) {
                name = s;
            } else {
                if (!s.endsWith(")")) throw new IllegalArgumentException("Invalid action '" + signature + "'");
                name = s.substring(0, open).trim();
                String inside = s.substring(open + 1, s.length() - 1).trim();
                if (!inside.isEmpty()) {
                    for (String p : inside.split(",")) {
                        String[] parts = p.trim().split("\\s*-\\s*");
                        String param = parts[0].trim();
                        if (!param.startsWith("?") || param.length() < 2 || parts.length > 2) {
                            throw new IllegalArgumentException("Invalid parameter '" + p.trim() + "' in '" + signature
                                    + "': write ?name or ?name - type");
                        }
                        parameters.add(param);
                        types.add(parts.length == 2 ? parts[1].trim() : null);
                    }
                }
            }
            if (!name.matches("[A-Za-z][A-Za-z0-9_-]*")) throw new IllegalArgumentException("Invalid action name '" + name + "'");
        }

        /** Preconditions: facts, or {@code ?x != ?y}. */
        public ActionSchema pre(String... facts) {
            for (String f : facts) {
                if (f.contains("!=")) {
                    String[] parts = f.split("!=");
                    different.add(new String[]{parts[0].trim(), parts[1].trim()});
                } else {
                    pre.add(normalize(f));
                }
            }
            return this;
        }

        /** Facts the action makes true. */
        public ActionSchema add(String... facts) {
            for (String f : facts) add.add(normalize(f));
            return this;
        }

        /** Facts the action makes false. */
        public ActionSchema del(String... facts) {
            for (String f : facts) del.add(normalize(f));
            return this;
        }

        /** Cost of the action (1 by default). */
        public ActionSchema cost(double cost) {
            if (cost < 0) throw new IllegalArgumentException("Action costs can't be negative");
            this.cost = cost;
            return this;
        }

        /** Starts another action schema. */
        public ActionSchema action(String signature) {
            return builder.action(signature);
        }

        /** Grounds the schemas and builds the problem (see {@link Builder#build()}). */
        public StripsProblem build() {
            return builder.build();
        }

        void ground(Builder b, Map<String, Integer> ids, List<String> facts, List<StripsAction> out) {
            // Constants are allowed in the facts and in "!=", unknown parameters are not
            for (String[] d : different) {
                for (String x : d) {
                    if (x.startsWith("?") && !parameters.contains(x)) {
                        throw new IllegalArgumentException("Unknown parameter " + x + " in action " + name);
                    }
                }
            }
            for (List<String> list : Arrays.asList(pre, add, del)) {
                for (String f : list) {
                    for (String token : f.split("[(),]")) {
                        if (token.startsWith("?") && !parameters.contains(token)) {
                            throw new IllegalArgumentException("Unknown parameter " + token + " in action " + name);
                        }
                    }
                }
            }
            List<List<String>> domains = new ArrayList<List<String>>();
            for (String t : types) domains.add(b.objectsOf(t));
            int[] index = new int[parameters.size()];
            String[] values = new String[parameters.size()];
            while (true) {
                boolean empty = false;
                for (int i = 0; i < index.length; i++) {
                    if (domains.get(i).isEmpty()) empty = true;
                    else values[i] = domains.get(i).get(index[i]);
                }
                if (empty) return;
                if (allDifferent(values)) out.add(instance(values, ids, facts));
                // Next combination (the last parameter changes fastest)
                int i = index.length - 1;
                while (i >= 0) {
                    index[i]++;
                    if (index[i] < domains.get(i).size()) break;
                    index[i] = 0;
                    i--;
                }
                if (i < 0) return;
            }
        }

        private String value(String token, String[] values) {
            int i = parameters.indexOf(token);
            return i >= 0 ? values[i] : token;
        }

        private boolean allDifferent(String[] values) {
            for (String[] d : different) {
                if (value(d[0], values).equals(value(d[1], values))) return false;
            }
            return true;
        }

        private String substitute(String fact, String[] values) {
            int open = fact.indexOf('(');
            if (open < 0) return fact;
            String[] args = fact.substring(open + 1, fact.length() - 1).split(",");
            StringBuilder sb = new StringBuilder(fact.substring(0, open)).append('(');
            for (int i = 0; i < args.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(value(args[i], values));
            }
            return sb.append(')').toString();
        }

        private int[] ids(List<String> list, String[] values, Map<String, Integer> ids, List<String> facts) {
            Set<Integer> set = new LinkedHashSet<Integer>();
            for (String f : list) set.add(Builder.intern(substitute(f, values), ids, facts));
            int[] result = new int[set.size()];
            int i = 0;
            for (int f : set) result[i++] = f;
            return result;
        }

        private StripsAction instance(String[] values, Map<String, Integer> ids, List<String> facts) {
            StringBuilder n = new StringBuilder(name);
            if (values.length > 0) {
                n.append('(');
                for (int i = 0; i < values.length; i++) {
                    if (i > 0) n.append(',');
                    n.append(values[i]);
                }
                n.append(')');
            }
            int[] p = ids(pre, values, ids, facts);
            int[] a = ids(add, values, ids, facts);
            int[] d = ids(del, values, ids, facts);
            return new StripsAction(n.toString(), p, a, d, cost);
        }
    }
}
