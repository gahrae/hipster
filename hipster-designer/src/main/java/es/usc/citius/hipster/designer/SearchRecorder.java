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

import es.usc.citius.hipster.model.CostNode;
import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.Node;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Records the nodes an algorithm returns, step by step, and writes them as the JSON the page
 * replays: every node with its state, parent, cost and estimation, the node returned at each step
 * and the nodes with the goal state.
 */
final class SearchRecorder {

    /** Tells whether a node's state is a goal. */
    interface GoalTest {
        boolean isGoal(Object state);
    }

    private final String goal;
    private final GoalTest goalTest;
    private final int limit;
    /**
     * Labels of the nodes (their action), written for the problems with a goal test (ProblemRunner) when one of
     * them has an action that isn't null. The actions of graph searches are the edge weights, so they are left out.
     */
    private final List<String> labels = new ArrayList<String>();
    private boolean hasLabels;
    private final List<String> states = new ArrayList<String>();
    private final Map<String, Integer> stateIds = new HashMap<String, Integer>();
    // Every node recorded: state id, parent node id (-1 for none), cost, estimation
    private final List<double[]> nodes = new ArrayList<double[]>();
    private final IdentityHashMap<Object, Integer> nodeIds = new IdentityHashMap<Object, Integer>();
    private final List<Integer> steps = new ArrayList<Integer>();
    private final List<Integer> solutions = new ArrayList<Integer>();
    private Node<?, ?, ?> goalNode;
    private boolean limitReached;
    /** Multiobjective search: the nodes of the paths to the goal that no other path dominates. */
    private List<Integer> front;

    /**
     * @param goal goal state, or null when the goal is any node with an estimation of 0 (local
     *             search, where the estimation is the score to minimize)
     */
    SearchRecorder(String goal, int limit) {
        this.goal = goal;
        this.goalTest = null;
        this.limit = limit;
    }

    /** A recorder whose goal is a condition on the states. */
    SearchRecorder(GoalTest goalTest, int limit) {
        this.goal = null;
        this.goalTest = goalTest;
        this.limit = limit;
    }

    /**
     * Takes the nodes of an iterator until it ends, the step limit is reached, or (unless
     * {@code toTheEnd}) a node with the goal state is returned.
     */
    void search(Iterator<? extends Node<?, ?, ?>> it, boolean toTheEnd) {
        while (it.hasNext()) {
            if (steps.size() >= limit) {
                limitReached = true;
                break;
            }
            Node<?, ?, ?> node = it.next();
            int id = record(node);
            steps.add(id);
            if (isGoal(node)) {
                goalNode = node;
                solutions.add(id);
                if (!toTheEnd) break;
            }
        }
    }

    private boolean isGoal(Node<?, ?, ?> node) {
        // A goal node with an infinite cost has no path yet (AD*)
        if (node instanceof CostNode) {
            Object c = ((CostNode<?, ?, ?, ?>) node).getCost();
            if (c instanceof Double && ((Double) c).isInfinite()) return false;
        }
        if (goalTest != null) return goalTest.isGoal(node.state());
        if (goal != null) return node.state().equals(goal);
        if (!(node instanceof HeuristicNode)) return false;
        Object e = ((HeuristicNode<?, ?, ?, ?>) node).getEstimation();
        return e instanceof Double && (Double) e == 0;
    }

    /** Records the Pareto front of a multiobjective search, sorted by the first cost, then the second. */
    void setFront(java.util.Collection<? extends Node<?, ?, ?>> nodes) {
        List<Node<?, ?, ?>> sorted = new ArrayList<Node<?, ?, ?>>(nodes);
        java.util.Collections.sort(sorted, new java.util.Comparator<Node<?, ?, ?>>() {
            @Override
            public int compare(Node<?, ?, ?> a, Node<?, ?, ?> b) {
                ParetoCost x = (ParetoCost) ((CostNode<?, ?, ?, ?>) a).getCost();
                ParetoCost y = (ParetoCost) ((CostNode<?, ?, ?, ?>) b).getCost();
                int c = Double.compare(x.first, y.first);
                return c != 0 ? c : Double.compare(x.second, y.second);
            }
        });
        front = new ArrayList<Integer>();
        for (Node<?, ?, ?> n : sorted) front.add(record(n));
        goalNode = sorted.isEmpty() ? null : sorted.get(0);
    }

