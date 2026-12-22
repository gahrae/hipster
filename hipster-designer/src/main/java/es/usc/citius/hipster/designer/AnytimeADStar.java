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

import es.usc.citius.hipster.algorithm.ADStarForward;
import es.usc.citius.hipster.algorithm.Hipster;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.Transition;
import es.usc.citius.hipster.model.function.HeuristicFunction;
import es.usc.citius.hipster.model.impl.ADStarNodeImpl;
import es.usc.citius.hipster.model.impl.WeightedNode;
import es.usc.citius.hipster.model.problem.SearchComponents;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Runs AD* like the generated code: a search with each epsilon, from the initial one down to 1.
 * <p>
 * AD* changes its nodes in place (a node can get another parent and cost later), so the nodes this
 * iterator returns are copies, which keep the path the node had when it was returned. After each
 * search it also returns the best goal node, as AD* doesn't expand the goal again when its path
 * is already the best one.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
final class AnytimeADStar implements Iterator<Node<?, String, ?>> {

    private static final class Copy {
        final WeightedNode node;
        final Double g;

        Copy(WeightedNode node, Double g) {
            this.node = node;
            this.g = g;
        }
    }

    private final ADStarForward.Iterator it;
    private final HeuristicFunction<String, Double> heuristic;
    private final double decrement;
    private double epsilon;
    private boolean searchEnded;
    private Node<?, String, ?> next;
    private final Map<ADStarNodeImpl, Copy> copies = new IdentityHashMap<ADStarNodeImpl, Copy>();

    AnytimeADStar(SearchComponents<?, String, Double> components, double epsilon, double decrement) {
        this.it = Hipster.createADStar((SearchComponents) components).iterator();
        this.heuristic = components.heuristicFunction();
        this.epsilon = Math.max(1, epsilon);
        this.decrement = decrement;
        it.setEpsilon(this.epsilon);
    }

    double getEpsilon() {
        return epsilon;
    }

    /** Repairs the path after the costs of these transitions changed (with the current epsilon). */
    void addTransitionsChanged(Collection<? extends Transition<?, String>> transitions) {
        it.addTransitionsChanged((Collection) transitions);
        searchEnded = false;
    }

    private ADStarNodeImpl bestGoal() {
        return (ADStarNodeImpl) Collections.min((Collection) it.getGoalNodes());
    }

    private Node<?, String, ?> advance() {
        while (true) {
            if (it.hasNext()) return copy((ADStarNodeImpl) it.next());
            if (!searchEnded) {
                searchEnded = true;
                ADStarNodeImpl best = bestGoal();
                if (!((Double) best.getG()).isInfinite()) return copy(best);
                continue;
            }
            if (epsilon > 1 && decrement > 0) {
                epsilon = Math.max(1, epsilon - decrement);
                it.setEpsilon(epsilon);
                searchEnded = false;
                continue;
            }
            return null;
        }
    }

    @Override
    public boolean hasNext() {
        if (next == null) next = advance();
        return next != null;
    }

    @Override
    public Node<?, String, ?> next() {
        if (!hasNext()) throw new NoSuchElementException();
        Node<?, String, ?> result = next;
        next = null;
        return result;
    }

    /** The goal node with the lowest cost, as a copy, or null if the goal can't be reached. */
    Node<?, String, ?> getGoalNode() {
        ADStarNodeImpl best = bestGoal();
        return ((Double) best.getG()).isInfinite() ? null : copy(best);
    }

    /**
     * Copies a node and its path. The copy of a node is reused while its cost and the copy of its
     * parent are the same.
     */
    private WeightedNode copy(ADStarNodeImpl node) {
        // From the node to the first state (a parent seen twice would be a cycle: stop there)
        List<ADStarNodeImpl> chain = new ArrayList<ADStarNodeImpl>();
        Map<ADStarNodeImpl, Boolean> seen = new IdentityHashMap<ADStarNodeImpl, Boolean>();
        for (ADStarNodeImpl n = node; n != null && seen.put(n, true) == null; n = n.previousNode()) chain.add(n);
        WeightedNode parent = null;
        for (int i = chain.size() - 1; i >= 0; i--) {
            ADStarNodeImpl n = chain.get(i);
            Double g = (Double) n.getG();
            Copy c = copies.get(n);
            if (c == null || c.node.previousNode() != parent || !c.g.equals(g)) {
                double h = heuristic.estimate((String) n.state());
                c = new Copy(new WeightedNode(parent, n.state(), n.action(), g, h, g + h), g);
                copies.put(n, c);
            }
            parent = c.node;
        }
        return parent;
    }

    @Override
    public void remove() {
        throw new UnsupportedOperationException();
    }
}
