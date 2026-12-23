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

import es.usc.citius.hipster.algorithm.localsearch.AnnealingSearch;
import es.usc.citius.hipster.algorithm.localsearch.HillClimbing;
import es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing;
import es.usc.citius.hipster.algorithm.localsearch.StochasticHillClimbing;
import es.usc.citius.hipster.algorithm.localsearch.TabuSearch;
import es.usc.citius.hipster.algorithm.localsearch.AnnealingSearch.AcceptanceProbability;
import es.usc.citius.hipster.algorithm.localsearch.AnnealingSearch.SuccessorFinder;
import es.usc.citius.hipster.model.CostNode;
import es.usc.citius.hipster.model.HeuristicNode;
import es.usc.citius.hipster.model.Node;
import es.usc.citius.hipster.model.function.NodeExpander;
import es.usc.citius.hipster.model.function.impl.ADStarNodeExpander;
import es.usc.citius.hipster.model.function.impl.ADStarNodeFactory;
import es.usc.citius.hipster.model.function.impl.BinaryOperation;
import es.usc.citius.hipster.model.function.impl.ScalarOperation;
import es.usc.citius.hipster.model.impl.ADStarNodeImpl;
import es.usc.citius.hipster.model.problem.SearchComponents;
import es.usc.citius.hipster.model.problem.SearchProblem;
import es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch;
import es.usc.citius.hipster.util.Function;
import es.usc.citius.hipster.util.Predicate;

import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Util class to create algorithms easily. Each method expects a
 * {@link es.usc.citius.hipster.model.problem.SearchProblem} with the components
 * of the algorithm and returns an iterable algorithm that can be used to search
 * a goal or iterate over the state space. A SearchProblem can be easily defined
 * with the {@link es.usc.citius.hipster.model.problem.ProblemBuilder} class.
 *
 * @see es.usc.citius.hipster.model.problem.ProblemBuilder
 *
 * @author Pablo Rodríguez Mier <
 *         <a href="mailto:pablo.rodriguez.mier@usc.es">pablo.rodriguez.mier@usc
 *         .es</a>>
 * @author Adrián González Sieira <
 *         <a href="adrian.gonzalez@usc.es">adrian.gonzalez@usc.es</a>>
 */
public final class Hipster {

	private Hipster() {

	}

	/**
	 * Instantiates a A* algorithm given a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.AStar} for the
	 *         problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> AStar<A, S, C, N> createAStar(
			SearchProblem<A, S, N> components) {
		return new AStar<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a Dijkstra algorithm given a problem definition. Nodes are
	 * expanded in order of cost; the heuristic of the problem, if any, is ignored.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.Dijkstra} for the
	 *         problem definition, ignoring any heuristic.
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> Dijkstra<A, S, C, N> createDijkstra(
			SearchProblem<A, S, N> components) {
		return new Dijkstra<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a weighted A* algorithm for a problem with {@code Double} costs. Nodes
	 * are expanded in order of {@code cost + weight * heuristic}. With an admissible
	 * heuristic, the cost of the solution is at most {@code weight} times the optimal
	 * cost (for a weight of 1 or greater).
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param weight
	 *            weight of the heuristic (0 or greater). 1 is A*, 0 is Dijkstra.
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.WeightedAStar} for the
	 *         problem definition.
	 */
	public static <A, S, N extends HeuristicNode<A, S, Double, N>> WeightedAStar<A, S, Double, N> createWeightedAStar(
			SearchProblem<A, S, N> components, double weight) {
		return createWeightedAStar(components, weight, BinaryOperation.doubleAdditionOp(),
				ScalarOperation.doubleMultiplicationOp());
	}

