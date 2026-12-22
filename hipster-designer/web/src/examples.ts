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
    id: 'grid',
    name: 'Grid with walls',
    description: 'A small maze as a graph. Compare how many states BFS, Dijkstra and A* expand.',
    algorithm: 'astar',
    text: "# A 7 x 5 grid with walls: each move costs 1.\n# The straight-line heuristic is computed from the positions.\nundirected\nstart c0_4\ngoal c6_0\nheuristic distance\n\nc0_0 -- c1_0\nc0_0 -- c0_1\nc1_0 -- c2_0\nc1_0 -- c1_1\nc2_0 -- c2_1\nc4_0 -- c5_0\nc4_0 -- c4_1\nc5_0 -- c6_0\nc5_0 -- c5_1\nc6_0 -- c6_1\nc0_1 -- c1_1\nc0_1 -- c0_2\nc1_1 -- c2_1\nc1_1 -- c1_2\nc2_1 -- c2_2\nc4_1 -- c5_1\nc4_1 -- c4_2\nc5_1 -- c6_1\nc6_1 -- c6_2\nc0_2 -- c1_2\nc0_2 -- c0_3\nc1_2 -- c2_2\nc4_2 -- c4_3\nc6_2 -- c6_3\nc0_3 -- c0_4\nc3_3 -- c4_3\nc3_3 -- c3_4\nc4_3 -- c4_4\nc6_3 -- c6_4\nc0_4 -- c1_4\nc1_4 -- c2_4\nc2_4 -- c3_4\nc3_4 -- c4_4\n\npos c0_0 60 60\npos c1_0 150 60\npos c2_0 240 60\npos c4_0 420 60\npos c5_0 510 60\npos c6_0 600 60\npos c0_1 60 150\npos c1_1 150 150\npos c2_1 240 150\npos c4_1 420 150\npos c5_1 510 150\npos c6_1 600 150\npos c0_2 60 240\npos c1_2 150 240\npos c2_2 240 240\npos c4_2 420 240\npos c6_2 600 240\npos c0_3 60 330\npos c3_3 330 330\npos c4_3 420 330\npos c6_3 600 330\npos c0_4 60 420\npos c1_4 150 420\npos c2_4 240 420\npos c3_4 330 420\npos c4_4 420 420\npos c6_4 600 420\n",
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
];
