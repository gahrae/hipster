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

package es.usc.citius.hipster.algorithm;

import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.function.NodeExpander;

import java.util.HashMap;
import java.util.Map;

/**
 * <p>
 * Implementation of the IDA* algorithm. Similar to Iterative DFS but using heuristics to limit
 * the space search and keeping a very low memory usage.
 * </p>
 *
 * <a href="http://www.sciencedirect.com/science/article/pii/0004370285900840">Original paper</a>:
 * Richard E. Korf <i><b>"Depth-first Iterative-Deepening: An Optimal Admissible Tree Search."</b></i>,
 * Artificial Intelligence, vol. 27, pp. 97-109, 1985.
 *
 * <p>
 * A successor is skipped when its state is already on the current path, so the search
 * never follows a cycle. In graphs with many paths to the same states (such as grids) the
 * number of paths still grows exponentially; the optional pruning mode also skips a state
 * already reached in the current iteration with the same or a lower cost. The solution is
 * still optimal (with an admissible heuristic and non-negative costs), but the search needs
 * memory for every state reached in an iteration.
 * </p>
 *
 * @param <A> action type.
 * @param <S> state type.
 * @param <C> comparable cost used to compare states.
 * @param <N> type of the heuristic search node.
 *
 * @author Pablo Rodríguez Mier <<a href="mailto:pablo.rodriguez.mier@usc.es">pablo.rodriguez.mier@usc.es</a>>
 * @author Jennnnyz
 *
 */
public class IDAStar<A,S,C extends Comparable<C>,N extends HeuristicNode<A,S,C,N>> extends DepthFirstSearch<A,S,N> {

    protected final boolean pruneRevisitedStates;

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     */
    public IDAStar(N initialNode, NodeExpander<A,S,N> expander) {
        this(initialNode, expander, false);
    }

    /**
     * @param initialNode the initial node (which contains the initial state of the search).
     * @param expander function to obtain (expand) a node to obtain the successor nodes.
     * @param pruneRevisitedStates if true, each iteration skips states already reached with
     *                             the same or a lower cost.
     */
    public IDAStar(N initialNode, NodeExpander<A,S,N> expander, boolean pruneRevisitedStates) {
        super(initialNode, expander);
        this.pruneRevisitedStates = pruneRevisitedStates;
    }

    public boolean isPruneRevisitedStates() {
        return pruneRevisitedStates;
    }

    /**
     * IDA iterator. It expands the next state to be explored. Backtracking
     * is automatically performed so if the state reaches a dead-end the next
     * call to {@code iterator.next()} returns the next state after performing
     * backtracking.
     */

    public class Iterator extends DepthFirstSearch.Iterator {
        protected C fLimit;
        protected C minfLimit;
        protected int reinitialization = 0;
        // Lowest cost at which each state has been reached in the current iteration
        // (only used when pruning revisited states)
        protected Map<S, C> lowestCost = new HashMap<S, C>();

        protected Iterator(){
            // Set initial bound
            super();
            fLimit = initialNode.getEstimation();
            minfLimit = null;
            if (pruneRevisitedStates) lowestCost.put(initialNode.state(), initialNode.getCost());
        }

        /**
         * Returns true if the state is on the path from the initial node to the
         * node at the top of the stack.
         */
        protected boolean isOnCurrentPath(S state) {
            for (Object frame : getStack()) {
                if (((StackFrameNode) frame).getNode().state().equals(state)) return true;
            }
            return false;
        }

        /**
         * When pruning revisited states, returns true if the state of the node was already
         * reached in this iteration with the same or a lower cost, and records the cost otherwise.
         */
        protected boolean prune(N node) {
            if (!pruneRevisitedStates) return false;
            C previous = lowestCost.get(node.state());
            if (previous != null && previous.compareTo(node.getCost()) <= 0) return true;
            lowestCost.put(node.state(), node.getCost());
            return false;
        }

        protected void updateMinFLimit(C currentFLimit){
            if (minfLimit == null){
                minfLimit = currentFLimit;
            } else {
                if (minfLimit.compareTo(currentFLimit)>0){
                    minfLimit = currentFLimit;
                }
            }
        }

        @Override
        protected StackFrameNode nextUnvisited(){
            StackFrameNode nextNode;
            do {
                nextNode = processNextNode();
                // No more neighbors to visit with the current fLimit. Update the new fLimit
                if (nextNode == null){
                    // Reinitialize
                    if (minfLimit != null && minfLimit.compareTo(fLimit)>0){
                        fLimit = minfLimit;
                        reinitialization++;
                        minfLimit = null;
                        lowestCost.clear();
                        if (pruneRevisitedStates) lowestCost.put(initialNode.state(), initialNode.getCost());
                        super.getStack().addLast(new StackFrameNode(initialNode));
                        nextNode = processNextNode();
                    }
                }
            } while(nextNode != null && (nextNode.processed || nextNode.visited));

            if (nextNode != null){
                nextNode.visited = true;
            }
            return nextNode;
        }

        @Override
        protected StackFrameNode processNextNode(){
            // Get and process the current node. Cases:
            //   1 - empty stack, return null
            //   2 - node exceeds the bound: update minfLimit, pop and skip.
            //   3 - node has neighbors: expand and return current.
            //   4 - node has no neighbors:
            //       4.1 - Node visited before: processed node, pop and skip to the next node.
            //       4.2 - Not visited: we've reached a leaf node.
            //             mark as visited, pop and return.

            // 1- If the stack is empty, change fLimit and reinitialize the search
            if (super.getStack().isEmpty()) return null;

            // Take current node in the stack but do not remove
            StackFrameNode current = (StackFrameNode) super.stack.peekLast();

            // 2 - Check if the current node exceeds the limit bound
            C fCurrent = current.getNode().getScore();
            if (fCurrent.compareTo(fLimit)>0){
                // Current node exceeds the limit bound, update minfLimit, pop and skip.
                updateMinFLimit(fCurrent);
                // Remove from stack
                current.processed = true;
                return (StackFrameNode) super.getStack().removeLast();
            }

            // Find a successor
            if (current.getSuccessors().hasNext()){
                // 3 - Node has at least one neighbor
                N successor = current.getSuccessors().next();
                // push the node, unless it closes a cycle or it is pruned
                if (!isOnCurrentPath(successor.state()) && !prune(successor)) {
                    super.getStack().addLast(new StackFrameNode(successor));
                }
                return current;

            } else {
                // 4 - Visited?
                if (current.visited){
                    current.processed = true;
                }
                return (StackFrameNode) super.getStack().removeLast();
            }
        }

        public C getfLimit() {
            return fLimit;
        }

        public void setfLimit(C fLimit) {
            this.fLimit = fLimit;
        }

        public C getMinfLimit() {
            return minfLimit;
        }

        public void setMinfLimit(C minfLimit) {
            this.minfLimit = minfLimit;
        }

        public int getReinitialization() {
            return reinitialization;
        }

        public void setReinitialization(int reinitialization) {
            this.reinitialization = reinitialization;
        }
    }

    @Override
    public Iterator iterator() {
        return new Iterator();
    }

}