	/**
	 * Instantiates a weighted A* algorithm for a problem with any type of cost, given
	 * the operations to add costs and to multiply a cost by a number.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param weight
	 *            weight of the heuristic (0 or greater). 1 is A*, 0 is Dijkstra.
	 * @param addOperation
	 *            operation to add two costs
	 * @param scaleOperation
	 *            operation to multiply a cost by a number
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.WeightedAStar} for the
	 *         problem definition.
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> WeightedAStar<A, S, C, N> createWeightedAStar(
			SearchProblem<A, S, N> components, double weight, BinaryOperation<C> addOperation,
			ScalarOperation<C> scaleOperation) {
		return new WeightedAStar<A, S, C, N>(components.getInitialNode(), components.getExpander(), weight,
				addOperation, scaleOperation);
	}

	/**
	 * Instantiates a beam search given a problem definition. The search explores the
	 * problem level by level, keeping only the {@code beamWidth} nodes of each level
	 * with the lowest heuristic estimate. It is neither complete nor optimal.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param beamWidth
	 *            maximum number of nodes kept in each level (1 or greater)
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.BeamSearch}
	 *         for the problem definition.
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> BeamSearch<A, S, C, N> createBeamSearch(
			SearchProblem<A, S, N> components, int beamWidth) {
		return new BeamSearch<A, S, C, N>(components.getInitialNode(), components.getExpander(), beamWidth);
	}

	/**
	 * Instantiates an ARA* (Anytime Repairing A*) algorithm. It finds a first solution
	 * quickly with the heuristic multiplied by {@code initialEpsilon}, and improves it
	 * with smaller factors (decreasing by {@code epsilonDecrement}) until it finds the
	 * optimal solution with a factor of 1. The components must define the goal, the
	 * heuristic and the scale operation of the costs.
	 *
	 * @param components
	 *            search components with the initial state, the goal and the heuristic
	 * @param initialEpsilon
	 *            factor of the heuristic in the first search (1 or greater)
	 * @param epsilonDecrement
	 *            amount subtracted from the factor after each search
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @return instance of {@link es.usc.citius.hipster.algorithm.ARAStar} for the
	 *         search components.
	 */
	public static <A, S, C extends Comparable<C>> ARAStar<A, S, C> createARAStar(
			SearchComponents<A, S, C> components, double initialEpsilon, double epsilonDecrement) {
		return new ARAStar<A, S, C>(components, initialEpsilon, epsilonDecrement);
	}

	/**
	 * Instantiates a LPA* (Lifelong Planning A*) algorithm, an incremental version of
	 * A* that reuses the previous search when the costs of the transitions change
	 * (see {@link es.usc.citius.hipster.algorithm.LPAStar.Iterator#addTransitionsChanged}).
	 * The components must define the goal and the predecessor function.
	 *
	 * @param components
	 *            search components with the initial state, the goal, the
	 *            transition functions, the costs and the heuristic
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @return instance of {@link es.usc.citius.hipster.algorithm.LPAStar} for the
	 *         search components.
	 */
	public static <A, S, C extends Comparable<C>> LPAStar<A, S, C> createLPAStar(SearchComponents<A, S, C> components) {
		return new LPAStar<A, S, C>(components);
	}

	/**
	 * Instantiates a D* Lite algorithm, an incremental search for an agent that moves
	 * towards the goal while the costs of the transitions change (see
	 * {@link es.usc.citius.hipster.algorithm.DStarLite.Iterator#moveTo} and
	 * {@link es.usc.citius.hipster.algorithm.DStarLite.Iterator#addTransitionsChanged}).
	 * The components must define the goal and the predecessor function.
	 *
	 * @param components
	 *            search components with the initial state, the goal, the
	 *            transition functions and the costs
	 * @param heuristic
	 *            estimation of the cost between two states, or null to use 0
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @return instance of {@link es.usc.citius.hipster.algorithm.DStarLite} for the
	 *         search components.
	 */
	public static <A, S, C extends Comparable<C>> DStarLite<A, S, C> createDStarLite(
			SearchComponents<A, S, C> components, DStarLite.Heuristic<S, C> heuristic) {
		return new DStarLite<A, S, C>(components, heuristic);
	}

