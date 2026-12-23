import type { GraphModel } from './model.ts';
import { KINDS, option, parseAgents, parseCities, parseSudoku, runtimeBody } from './textproblem.ts';

/**
 * The problem as a search problem: its states, initial state, actions, cost, goal and heuristic. Shown in
 * the Problem panel, for every kind of problem, to explain why it is a search problem.
 */
export function formulation(model: GraphModel): [string, string][] {
  if (model.text) return textFormulation(model);
  if (model.queens) {
    const n = model.queens.size;
    return [
      ['States', `Boards with one queen in each of the ${n} rows (${n}^${n} boards).`],
      ['Initial state', `The start board: ${model.queens.start.join(', ')}.`],
      ['Actions', `Move a queen to another column of its row (${n * (n - 1)} neighbours).`],
      ['Score', 'Pairs of queens that attack each other: local search minimizes it (moves cost nothing).'],
      ['Goal', 'A board with a score of 0. There is no path to find: the board is the answer.'],
    ];
  }
  if (model.puzzle) {
    const p = model.puzzle;
    return [
      ['States', `The boards of the ${p.size * p.size - 1}-puzzle (only half of them are reachable from a given board).`],
      ['Initial state', p.start],
      ['Actions', 'Slide a tile next to the blank into it (2 to 4 moves).'],
      ['Cost', 'Each move costs 1.'],
      ['Goal', p.goal],
      ['Heuristic', p.heuristic === 'manhattan' ? 'Sum of the Manhattan distances of the tiles to their places.' : p.heuristic === 'misplaced' ? 'Number of misplaced tiles.' : 'None (0).'],
    ];
  }
  if (model.grid) {
    const g = model.grid;
    return [
      ['States', `The free cells of the ${g.width} x ${g.height} grid.`],
      ['Initial state', `The start cell (S): ${model.start ?? '-'}.`],
      ['Actions', g.moves === 8 ? 'Move to one of the 8 neighbours (no cutting corners of walls).' : 'Move up, down, left or right.'],
      ['Cost', g.moves === 8 ? 'The cost of the cell entered (1 to 9), times 1.41 for diagonal moves.' : 'The cost of the cell entered (1 to 9).'],
      ['Goal', `The goal cell (G): ${model.goal ?? '-'}.`],
      ['Heuristic', model.heuristic === 'distance' ? 'Manhattan or octile distance to the goal, times the lowest cell cost.' : 'None (0).'],
    ];
  }
  return [
    ['States', `The ${model.nodes.length} states of the graph.`],
    ['Initial state', model.start ?? '-'],
    ['Actions', `Follow one of the ${model.edges.length} ${model.directed ? 'directed' : 'undirected'} edges.`],
    ['Cost', model.objectives ? `Two costs per edge (${model.objectives.join(' and ')}): the answer is the set of routes no other beats on both.` : 'The weight of the edge.'],
    ['Goal', model.goal ?? '-'],
    ['Heuristic', model.heuristic === 'distance' ? 'Straight-line distance between positions, scaled not to overestimate.' : model.heuristic === 'table' ? 'The values of the table (h lines).' : 'None (0).'],
  ];
}

