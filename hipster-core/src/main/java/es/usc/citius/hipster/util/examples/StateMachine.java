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

import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.TransitionFunction;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.ProblemBuilder;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.util.Predicate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * <p>
 * A search problem written in a small text notation: integer state variables, a start, a goal condition,
 * actions with a precondition and effects, and an optional heuristic. It is the notation of the "state
 * machine" problems of the Hipster problem designer, and a quick way to try a problem formulation without
 * writing its classes:
 * </p>
 *
 * <pre>
 * # Water jugs: measure 4 litres with a 3-litre and a 5-litre jug.
 * var small 0..3
 * var big 0..5
 * start small=0 big=0
 * goal big == 4
 * action fill_small: small &lt; 3 -&gt; small = 3
 * action pour_small_big: small &gt; 0 &amp;&amp; big &lt; 5 -&gt; big = min(5, big + small), small = small - min(small, 5 - big)
 * heuristic abs(big - 4) &gt; 0
 * </pre>
 *
 * <ul>
 *     <li>{@code var NAME LOW..HIGH}: an integer variable. {@code var NAME[FIRST..LAST] LOW..HIGH}: an array.</li>
 *     <li>{@code start NAME=VALUE ...}: the initial value of every variable; for an array {@code p=[3,1,2]}, or
 *     {@code p=0} for all its elements.</li>
 *     <li>{@code goal CONDITION}: the goal test.</li>
 *     <li>{@code action NAME(P in A..B, Q in C..D) cost EXPRESSION: CONDITION -> EFFECTS}: the parameters and
 *     the cost are optional. The action is tried for every value of its parameters (the first one changes
 *     slowest) and applies when the condition holds. Effects are assignments separated by commas
 *     ({@code x = EXPRESSION} or {@code p[i] = EXPRESSION}), or {@code for I in A..B: p[I] = EXPRESSION}; every
 *     right-hand side is computed with the values before the action. An action whose result leaves a
 *     variable out of its range doesn't apply.</li>
 *     <li>{@code cost EXPRESSION}: the cost of the actions without their own cost (1 by default).</li>
 *     <li>{@code heuristic EXPRESSION}: the estimate of the cost to the goal (0 by default).</li>
 * </ul>
 *
 * <p>
 * Expressions use integers, {@code true} and {@code false} (1 and 0), the variables, the parameters,
 * {@code + - * / %} (integer division), comparisons ({@code == != < <= > >=}), {@code && || !}, parentheses,
 * {@code min(...)}, {@code max(...)}, {@code abs(x)}, and {@code sum}, {@code count}, {@code all} and
 * {@code any} over a range: {@code count(i in 1..4: p[i] == i)}. Lines starting with {@code #} are comments.
 * </p>
 */
public final class StateMachine {

    /** A state: the values of the variables (arrays flattened, in the order they were declared). */
    public static final class State {
        private final StateMachine machine;
        private final int[] values;
        private final int hash;

        State(StateMachine machine, int[] values) {
            this.machine = machine;
            this.values = values;
            this.hash = Arrays.hashCode(values);
        }

        /** @return the value of a variable */
        public int get(String variable) {
            Variable v = machine.variable(variable);
            if (v.array) throw new IllegalArgumentException(variable + " is an array");
            return values[v.offset];
        }

        /** @return the value of an element of an array */
        public int get(String array, int index) {
            Variable v = machine.variable(array);
            return values[v.slot(index, 0)];
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof State && hash == ((State) o).hash && Arrays.equals(values, ((State) o).values);
        }

        @Override
        public int hashCode() {
            return hash;
        }

        /** @return the variables and their values, like {@code small=0 big=3 p=[1,2,3]} */
        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            for (Variable v : machine.variables) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(v.name).append('=');
                if (v.array) {
                    sb.append('[');
                    for (int i = 0; i < v.length(); i++) {
                        if (i > 0) sb.append(',');
                        sb.append(values[v.offset + i]);
                    }
                    sb.append(']');
                } else {
                    sb.append(values[v.offset]);
                }
            }
            return sb.toString();
        }
    }

    /** An action applied with the values of its parameters, and its cost. */
    public static final class Move {
        private final String label;
        private final double cost;

        Move(String label, double cost) {
            this.label = label;
            this.cost = cost;
        }

        public double getCost() {
            return cost;
        }

        /** @return the name of the action with its parameters, like {@code move(2,1)} */
        @Override
        public String toString() {
            return label;
        }
    }

    private static final class Variable {
        final String name;
        final boolean array;
        final int first;
        final int last;
        final int low;
        final int high;
        final int offset;

        Variable(String name, boolean array, int first, int last, int low, int high, int offset) {
            this.name = name;
            this.array = array;
            this.first = first;
            this.last = last;
            this.low = low;
            this.high = high;
            this.offset = offset;
        }

        int length() {
            return array ? last - first + 1 : 1;
        }

        int slot(int index, int line) {
            if (index < first || index > last) {
                throw new IllegalArgumentException((line > 0 ? "Line " + line + ": " : "") + "index " + index
                        + " is out of the range of " + name + " (" + first + ".." + last + ")");
            }
            return offset + index - first;
        }
    }

    /** Values while evaluating: the state and the local variables (parameters, loop and aggregate variables). */
    private static final class Env {
        final int[] state;
        final int[] locals;

        Env(int[] state, int locals) {
            this.state = state;
            this.locals = new int[locals];
        }
    }

    private interface Expr {
        int eval(Env env);
    }

    private static final class Range {
        final Expr from;
        final Expr to;
        final int slot;

        Range(Expr from, Expr to, int slot) {
            this.from = from;
            this.to = to;
            this.slot = slot;
        }
    }

    private static final class Effect {
        final Range loop;
        final Variable target;
        final Expr index;
        final Expr value;
        final int line;

        Effect(Range loop, Variable target, Expr index, Expr value, int line) {
            this.loop = loop;
            this.target = target;
            this.index = index;
            this.value = value;
            this.line = line;
        }
    }

    private static final class Action {
        final String name;
        final List<Range> parameters = new ArrayList<Range>();
        Expr cost;
        Expr condition;
        final List<Effect> effects = new ArrayList<Effect>();
        int locals;
        int line;

        Action(String name) {
            this.name = name;
        }
    }

    private final List<Variable> variables = new ArrayList<Variable>();
    private final Map<String, Variable> byName = new HashMap<String, Variable>();
    private final List<Action> actions = new ArrayList<Action>();
    private int size;
    private int[] start;
    private Expr goal;
    private int goalLocals;
    private Expr heuristic;
    private int heuristicLocals;
    private Expr defaultCost;
    private int defaultCostLocals;

    private StateMachine() {
    }

    Variable variable(String name) {
        Variable v = byName.get(name);
        if (v == null) throw new IllegalArgumentException("Unknown variable " + name);
        return v;
    }

    /**
     * Reads a problem written in the notation of this class.
     *
     * @throws IllegalArgumentException with the line and the reason, if the text is not valid
     */
    public static StateMachine parse(String text) {
        StateMachine m = new StateMachine();
        String[] lines = text.split("\r?\n");
        List<String[]> startLines = new ArrayList<String[]>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash);
            line = line.trim();
            if (line.isEmpty() || line.equals("machine")) continue;
            int n = i + 1;
            try {
                String keyword = line.split("\\s+")[0];
                String rest = line.substring(keyword.length()).trim();
                if (keyword.equals("var")) {
                    m.declare(rest);
                } else if (keyword.equals("start")) {
                    startLines.add(new String[]{rest, String.valueOf(n)});
                } else if (keyword.equals("goal")) {
                    if (m.goal != null) throw new IllegalArgumentException("the goal is already defined");
                    Parser p = new Parser(m, rest, n);
                    m.goal = p.parseAll();
                    m.goalLocals = p.maxLocals;
                } else if (keyword.equals("heuristic")) {
                    Parser p = new Parser(m, rest, n);
                    m.heuristic = p.parseAll();
                    m.heuristicLocals = p.maxLocals;
                } else if (keyword.equals("cost")) {
                    Parser p = new Parser(m, rest, n);
                    m.defaultCost = p.parseAll();
                    m.defaultCostLocals = p.maxLocals;
                } else if (keyword.equals("action")) {
                    m.actions.add(new Parser(m, rest, n).parseAction());
                } else {
                    throw new IllegalArgumentException("unknown line '" + keyword
                            + "': lines start with var, start, goal, action, cost or heuristic");
                }
            } catch (IllegalArgumentException e) {
                String message = e.getMessage();
                throw new IllegalArgumentException(message.startsWith("Line ") ? message : "Line " + n + ": " + message);
            }
        }
        if (m.variables.isEmpty()) throw new IllegalArgumentException("No variables: add a line like \"var x 0..5\"");
        if (m.goal == null) throw new IllegalArgumentException("No goal: add a line like \"goal x == 5\"");
        if (m.actions.isEmpty()) throw new IllegalArgumentException("No actions: add a line like \"action inc: x < 5 -> x = x + 1\"");
        m.start = new int[m.size];
        boolean[] set = new boolean[m.size];
        for (String[] s : startLines) m.assignStart(s[0], Integer.parseInt(s[1]), set);
        for (Variable v : m.variables) {
            if (!set[v.offset]) throw new IllegalArgumentException("The start doesn't give a value to " + v.name);
        }
        return m;
    }

    private void declare(String rest) {
        // NAME LOW..HIGH or NAME[FIRST..LAST] LOW..HIGH
        java.util.regex.Matcher scalar = java.util.regex.Pattern
                .compile("([A-Za-z_][A-Za-z0-9_]*)\\s+(-?\\d+)\\s*\\.\\.\\s*(-?\\d+)").matcher(rest);
        java.util.regex.Matcher array = java.util.regex.Pattern
                .compile("([A-Za-z_][A-Za-z0-9_]*)\\s*\\[\\s*(-?\\d+)\\s*\\.\\.\\s*(-?\\d+)\\s*\\]\\s+(-?\\d+)\\s*\\.\\.\\s*(-?\\d+)")
                .matcher(rest);
        Variable v;
        if (array.matches()) {
            int first = Integer.parseInt(array.group(2));
            int last = Integer.parseInt(array.group(3));
            if (last < first) throw new IllegalArgumentException("the last index is lower than the first");
            v = new Variable(array.group(1), true, first, last, Integer.parseInt(array.group(4)),
                    Integer.parseInt(array.group(5)), size);
        } else if (scalar.matches()) {
            v = new Variable(scalar.group(1), false, 0, 0, Integer.parseInt(scalar.group(2)),
                    Integer.parseInt(scalar.group(3)), size);
        } else {
            throw new IllegalArgumentException("write \"var name 0..5\" or \"var name[1..4] 0..5\"");
        }
        if (v.high < v.low) throw new IllegalArgumentException("the range of " + v.name + " is empty");
        if (byName.containsKey(v.name) || Parser.RESERVED.contains(v.name)) {
            throw new IllegalArgumentException("the name " + v.name + " is already used");
        }
        variables.add(v);
        byName.put(v.name, v);
        size += v.length();
    }

    private void assignStart(String rest, int line, boolean[] set) {
        try {
            for (String item : rest.replaceAll("\\s*=\\s*", "=").replaceAll("\\s*,\\s*", ",").split("\\s+")) {
                if (item.isEmpty()) continue;
                int eq = item.indexOf('=');
                if (eq < 0) throw new IllegalArgumentException("write name=value");
                Variable v = variable(item.substring(0, eq));
                String value = item.substring(eq + 1);
                if (v.array && value.startsWith("[")) {
                    if (!value.endsWith("]")) throw new IllegalArgumentException("write " + v.name + "=[1,2,3]");
                    String[] parts = value.substring(1, value.length() - 1).split(",");
                    if (parts.length != v.length()) {
                        throw new IllegalArgumentException(v.name + " has " + v.length() + " elements, not " + parts.length);
                    }
                    for (int i = 0; i < parts.length; i++) setStart(v, v.offset + i, Integer.parseInt(parts[i].trim()), set);
                } else {
                    int x = Integer.parseInt(value);
                    for (int i = 0; i < v.length(); i++) setStart(v, v.offset + i, x, set);
                }
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Line " + line + ": invalid number in the start");
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Line " + line + ": " + e.getMessage());
        }
    }

    private void setStart(Variable v, int slot, int value, boolean[] set) {
        if (value < v.low || value > v.high) {
            throw new IllegalArgumentException("the start value " + value + " of " + v.name + " is out of its range ("
                    + v.low + ".." + v.high + ")");
        }
        start[slot] = value;
        set[slot] = true;
    }

    /** @return the initial state */
    public State getInitialState() {
        return new State(this, start.clone());
    }

    /** @return true if the state satisfies the goal condition */
    public boolean isGoal(State state) {
        return goal.eval(new Env(state.values, goalLocals)) != 0;
    }

    /** @return true if the problem has a heuristic */
    public boolean hasHeuristic() {
        return heuristic != null;
    }

    /** @return the estimate of the heuristic (0 without one) */
    public double estimate(State state) {
        return heuristic == null ? 0 : heuristic.eval(new Env(state.values, heuristicLocals));
    }

    /** @return the actions that apply to a state, with the states they lead to, in the order of the actions */
    public List<Transition<Move, State>> transitionsFrom(State state) {
        List<Transition<Move, State>> result = new ArrayList<Transition<Move, State>>();
        for (Action a : actions) {
            Env env = new Env(state.values, a.locals);
            expand(a, 0, env, state, result);
        }
        return result;
    }

    private void expand(Action a, int p, Env env, State from, List<Transition<Move, State>> out) {
        if (p < a.parameters.size()) {
            Range r = a.parameters.get(p);
            int low = r.from.eval(env);
            int high = r.to.eval(env);
            for (int v = low; v <= high; v++) {
                env.locals[r.slot] = v;
                expand(a, p + 1, env, from, out);
            }
            return;
        }
        if (a.condition.eval(env) == 0) return;
        int[] next = from.values.clone();
        for (Effect e : a.effects) {
            if (e.loop == null) {
                if (!assign(e, env, next)) return;
            } else {
                int low = e.loop.from.eval(env);
                int high = e.loop.to.eval(env);
                for (int v = low; v <= high; v++) {
                    env.locals[e.loop.slot] = v;
                    if (!assign(e, env, next)) return;
                }
            }
        }
        // The cost is computed with the values before the action
        double cost = a.cost != null ? a.cost.eval(env)
                : defaultCost != null ? defaultCost.eval(new Env(from.values, defaultCostLocals)) : 1;
        StringBuilder label = new StringBuilder(a.name);
        if (!a.parameters.isEmpty()) {
            label.append('(');
            for (int i = 0; i < a.parameters.size(); i++) {
                if (i > 0) label.append(',');
                label.append(env.locals[a.parameters.get(i).slot]);
            }
            label.append(')');
        }
        out.add(Transition.create(from, new Move(label.toString(), cost), new State(this, next)));
    }

    /** @return false if the value is out of the range of the variable (the action doesn't apply) */
    private boolean assign(Effect e, Env env, int[] next) {
        int slot = e.index == null ? e.target.offset : e.target.slot(e.index.eval(env), e.line);
        int value = e.value.eval(env);
        if (value < e.target.low || value > e.target.high) return false;
        next[slot] = value;
        return true;
    }

    /** @return the transitions of the problem */
    public TransitionFunction<Move, State> transitionFunction() {
        return new TransitionFunction<Move, State>() {
            @Override
            public Iterable<Transition<Move, State>> transitionsFrom(State state) {
                return StateMachine.this.transitionsFrom(state);
            }
        };
    }

    /** @return a goal test for {@link es.usc.citius.hipster.algorithm.Algorithm#search(Predicate)} */
    public <N extends Node<?, State, N>> Predicate<N> goalTest() {
        return new Predicate<N>() {
            @Override
            public boolean apply(N node) {
                return isGoal(node.state());
            }
        };
    }

    /**
     * @param useHeuristic whether the nodes estimate with the heuristic (otherwise 0)
     * @return the search problem from the initial state
     */
    public SearchProblem<Move, State, WeightedNode<Move, State, Double>> searchProblem(boolean useHeuristic) {
        final boolean h = useHeuristic;
        return ProblemBuilder.create()
                .initialState(getInitialState())
                .defineProblemWithExplicitActions()
                .useTransitionFunction(transitionFunction())
                .useCostFunction(t -> t.getAction().getCost())
                .useHeuristicFunction(state -> h ? estimate(state) : 0d)
                .build();
    }

    /** Recursive descent parser of one line. */
    private static final class Parser {
        static final List<String> RESERVED = Arrays.asList("min", "max", "abs", "sum", "count", "all", "any", "true",
                "false", "in", "for", "cost");
        private final StateMachine m;
        private final String text;
        private final int line;
        private int pos;
        private final List<String> scope = new ArrayList<String>();
        private final List<Integer> slots = new ArrayList<Integer>();
        int maxLocals;

        Parser(StateMachine m, String text, int line) {
            this.m = m;
            this.text = text;
            this.line = line;
        }

        private IllegalArgumentException error(String message) {
            return new IllegalArgumentException("Line " + line + ": " + message);
        }

        private void skip() {
            while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
        }

        private boolean peek(String s) {
            skip();
            return text.startsWith(s, pos);
        }

        private boolean accept(String s) {
            if (peek(s)) {
                pos += s.length();
                return true;
            }
            return false;
        }

        private void expect(String s) {
            if (!accept(s)) throw error("expected '" + s + "'" + near());
        }

        private String near() {
            skip();
            return pos < text.length() ? " at '" + text.substring(pos, Math.min(text.length(), pos + 12)) + "'" : " at the end";
        }

        private String name() {
            skip();
            int b = pos;
            while (pos < text.length() && (Character.isLetterOrDigit(text.charAt(pos)) || text.charAt(pos) == '_')) pos++;
            if (b == pos || Character.isDigit(text.charAt(b))) throw error("expected a name" + near());
            return text.substring(b, pos);
        }

        private boolean peekWord(String w) {
            skip();
            if (!text.startsWith(w, pos)) return false;
            int e = pos + w.length();
            return e >= text.length() || !(Character.isLetterOrDigit(text.charAt(e)) || text.charAt(e) == '_');
        }

        private int push(String name) {
            if (m.byName.containsKey(name) || scope.contains(name) || RESERVED.contains(name)) {
                throw error("the name " + name + " is already used");
            }
            int slot = scope.size();
            scope.add(name);
            slots.add(slot);
            maxLocals = Math.max(maxLocals, scope.size());
            return slot;
        }

        private void pop() {
            scope.remove(scope.size() - 1);
            slots.remove(slots.size() - 1);
        }

        Expr parseAll() {
            Expr e = expression();
            skip();
            if (pos != text.length()) throw error("unexpected text" + near());
            return e;
        }

        /** NAME [(P in A..B, ...)] [cost EXPR]: CONDITION -> EFFECTS */
        Action parseAction() {
            Action a = new Action(name());
            a.line = line;
            if (accept("(")) {
                do {
                    String p = name();
                    if (!peekWord("in")) throw error("write the parameter as \"" + p + " in 1..3\"");
                    pos += 2;
                    Expr from = additive();
                    expect("..");
                    Expr to = additive();
                    a.parameters.add(new Range(from, to, push(p)));
                } while (accept(","));
                expect(")");
            }
            if (peekWord("cost")) {
                pos += 4;
                a.cost = expression();
            }
            expect(":");
            skip();
            if (peek("->")) {
                a.condition = new Expr() {
                    @Override
                    public int eval(Env env) {
                        return 1;
                    }
                };
            } else {
                a.condition = expression();
            }
            expect("->");
            do {
                a.effects.add(effect());
            } while (accept(","));
            skip();
            if (pos != text.length()) throw error("unexpected text" + near());
            a.locals = maxLocals;
            return a;
        }

        private Effect effect() {
            Range loop = null;
            if (peekWord("for")) {
                pos += 3;
                String v = name();
                if (!peekWord("in")) throw error("write \"for " + v + " in 1..3: ...\"");
                pos += 2;
                Expr from = additive();
                expect("..");
                Expr to = additive();
                expect(":");
                loop = new Range(from, to, push(v));
            }
            String target = name();
            Variable v = m.byName.get(target);
            if (v == null) throw error("unknown variable " + target);
            Expr index = null;
            if (v.array) {
                expect("[");
                index = expression();
                expect("]");
            }
            skip();
            if (peek("==")) throw error("an effect assigns with '=', not '=='");
            expect("=");
            Expr value = expression();
            if (loop != null) pop();
            return new Effect(loop, v, index, value, line);
        }

        private Expr expression() {
            Expr left = and();
            while (accept("||")) {
                final Expr a = left;
                final Expr b = and();
                left = new Expr() {
                    @Override
                    public int eval(Env env) {
                        return a.eval(env) != 0 || b.eval(env) != 0 ? 1 : 0;
                    }
                };
            }
            return left;
        }

        private Expr and() {
            Expr left = not();
            while (accept("&&")) {
                final Expr a = left;
                final Expr b = not();
                left = new Expr() {
                    @Override
                    public int eval(Env env) {
                        return a.eval(env) != 0 && b.eval(env) != 0 ? 1 : 0;
                    }
                };
            }
            return left;
        }

        private Expr not() {
            skip();
            if (peek("!") && !peek("!=")) {
                pos++;
                final Expr a = not();
                return new Expr() {
                    @Override
                    public int eval(Env env) {
                        return a.eval(env) == 0 ? 1 : 0;
                    }
                };
            }
            return comparison();
        }

        private Expr comparison() {
            final Expr a = additive();
            final String op;
            if (accept("==")) op = "==";
            else if (accept("!=")) op = "!=";
            else if (accept("<=")) op = "<=";
            else if (accept(">=")) op = ">=";
            else if (peek("<") ) { pos++; op = "<"; }
            else if (peek(">")) { pos++; op = ">"; }
            else return a;
            final Expr b = additive();
            return new Expr() {
                @Override
                public int eval(Env env) {
                    int x = a.eval(env);
                    int y = b.eval(env);
                    boolean r = op.equals("==") ? x == y : op.equals("!=") ? x != y : op.equals("<=") ? x <= y
                            : op.equals(">=") ? x >= y : op.equals("<") ? x < y : x > y;
                    return r ? 1 : 0;
                }
            };
        }

        private Expr additive() {
            Expr left = multiplicative();
            while (true) {
                skip();
                if (peek("->") || peek("..")) return left;
                final char op;
                if (accept("+")) op = '+';
                else if (accept("-")) op = '-';
                else return left;
                final Expr a = left;
                final Expr b = multiplicative();
                left = new Expr() {
                    @Override
                    public int eval(Env env) {
                        return op == '+' ? a.eval(env) + b.eval(env) : a.eval(env) - b.eval(env);
                    }
                };
            }
        }

        private Expr multiplicative() {
            Expr left = unary();
            while (true) {
                final char op;
                if (accept("*")) op = '*';
                else if (accept("/")) op = '/';
                else if (accept("%")) op = '%';
                else return left;
                final Expr a = left;
                final Expr b = unary();
                final int at = line;
                left = new Expr() {
                    @Override
                    public int eval(Env env) {
                        int x = a.eval(env);
                        int y = b.eval(env);
                        if (op == '*') return x * y;
                        if (y == 0) throw new IllegalArgumentException("Line " + at + ": division by zero");
                        return op == '/' ? x / y : x % y;
                    }
                };
            }
        }

        private Expr unary() {
            skip();
            if (peek("-") && !peek("->")) {
                pos++;
                final Expr a = unary();
                return new Expr() {
                    @Override
                    public int eval(Env env) {
                        return -a.eval(env);
                    }
                };
            }
            return primary();
        }

        private Expr primary() {
            skip();
            if (pos >= text.length()) throw error("expected a value at the end");
            char ch = text.charAt(pos);
            if (accept("(")) {
                Expr e = expression();
                expect(")");
                return e;
            }
            if (Character.isDigit(ch)) {
                int b = pos;
                while (pos < text.length() && Character.isDigit(text.charAt(pos))) pos++;
                final int value;
                try {
                    value = Integer.parseInt(text.substring(b, pos));
                } catch (NumberFormatException e) {
                    throw error("the number " + text.substring(b, pos) + " is too big");
                }
                return constant(value);
            }
            if (!(Character.isLetter(ch) || ch == '_')) throw error("unexpected '" + ch + "'");
            String n = name();
            if (n.equals("true")) return constant(1);
            if (n.equals("false")) return constant(0);
            if (n.equals("min") || n.equals("max") || n.equals("abs")) return function(n);
            if (n.equals("sum") || n.equals("count") || n.equals("all") || n.equals("any")) return aggregate(n);
            int local = scope.lastIndexOf(n);
            if (local >= 0) {
                final int slot = slots.get(local);
                return new Expr() {
                    @Override
                    public int eval(Env env) {
                        return env.locals[slot];
                    }
                };
            }
            final Variable v = m.byName.get(n);
            if (v == null) throw error("unknown name " + n);
            if (!v.array) {
                if (peek("[")) throw error(n + " is not an array");
                return new Expr() {
                    @Override
                    public int eval(Env env) {
                        return env.state[v.offset];
                    }
                };
            }
            if (!accept("[")) throw error(n + " is an array: write " + n + "[i]");
            final Expr index = expression();
            expect("]");
            final int at = line;
            return new Expr() {
                @Override
                public int eval(Env env) {
                    return env.state[v.slot(index.eval(env), at)];
                }
            };
        }

        private static Expr constant(final int value) {
            return new Expr() {
                @Override
                public int eval(Env env) {
                    return value;
                }
            };
        }

        private Expr function(final String f) {
            expect("(");
            final List<Expr> args = new ArrayList<Expr>();
            do {
                args.add(expression());
            } while (accept(","));
            expect(")");
            if (f.equals("abs") && args.size() != 1) throw error("abs takes one value");
            return new Expr() {
                @Override
                public int eval(Env env) {
                    int r = args.get(0).eval(env);
                    if (f.equals("abs")) return Math.abs(r);
                    for (int i = 1; i < args.size(); i++) {
                        int x = args.get(i).eval(env);
                        r = f.equals("min") ? Math.min(r, x) : Math.max(r, x);
                    }
                    return r;
                }
            };
        }

        private Expr aggregate(final String f) {
            expect("(");
            String v = name();
            if (!peekWord("in")) throw error("write " + f + "(" + v + " in 1..3: ...)");
            pos += 2;
            final Expr from = additive();
            expect("..");
            final Expr to = additive();
            expect(":");
            final int slot = push(v);
            final Expr body = expression();
            pop();
            expect(")");
            return new Expr() {
                @Override
                public int eval(Env env) {
                    int low = from.eval(env);
                    int high = to.eval(env);
                    int sum = 0;
                    int count = 0;
                    for (int i = low; i <= high; i++) {
                        env.locals[slot] = i;
                        int x = body.eval(env);
                        sum += x;
                        if (x != 0) count++;
                        if (f.equals("all") && x == 0) return 0;
                        if (f.equals("any") && x != 0) return 1;
                    }
                    if (f.equals("all")) return 1;
                    if (f.equals("any")) return 0;
                    return f.equals("sum") ? sum : count;
                }
            };
        }
    }
}