	/**
	 * Instantiates a greedy best-first search given a problem definition. Nodes are
	 * expanded in order of their heuristic estimate only, so the problem must define
	 * a heuristic. The path found is not guaranteed to be the cheapest one.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.GreedyBestFirstSearch} for
	 *         the problem definition.
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> GreedyBestFirstSearch<A, S, C, N> createGreedyBestFirstSearch(
			SearchProblem<A, S, N> components) {
		return new GreedyBestFirstSearch<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a uniform-cost search (UCS) given a problem definition. Uniform-cost
	 * search is the name used in Artificial Intelligence for Dijkstra's algorithm when
	 * it starts from a single node and only adds nodes to the queue as they are reached,
	 * which is how {@link es.usc.citius.hipster.algorithm.Dijkstra} works, so this method
	 * returns the same algorithm as {@link #createDijkstra(SearchProblem)}.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.Dijkstra} for the
	 *         problem definition, ignoring any heuristic.
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> Dijkstra<A, S, C, N> createUniformCostSearch(
			SearchProblem<A, S, N> components) {
		return createDijkstra(components);
	}

	/**
	 * Instantiates a bidirectional uniform-cost search (bidirectional Dijkstra),
	 * which searches forward from the initial state and backward from the goal at
	 * the same time. The components must define the goal and a predecessor function
	 * (see {@link es.usc.citius.hipster.graph.GraphSearchProblem} to create them for
	 * a graph). The path found is optimal; the heuristic is not used.
	 *
	 * @param components
	 *            search components with the initial state, the goal and the
	 *            successor and predecessor functions
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.BidirectionalSearch} for the
	 *         search components.
	 */
	public static <A, S, C extends Comparable<C>> BidirectionalSearch<A, S, C> createBidirectionalSearch(
			SearchComponents<A, S, C> components) {
		return new BidirectionalSearch<A, S, C>(components);
	}

	/**
	 * Instantiates a Bellman Ford algorithm for a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.BellmanFord}
	 *         for the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends CostNode<A, S, C, N>> BellmanFord<A, S, C, N> createBellmanFord(
			SearchProblem<A, S, N> components) {
		return new BellmanFord<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates Breadth First Search algorithm for a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.BreadthFirstSearch} for
	 *         the problem definition
	 */
	public static <A, S, N extends Node<A, S, N>> BreadthFirstSearch<A, S, N> createBreadthFirstSearch(
			SearchProblem<A, S, N> components) {
		return new BreadthFirstSearch<A, S, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates Depth First Search algorithm for a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.DepthFirstSearch} for the
	 *         problem definition
	 */
	public static <A, S, N extends Node<A, S, N>> DepthFirstSearch<A, S, N> createDepthFirstSearch(
			SearchProblem<A, S, N> components) {
		return new DepthFirstSearch<A, S, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates Depth Limited Search algorithm for a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param depth
	 *            maximum depth of the nodes visited (the initial node has depth 0)
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.DepthLimitedSearch} for the
	 *         problem definition
	 */
	public static <A, S, N extends Node<A, S, N>> DepthLimitedSearch<A, S, N> createDepthLimitedSearch(
			SearchProblem<A, S, N> components, int depth) {
		return new DepthLimitedSearch<A, S, N>(components.getInitialNode(), components.getFinalNode(),
				components.getExpander(), depth);
	}

	/**
	 * Instantiates an iterative deepening depth-first search (IDDFS) for a problem
	 * definition, with no maximum depth.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.IterativeDeepeningSearch}
	 *         for the problem definition
	 */
	public static <A, S, N extends Node<A, S, N>> IterativeDeepeningSearch<A, S, N> createIterativeDeepeningSearch(
			SearchProblem<A, S, N> components) {
		return new IterativeDeepeningSearch<A, S, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates an iterative deepening depth-first search (IDDFS) for a problem
	 * definition, which stops after searching up to a maximum depth. Pruning
	 * revisited states makes the search practical in graphs with many paths to
	 * the same states (like grids), at the cost of memory for the states reached.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param maximumDepth
	 *            depth limit of the last iteration (the initial node has depth 0)
	 * @param pruneRevisitedStates
	 *            if true, each iteration skips states already reached at the same
	 *            or a lower depth
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.IterativeDeepeningSearch}
	 *         for the problem definition
	 */
	public static <A, S, N extends Node<A, S, N>> IterativeDeepeningSearch<A, S, N> createIterativeDeepeningSearch(
			SearchProblem<A, S, N> components, int maximumDepth, boolean pruneRevisitedStates) {
		return new IterativeDeepeningSearch<A, S, N>(components.getInitialNode(), components.getExpander(), maximumDepth,
				pruneRevisitedStates);
	}