    /** @return the goal node (cast to String states, which every problem but those written as text has) */
    @SuppressWarnings("unchecked")
    Node<?, String, ?> getGoalNode() {
        return (Node<?, String, ?>) goalNode;
    }

    boolean isLimitReached() {
        return limitReached;
    }

    int getIterations() {
        return steps.size();
    }

    List<Integer> getSolutions() {
        return solutions;
    }

    private int stateId(Object value) {
        String state = String.valueOf(value);
        Integer id = stateIds.get(state);
        if (id == null) {
            id = states.size();
            states.add(state);
            stateIds.put(state, id);
        }
        return id;
    }

    /**
     * Records a node and the nodes of its path that were not recorded yet (without recursion: the
     * path of a local search is as long as the search).
     */
    private int record(Node<?, ?, ?> node) {
        List<Node<?, ?, ?>> missing = new ArrayList<Node<?, ?, ?>>();
        Node<?, ?, ?> n = node;
        while (n != null && !nodeIds.containsKey(n)) {
            missing.add(n);
            n = n.previousNode();
        }
        for (int i = missing.size() - 1; i >= 0; i--) add(missing.get(i));
        return nodeIds.get(node);
    }

    private void add(Node<?, ?, ?> node) {
        Node<?, ?, ?> previous = node.previousNode();
        int parent = previous == null ? -1 : nodeIds.get(previous);
        double cost = Double.NaN;
        double estimation = Double.NaN;
        if (node instanceof CostNode) {
            Object c = ((CostNode<?, ?, ?, ?>) node).getCost();
            if (c instanceof Double) cost = (Double) c;
            if (c instanceof ParetoCost) {
                // Multiobjective: the two costs take the places of the cost and the estimation
                nodeIds.put(node, nodes.size());
                nodes.add(new double[]{stateId(node.state()), parent, ((ParetoCost) c).first, ((ParetoCost) c).second});
                return;
            }
        }
        if (node instanceof HeuristicNode) {
            Object e = ((HeuristicNode<?, ?, ?, ?>) node).getEstimation();
            if (e instanceof Double) estimation = (Double) e;
        }
        nodeIds.put(node, nodes.size());
        nodes.add(new double[]{stateId(node.state()), parent, cost, estimation});
        Object action = node.action();
        labels.add(action == null ? null : String.valueOf(action));
        if (action != null) hasLabels = true;
    }

    /** @return the node of a solution, by its position in the list of solutions */
    Node<?, ?, ?> solutionNode(int index) {
        int id = solutions.get(index);
        for (Map.Entry<Object, Integer> e : nodeIds.entrySet()) {
            if (e.getValue() == id) return (Node<?, ?, ?>) e.getKey();
        }
        return null;
    }

    /** Sets the goal node (when it isn't the last one with a goal state, like the first path of k shortest paths). */
    void setGoalNode(Node<?, ?, ?> node) {
        goalNode = node;
    }

    /** @return the id of a node, recording it if it wasn't */
    int nodeId(Node<?, ?, ?> node) {
        return record(node);
    }

    /**
     * Writes the fields of the result into an object that is already open.
     */
    void writeFields(Json json, long time) {
        json.name("ok").value(true);
        json.name("found").value(goalNode != null);
        json.name("limitReached").value(limitReached);
        json.name("iterations").value(steps.size());
        json.name("timeMs").value(time);
        if (goalNode != null) {
            json.name("goalNode").value(nodeIds.get(goalNode));
        }
        json.name("states").beginArray();
        for (String state : states) json.value(state);
        json.endArray();
        // Flat arrays: four numbers per node
        json.name("nodes").beginArray();
        for (double[] n : nodes) {
            json.value((int) n[0]).value((int) n[1]).value(n[2]).value(n[3]);
        }
        json.endArray();
        json.name("steps").beginArray();
        for (int s : steps) json.value(s);
        json.endArray();
        if (front != null) {
            json.name("front").beginArray();
            for (int f : front) json.value(f);
            json.endArray();
        }
        json.name("solutions").beginArray();
        for (int s : solutions) json.value(s);
        json.endArray();
        if (hasLabels && goalTest != null) {
            json.name("labels").beginArray();
            for (String l : labels) {
                if (l == null) json.value(Double.NaN);
                else json.value(l);
            }
            json.endArray();
        }
    }

    static String error(String message) {
        Json json = new Json();
        json.beginObject();
        json.name("ok").value(false);
        json.name("error").value(message);
        json.endObject();
        return json.toString();
    }
}