function lines(body: string, keyword: string): string[] {
  return body.split('\n').map((l) => l.replace(/#.*/, '').trim()).filter((l) => l.startsWith(keyword + ' ') || l === keyword)
    .map((l) => l.slice(keyword.length).trim());
}

function textFormulation(model: GraphModel): [string, string][] {
  const p = model.text!;
  const body = runtimeBody(p);
  switch (p.kind) {
    case 'machine': {
      const vars = lines(body, 'var');
      const actions = lines(body, 'action').map((a) => a.split(/[:(\s]/)[0]);
      const h = lines(body, 'heuristic');
      const cost = lines(body, 'cost');
      return [
        ['States', `Values of the variables: ${vars.join('; ') || '-'}.`],
        ['Initial state', lines(body, 'start').join(' ') || '-'],
        ['Actions', `${actions.join(', ') || '-'}: each applies when its condition holds, for every value of its parameters.`],
        ['Cost', cost.length ? `${cost[0]} (unless the action has its own cost).` : 'Each action costs 1, unless it has its own cost.'],
        ['Goal', lines(body, 'goal')[0] ?? '-'],
        ['Heuristic', h[0] ?? 'None (0).'],
      ];
    }
    case 'planning': {
      const objects = lines(body, 'objects');
      const actions = lines(body, 'action').map((a) => a.split('(')[0]);
      const heuristic = option(p, 'heuristic');
      return [
        ['States', `Sets of facts (STRIPS): the facts true in the state, over the objects ${objects.join('; ')}.`],
        ['Initial state', lines(body, 'init').join(' ') || '-'],
        ['Actions', `${actions.join(', ')}, for every combination of objects of their parameters (grounded); an action applies when its preconditions are true, and adds and deletes facts.`],
        ['Cost', 'Each action costs 1, unless it has a cost line.'],
        ['Goal', `States where these facts are true: ${lines(body, 'goal').join(' ')}.`],
        ['Heuristic', heuristic === 'none' ? 'None (0).' : `${heuristic === 'goalcount' ? 'Goal facts not true yet' : heuristic === 'max' ? 'h_max' : heuristic === 'add' ? 'h_add' : 'h_FF'}, computed on the problem without delete lists.`],
      ];
    }
    case 'sokoban':
      return [
        ['States', 'The cell of the player and the cells of the boxes.'],
        ['Initial state', 'The level.'],
        ['Actions', `Walk up, down, left or right, or push a box that way if the cell behind it is free${option(p, 'deadlocks') === 'true' ? ' (pushes into a corner that is not a goal are pruned)' : ''}.`],
        ['Cost', 'Each move costs 1.'],
        ['Goal', 'Every box on a goal square.'],
        ['Heuristic', option(p, 'heuristic') === 'on' ? 'Sum of the distances of the boxes to their nearest goal.' : 'None (0).'],
      ];
    case 'sudoku': {
      const { size, cells } = parseSudoku(body);
      return [
        ['States', 'Partly filled boards (constraint satisfaction: a partial assignment of the variables).'],
        ['Initial state', `The given board: ${[...cells].filter((c) => c !== '.').length} of ${size * size} cells.`],
        ['Actions', `Fill ${option(p, 'mrv') === 'true' ? 'the cell with the fewest values left' : 'the first empty cell'} with a value that doesn't repeat in its row, column or box${option(p, 'forward') === 'true' ? ', and that leaves a value for every other empty cell (forward checking)' : ''}.`],
        ['Cost', 'Each step costs 1: every solution costs the number of empty cells.'],
        ['Goal', 'A full board.'],
        ['Heuristic', option(p, 'heuristic') === 'on' ? 'The number of empty cells.' : 'None (0).'],
      ];
    }
    case 'tsp': {
      const cities = parseCities(body);
      if (option(p, 'formulation') === 'tour') {
        return [
          ['States', `Full tours of the ${cities.length} cities.`],
          ['Initial state', `The cities in order: ${cities.map((c) => c.name).join(', ')}.`],
          ['Actions', '2-opt moves: reverse a part of the tour.'],
          ['Score', 'The length of the tour: local search minimizes it (moves cost nothing).'],
          ['Goal', 'None: the search stops when it can\'t improve; the best tour seen is the answer.'],
        ];
      }
      return [
        ['States', `Partial tours from ${cities[0]?.name ?? '-'}, like A,C,B.`],
        ['Initial state', cities[0]?.name ?? '-'],
        ['Actions', 'Go to a city not visited yet; after the last one, return to the first.'],
        ['Cost', 'The straight-line distance.'],
        ['Goal', 'A closed tour: every city visited, back at the first.'],
        ['Heuristic', option(p, 'heuristic') === 'on' ? 'Weight of a minimum spanning tree of the cities left, the current one and the first.' : 'None (0).'],
      ];
    }
    case 'alignment': {
      const [a, b] = body.split('\n').map((l) => l.trim());
      return [
        ['States', `Pairs i,j: the first i characters of ${a} aligned with the first j of ${b}.`],
        ['Initial state', '0,0'],
        ['Actions', 'Align the next characters (A/G), or a character with a gap (A/- or -/G).'],
        ['Cost', `0 for equal characters, ${option(p, 'mismatch')} for different ones, ${option(p, 'gap')} for a gap.`],
        ['Goal', `${a.length},${b.length}`],
        ['Heuristic', option(p, 'heuristic') === 'on' ? 'gap x |(n - i) - (m - j)|: the gaps needed to finish.' : 'None (0).'],
      ];
    }
    case 'mapf': {
      const g = parseAgents(body);
      return [
        ['States', `Joint search: the cells of the ${g.starts.length} agents at once. CBS: a tree of constraints ("agent a can't be at x,y at time t"), with a path per agent.`],
        ['Initial state', `The starts: ${g.starts.join(' ')}.`],
        ['Actions', 'Every agent moves to a free neighbour or waits, at the same time; two agents can\'t be in the same cell or swap cells.'],
        ['Cost', 'Sum of costs: each step costs 1 per agent that hasn\'t finished at its goal.'],
        ['Goal', `Every agent at its goal: ${g.goals.join(' ')}.`],
        ['Heuristic', option(p, 'heuristic') === 'on' ? 'Sum of the distances of the agents to their goals, each alone.' : 'None (0).'],
      ];
    }
  }
  return [['Problem', KINDS[(p as { kind: keyof typeof KINDS }).kind].label]];
}