	/**
	 * Instantiates a RBFS (Recursive Best-First Search) algorithm given a problem
	 * definition. Like A*, it finds the optimal path with an admissible heuristic,
	 * but it only needs memory proportional to the depth of the search.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.RecursiveBestFirstSearch}
	 *         for the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> RecursiveBestFirstSearch<A, S, C, N> createRecursiveBestFirstSearch(
			SearchProblem<A, S, N> components) {
		return new RecursiveBestFirstSearch<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a SMA* (Simplified Memory-Bounded A*) algorithm given a problem
	 * definition. It works like A* but keeps at most {@code memoryLimit} nodes in
	 * memory, forgetting the least promising ones when it needs more.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param memoryLimit
	 *            maximum number of nodes kept in memory (2 or greater)
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.SMAStar} for
	 *         the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> SMAStar<A, S, C, N> createSMAStar(
			SearchProblem<A, S, N> components, int memoryLimit) {
		return new SMAStar<A, S, C, N>(components.getInitialNode(), components.getExpander(), memoryLimit);
	}

	/**
	 * Instantiates a fringe search algorithm given a problem definition. Like IDA*,
	 * it searches with increasing thresholds of the f-value, but each iteration
	 * continues from the fringe of the previous one instead of starting again, and
	 * it keeps the lowest cost found for each state.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.FringeSearch}
	 *         for the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> FringeSearch<A, S, C, N> createFringeSearch(
			SearchProblem<A, S, N> components) {
		return new FringeSearch<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a IDA* algorithm given a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.IDAStar} for
	 *         the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> IDAStar<A, S, C, N> createIDAStar(
			SearchProblem<A, S, N> components) {
		return new IDAStar<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a IDA* algorithm given a problem definition, with the option to
	 * prune revisited states. Pruning makes the search practical in graphs with many
	 * paths to the same states (like grids), at the cost of memory for the states
	 * reached in each iteration.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param pruneRevisitedStates
	 *            if true, each iteration skips states already reached with the same
	 *            or a lower cost
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of {@link es.usc.citius.hipster.algorithm.IDAStar} for
	 *         the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> IDAStar<A, S, C, N> createIDAStar(
			SearchProblem<A, S, N> components, boolean pruneRevisitedStates) {
		return new IDAStar<A, S, C, N>(components.getInitialNode(), components.getExpander(), pruneRevisitedStates);
	}

	/**
	 * Instantiates a Hill Climbing algorithm given a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param enforced
	 *            flag to use Enforced Hill Climbing instead of classic Hill
	 *            Climbing algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.HillClimbing}
	 *         for the problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> HillClimbing<A, S, C, N> createHillClimbing(
			SearchProblem<A, S, N> components, boolean enforced) {
		return new HillClimbing<A, S, C, N>(components.getInitialNode(), components.getExpander(), enforced);
	}

	/**
	 * Instantiates a stochastic hill climbing algorithm, which moves to a random
	 * successor among those that improve the current node, and stops at a local
	 * optimum.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param random
	 *            source of random numbers (use a seeded instance for reproducible results)
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.StochasticHillClimbing}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> StochasticHillClimbing<A, S, C, N> createStochasticHillClimbing(
			SearchProblem<A, S, N> components, Random random) {
		return new StochasticHillClimbing<A, S, C, N>(components.getInitialNode(), components.getExpander(),
				StochasticHillClimbing.Variant.STOCHASTIC, random);
	}

	/**
	 * Instantiates a first-choice hill climbing algorithm, which checks the
	 * successors in random order and moves to the first one that improves the
	 * current node, and stops at a local optimum.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param random
	 *            source of random numbers (use a seeded instance for reproducible results)
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.StochasticHillClimbing}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> StochasticHillClimbing<A, S, C, N> createFirstChoiceHillClimbing(
			SearchProblem<A, S, N> components, Random random) {
		return new StochasticHillClimbing<A, S, C, N>(components.getInitialNode(), components.getExpander(),
				StochasticHillClimbing.Variant.FIRST_CHOICE, random);
	}

	/**
	 * Instantiates a random-restart hill climbing algorithm. Each climb uses a new
	 * problem (usually with a random initial state) created by the generator.
	 *
	 * @param generator
	 *            creates the problem for each climb
	 * @param maxRestarts
	 *            maximum number of restarts after the first climb
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.RandomRestartHillClimbing}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> RandomRestartHillClimbing<A, S, C, N> createRandomRestartHillClimbing(
			RandomRestartHillClimbing.ProblemGenerator<A, S, N> generator, int maxRestarts) {
		return new RandomRestartHillClimbing<A, S, C, N>(generator, maxRestarts);
	}

	/**
	 * Instantiates a tabu search algorithm given a problem definition. It moves to
	 * the best successor that is not among the last {@code tenure} states visited,
	 * even if it is worse, for at most {@code maxIterations} nodes.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param tenure
	 *            number of recent states that are tabu, including the current one
	 * @param maxIterations
	 *            maximum number of nodes returned
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.TabuSearch}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> TabuSearch<A, S, C, N> createTabuSearch(
			SearchProblem<A, S, N> components, int tenure, int maxIterations) {
		return new TabuSearch<A, S, C, N>(components.getInitialNode(), components.getExpander(), tenure, maxIterations);
	}

	/**
	 * Instantiates an AnnealingSearch algorithm given a problem definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param alpha
	 *            coefficient of the geometric cooling schedule
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.localsearch.HillClimbing}
	 *         for the problem definition
	 */
	public static <A, S, N extends HeuristicNode<A, S, Double, N>> AnnealingSearch<A, S, N> createAnnealingSearch(
			SearchProblem<A, S, N> components, Double alpha, Double minTemp,
			AcceptanceProbability acceptanceProbability, SuccessorFinder<A, S, N> successorFinder) {
		return new AnnealingSearch<A, S, N>(components.getInitialNode(), components.getExpander(), alpha,
				minTemp, acceptanceProbability, successorFinder);
	}

