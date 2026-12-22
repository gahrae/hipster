/** Examples gallery. */

export interface Example {
  id: string;
  name: string;
  description: string;
  algorithm: string;
  text: string;
}

export const EXAMPLES: Example[] = [
  {
    id: 'romania',
    name: 'Romania road map',
    description: 'The classic route-finding problem: from Arad to Bucharest, with straight-line distances as heuristic.',
    algorithm: 'astar',
    text: "# Road map of Romania (Russell and Norvig, \"Artificial Intelligence: A Modern Approach\").\n# The heuristic is the straight-line distance to Bucharest, in km.\nundirected\nstart Arad\ngoal Bucharest\nheuristic table\n\nArad -- Zerind 75\nArad -- Timisoara 118\nArad -- Sibiu 140\nBucharest -- Giurgiu 90\nBucharest -- Urziceni 85\nBucharest -- Fagaras 211\nBucharest -- Pitesti 101\nCraiova -- Drobeta 120\nCraiova -- Rimnicu_Vilcea 146\nCraiova -- Pitesti 138\nDrobeta -- Mehadia 75\nEforie -- Hirsova 86\nFagaras -- Sibiu 99\nHirsova -- Urziceni 98\nIasi -- Neamt 87\nIasi -- Vaslui 92\nLugoj -- Timisoara 111\nLugoj -- Mehadia 70\nOradea -- Zerind 71\nOradea -- Sibiu 151\nPitesti -- Rimnicu_Vilcea 97\nRimnicu_Vilcea -- Sibiu 80\nUrziceni -- Vaslui 142\n\nh Oradea 380\nh Zerind 374\nh Arad 366\nh Timisoara 329\nh Lugoj 244\nh Mehadia 241\nh Drobeta 242\nh Craiova 160\nh Rimnicu_Vilcea 193\nh Pitesti 100\nh Sibiu 253\nh Fagaras 176\nh Giurgiu 77\nh Urziceni 80\nh Hirsova 151\nh Eforie 161\nh Vaslui 199\nh Iasi 226\nh Neamt 234\nh Bucharest 0\n\npos Arad 50 173\npos Bucharest 544 437\npos Craiova 309 499\npos Drobeta 168 482\npos Eforie 803 491\npos Fagaras 392 242\npos Giurgiu 504 528\npos Hirsova 758 400\npos Iasi 661 150\npos Lugoj 168 354\npos Mehadia 173 418\npos Neamt 554 101\npos Oradea 114 46\npos Pitesti 416 371\npos Rimnicu_Vilcea 277 304\npos Sibiu 235 229\npos Timisoara 54 304\npos Urziceni 634 400\npos Vaslui 718 250\npos Zerind 77 110\n",
  },
  {
    id: 'maze',
    name: 'Maze (grid)',
    description: 'The first maze of the Hipster maze visualizer. Compare how many cells BFS, Dijkstra and A* explore.',
    algorithm: 'astar',
    text: "# The first maze of ASCIIMazeVisualizer. Moves in 8 directions; diagonal moves cost 1.41.\ngrid 8\nheuristic distance\n\nX.............XXXXXXXXX......................X\nX.............X.......X......................X\nX.............X...G..........................X\nX.............XXXXXXXXX......................X\nX............................................X\nX.XXXXXXXXXXXXXXXXXXXXXXXXX..XXXXXXX.XXX.....X\nX.XX.........................................X\nX.XXXXXXXXXXXXX...XXXXXXXXXXXX...XXXXXXX.....X\nX............XX..XX.........XX..XX...........X\nX...........XX..XX...........................X\nX..........XX..XX............................X\nX.........XX..XX.............................X\nX............................................X\nX............................................X\nX...................S........................X\nX............................................X\n",
  },
  {
    id: 'terrain',
    name: 'Terrain costs (grid)',
    description: 'Cells cost 1 to 9 to enter: a river (9) with two bridges, a swamp (3) and rough ground (2).',
    algorithm: 'astar',
    text: "# Digits are the cost of entering a cell: the river (9) has two bridges, the swamp costs 3.\ngrid 8\nheuristic distance\n\n...........99...........\n...........99...XXXX....\n................XXXX....\n...........99...XXXX....\n....33333..99...........\n....33333..99...........\n.S..33333..99.........G.\n....33333..99..XXXXXXX..\n....33333..99...........\n..............2222222...\n...........99.2222222...\n...........99...........\n",
  },
  {
    id: 'small',
    name: 'Small directed graph',
    description: 'Six states and seven weighted, directed edges.',
    algorithm: 'dijkstra',
    text: "# The example graph of the GraphBuilder documentation.\ndirected\nstart A\ngoal F\n\nA -> B 4\nA -> C 2\nB -> C 5\nB -> D 10\nC -> E 3\nD -> F 11\nE -> D 4\n\npos A 80 200\npos B 240 80\npos C 240 320\npos D 420 200\npos E 420 340\npos F 600 200\n",
  },
  {
    id: 'negative',
    name: 'Negative weights',
    description: 'Bellman-Ford finds the cheapest path when some weights are negative.',
    algorithm: 'bellmanford',
    text: "# Negative weights: Dijkstra and A* can't be used. Bellman-Ford finds the cheapest path.\n# Change C -> B to -4 to create a negative cycle.\ndirected\nstart S\ngoal T\n\nS -> A 4\nS -> B 5\nA -> C 3\nB -> A -3\nC -> B 1\nC -> T 2\nB -> T 8\n\npos S 80 200\npos A 260 100\npos B 260 300\npos C 440 100\npos T 600 220\n",
  },
  {
    id: 'eightpuzzle',
    name: '8-puzzle',
    description: 'Slide the tiles into the blank to reach the goal board: compare the heuristics.',
    algorithm: 'astar',
    text: "# The 8-puzzle: slide a tile into the blank (_) at each move, which costs 1. This board is 18 moves away.\n# Boards are written row by row, rows separated by '/'. Try the misplaced tiles heuristic, or none.\npuzzle 3\nheuristic manhattan\nstart _52/481/763\ngoal 123/456/78_\n",
  },
  {
    id: 'queens',
    name: '8 queens (local search)',
    description: 'Place 8 queens so that none attacks another: hill climbing gets stuck, restarts and tabu search escape.',
    algorithm: 'hillclimbing',
    text: "# 8 queens, all in the first column: 28 pairs attack each other. Hill climbing gets stuck in a local minimum;\n# try random-restart hill climbing, tabu search or simulated annealing.\nqueens 8\nstart 0 0 0 0 0 0 0 0\nseed 1\n",
  },
  {
    id: 'tradeoffs',
    name: 'Fast or cheap (two costs)',
    description: 'Each road has a time and a toll: Multiobjective LS finds every route that no other beats on both.',
    algorithm: 'multiobjective',
    text: "# Each road has two costs: minutes and toll. The toll roads are fast; the free roads are slow.\n# No route is best on both: Multiobjective LS finds the routes that no other route beats on both (the Pareto front).\nundirected\nobjectives time toll\nstart Home\ngoal Office\n\nHome -- A 10 2\nHome -- B 15 0\nHome -- D 30 0\nA -- C 8 4\nA -- D 12 0\nB -- D 10 0\nB -- E 9 0\nC -- F 7 3\nC -- D 6 1\nD -- F 14 0\nD -- E 8 0\nE -- Office 25 0\nF -- Office 9 2\nD -- Office 28 0\n\npos Home 60 220\npos A 200 100\npos B 200 340\npos C 360 60\npos D 360 220\npos E 360 360\npos F 520 140\npos Office 660 220\n",
  },
];