	/**
	 * Instantiates a Multi-objective Label Setting algorithm given a problem
	 * definition.
	 *
	 * @param components
	 *            search problem definition with the components of the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @param <N>
	 *            type of the nodes
	 * @return instance of
	 *         {@link es.usc.citius.hipster.algorithm.MultiobjectiveLS} for the
	 *         problem definition
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> MultiobjectiveLS<A, S, C, N> createMultiobjectiveLS(
			SearchProblem<A, S, N> components) {
		return new MultiobjectiveLS<A, S, C, N>(components.getInitialNode(), components.getExpander());
	}

	/**
	 * Instantiates a Anytime Dynamic A* algorithm given the search components.
	 * Search components can be obtained easily for graph-based problems using
	 * {@link es.usc.citius.hipster.util.graph.GraphSearchProblem}.
	 *
	 * @param components
	 *            search components to be used by the algorithm
	 * @param <A>
	 *            type of the actions
	 * @param <S>
	 *            type of the states
	 * @param <C>
	 *            type of the cost
	 * @return instance of {@link es.usc.citius.hipster.algorithm.ADStarForward}
	 *         for the search components
	 */
	public static <A, S, C extends Comparable<C>> ADStarForward<A, S, C, ADStarNodeImpl<A, S, C>> createADStar(
			SearchComponents<A, S, C> components) {
		// node factory instantiation
		ADStarNodeFactory<A, S, C> factory = new ADStarNodeFactory<A, S, C>(components);
		// node expander instantiation
		ADStarNodeExpander<A, S, C, ADStarNodeImpl<A, S, C>> expander = new ADStarNodeExpander<A, S, C, ADStarNodeImpl<A, S, C>>(
				components, factory, 1.0);
		// instantiate algorithm
		return new ADStarForward(components.getBegin(), Collections.singleton(components.getGoal()), expander);
	}

	/**
	 * Instantiates depth-first branch and bound, which keeps the best solution found and prunes the paths
	 * that can't improve it. Run its iterator to the end (or call
	 * {@link DepthFirstBranchAndBound#solve()}): the last solution is optimal with an admissible heuristic.
	 *
	 * @param components search problem definition
	 * @param goal goal state
	 * @return instance of {@link es.usc.citius.hipster.algorithm.DepthFirstBranchAndBound}, without pruning of
	 *         revisited states (memory proportional to the depth)
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> DepthFirstBranchAndBound<A, S, C, N> createDepthFirstBranchAndBound(
			SearchProblem<A, S, N> components, S goal) {
		return createDepthFirstBranchAndBound(components, goal, false);
	}

	/**
	 * Instantiates depth-first branch and bound with a goal state.
	 *
	 * @param components search problem definition
	 * @param goal goal state
	 * @param pruneRevisitedStates skip states already reached with a lower or equal cost (faster on graphs
	 *            with many paths to the same states, but remembers every state reached)
	 * @return instance of {@link es.usc.citius.hipster.algorithm.DepthFirstBranchAndBound}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> DepthFirstBranchAndBound<A, S, C, N> createDepthFirstBranchAndBound(
			SearchProblem<A, S, N> components, final S goal, boolean pruneRevisitedStates) {
		return createDepthFirstBranchAndBound(components, new Predicate<N>() {
			@Override
			public boolean apply(N node) {
				return node.state().equals(goal);
			}
		}, pruneRevisitedStates);
	}

	/**
	 * Instantiates depth-first branch and bound with a goal test, for problems with many goal states (for
	 * example, a complete tour in the travelling salesman problem).
	 *
	 * @param components search problem definition
	 * @param goal goal test
	 * @param pruneRevisitedStates skip states already reached with a lower or equal cost
	 * @return instance of {@link es.usc.citius.hipster.algorithm.DepthFirstBranchAndBound}
	 */
	public static <A, S, C extends Comparable<C>, N extends HeuristicNode<A, S, C, N>> DepthFirstBranchAndBound<A, S, C, N> createDepthFirstBranchAndBound(
			SearchProblem<A, S, N> components, Predicate<N> goal, boolean pruneRevisitedStates) {
		return new DepthFirstBranchAndBound<A, S, C, N>(components.getInitialNode(), components.getExpander(), goal,
				pruneRevisitedStates);
	}

	/**
	 * Instantiates Yen's algorithm for the k shortest loopless paths from the initial state to the goal of
	 * the components, cheapest first.
	 *
	 * @param components search components with the goal (see
	 *            {@link es.usc.citius.hipster.graph.GraphSearchProblem} for graphs)
	 * @param k number of paths
	 * @return instance of {@link es.usc.citius.hipster.algorithm.KShortestPaths}
	 */
	public static <A, S, C extends Comparable<C>> KShortestPaths<A, S, C> createKShortestPaths(
			SearchComponents<A, S, C> components, int k) {
		return new KShortestPaths<A, S, C>(components, k);
	}

	/**
	 * Instantiates LRTA* (Learning Real-Time A*) with a single trial: the agent moves from the initial state
	 * to the goal looking only at its neighbours, learning better estimates as it goes.
	 *
	 * @param components search components with the goal
	 * @return instance of {@link es.usc.citius.hipster.algorithm.LRTAStar}
	 */
	public static <A, S, C extends Comparable<C>> LRTAStar<A, S, C> createLRTAStar(SearchComponents<A, S, C> components) {
		return new LRTAStar<A, S, C>(components, 1);
	}

	/**
	 * Instantiates LRTA* with several trials: each trial starts again from the initial state with the
	 * estimates learned by the previous ones, until a trial learns nothing (its path is then optimal with
	 * an admissible heuristic) or {@code trials} trials.
	 *
	 * @param components search components with the goal
	 * @param trials maximum number of trials
	 * @return instance of {@link es.usc.citius.hipster.algorithm.LRTAStar}
	 */
	public static <A, S, C extends Comparable<C>> LRTAStar<A, S, C> createLRTAStar(SearchComponents<A, S, C> components,
			int trials) {
		return new LRTAStar<A, S, C>(components, trials);
	}

	/**
	 * Instantiates Conflict-Based Search for multi-agent path finding: optimal plans (minimum sum of costs)
	 * for agents that move at the same time without colliding. Moves must be reversible (as on a grid or an
	 * undirected graph); otherwise use the constructor of
	 * {@link es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch} with the reverse moves.
	 *
	 * @param starts initial state of each agent
	 * @param goals goal of each agent
	 * @param moves states reachable by an agent in one move (waiting is added by the algorithm)
	 * @param <S> type of the states of each agent
	 * @return instance of {@link es.usc.citius.hipster.algorithm.mapf.ConflictBasedSearch}
	 */
	public static <S> ConflictBasedSearch<S> createConflictBasedSearch(List<S> starts, List<S> goals,
			Function<S, Iterable<S>> moves) {
		return new ConflictBasedSearch<S>(starts, goals, moves, moves);
	}
}
