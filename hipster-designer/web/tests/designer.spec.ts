import { type Page, expect, test } from '@playwright/test';
import { makeFragment } from '../src/share.ts';

async function setText(page: Page, text: string) {
  await page.locator('.cm-content').click();
  await page.keyboard.press('ControlOrMeta+a');
  await page.keyboard.press('Delete');
  await page.locator('.cm-content').fill(text);
}

/** Position of a state on the screen. */
async function nodePosition(page: Page, name: string) {
  const box = (await page.getByTestId('canvas').boundingBox())!;
  const p = await page.evaluate((n) => {
    const cy = (window as unknown as { hipsterCanvas: { getElementById(id: string): { renderedPosition(): { x: number; y: number } } } }).hipsterCanvas;
    return cy.getElementById('n:' + n).renderedPosition();
  }, name);
  return { x: box.x + p.x, y: box.y + p.y };
}

test.beforeEach(async ({ page }) => {
  page.on('pageerror', (e) => { throw e; });
  await page.goto('/');
  await page.evaluate(() => localStorage.clear());
  await page.goto('/');
});

test('runs A* on the Romania example', async ({ page }) => {
  await expect(page.getByTestId('algorithm')).toHaveValue('astar');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 418, 4 edges.');
  await expect(page.getByTestId('result-path')).toHaveText('Arad → Sibiu → Rimnicu_Vilcea → Pitesti → Bucharest');
  await expect(page.getByTestId('step-info')).toHaveText('Step 6 of 6: Bucharest (g 418, h 0)');
  await page.getByRole('button', { name: 'First step' }).click();
  await page.getByRole('button', { name: 'Next step' }).click();
  await expect(page.getByTestId('step-info')).toHaveText('Step 1 of 6: Arad (g 0, h 366)');
});

test('edits the problem as text', async ({ page }) => {
  await setText(page, 'undirected\nstart S\ngoal G\nS -- A 1\nA -- G 1\nS -- G 5\n');
  await expect(page.getByTestId('problems')).toHaveCount(0);
  await page.getByTestId('algorithm').selectOption('dijkstra');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('S → A → G');

  // An invalid line keeps the last valid graph and marks the result as out of date
  await page.locator('.cm-content').press('ControlOrMeta+End');
  await page.keyboard.type('A ~ G');
  await expect(page.getByText('The text has errors; the canvas shows the last valid graph.')).toBeVisible();
  await expect(page.getByTestId('run')).toBeDisabled();
});

test('draws a graph on the canvas', async ({ page }) => {
  await page.getByTestId('examples').selectOption('new');
  const canvas = (await page.getByTestId('canvas').boundingBox())!;
  for (const [x, y] of [[100, 200], [500, 200], [300, 350]]) {
    await page.mouse.dblclick(canvas.x + x, canvas.y + y);
    await page.waitForTimeout(400);
  }
  await expect(page.locator('.cm-content')).toContainText('start A');
  await expect(page.locator('.cm-content')).toContainText('goal B');

  await page.getByRole('button', { name: 'Connect' }).click();
  for (const [a, b] of [['A', 'C'], ['C', 'B'], ['A', 'B']]) {
    const pa = await nodePosition(page, a);
    await page.mouse.click(pa.x, pa.y);
    const pb = await nodePosition(page, b);
    await page.mouse.click(pb.x, pb.y);
  }
  await expect(page.locator('.cm-content')).toContainText('A -- C');
  // The last edge created is selected: make it expensive
  await page.getByTestId('edge-weight').fill('5');
  await page.getByTestId('edge-weight').press('Enter');
  await expect(page.locator('.cm-content')).toContainText('A -- B 5');

  await page.getByTestId('algorithm').selectOption('dijkstra');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('A → C → B');

  // Undo the weight change
  await page.getByTestId('canvas').focus();
  await page.keyboard.press('ControlOrMeta+z');
  await expect(page.locator('.cm-content')).not.toContainText('A -- B 5');
  await expect(page.getByText('The problem or the algorithm changed since this run.')).toBeVisible();
});

test('generates the Java code and the test', async ({ page }) => {
  await page.getByTestId('code-tab').click();
  await expect(page.getByTestId('code')).toContainText('Hipster.createAStar(problem()).search(GOAL).getGoalNode();');
  await page.getByRole('tab', { name: 'GraphProblemTest.java' }).click();
  await expect(page.getByTestId('test-hint')).toBeVisible();
  await page.getByRole('tab', { name: 'Run' }).click();
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toBeVisible();
  await page.getByTestId('code-tab').click();
  await page.getByRole('tab', { name: 'GraphProblemTest.java' }).click();
  await expect(page.getByTestId('code')).toContainText('The designer found the path Arad, Sibiu, Rimnicu_Vilcea, Pitesti, Bucharest (cost 418).');
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Download Maven project' }).click();
  expect((await download).suggestedFilename()).toBe('GraphProblem.zip');
  await page.getByRole('tab', { name: 'README.md' }).click();
  await expect(page.getByTestId('code')).toContainText('mvn compile exec:java');
  await expect(page.getByTestId('code')).toContainText('[Open this problem in the designer](http://localhost:4173/#g=');
});

test('opens a shared link', async ({ page }) => {
  await page.goto('/' + makeFragment('directed\nstart X\ngoal Z\nX -> Y 2\nY -> Z 2\nX -> Z 9\n', 'bfs'));
  await expect(page.getByTestId('algorithm')).toHaveValue('bfs');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('X → Z');
  await expect(page.getByTestId('result-summary')).toContainText('cost 9');
});

test('handles negative weights with Bellman-Ford', async ({ page }) => {
  await page.getByTestId('examples').selectOption('negative');
  await expect(page.getByTestId('algorithm')).toHaveValue('bellmanford');
  await expect(page.locator('option[value="dijkstra"]')).toBeDisabled();
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('S → B → A → C → T');
  await expect(page.getByTestId('result-summary')).toContainText('cost 7');
});

test('cancels a long search', async ({ page }) => {
  const names = 'ABCDEFGHIJKL'.split('');
  const edges = names.flatMap((a) => names.filter((b) => b !== a).map((b) => `${a} -> ${b}`));
  await setText(page, `directed\nstart A\ngoal Z\n${edges.join('\n')}\nZ -> A\n`);
  await page.getByTestId('algorithm').selectOption('iddfs');
  await page.getByLabel('Prune revisited states').uncheck();
  await page.getByLabel('Step limit').fill('1000000000');
  await page.getByLabel('Step limit').press('Enter');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('run')).toHaveText('Running…');
  await page.getByRole('button', { name: 'Cancel' }).click();
  await expect(page.getByRole('status')).toHaveText('Search cancelled');
  await expect(page.getByTestId('run')).toHaveText('Run');
  // A new worker runs the next search
  await page.getByTestId('algorithm').selectOption('bfs');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toHaveText('No path to the goal.');
});

/** Screen position of the centre of a grid cell. */
async function cellPosition(page: Page, x: number, y: number, width: number, height: number) {
  const box = (await page.getByTestId('grid-canvas').boundingBox())!;
  const size = Math.max(4, Math.min(48, Math.floor(Math.min((box.width - 16) / width, (box.height - 16) / height))));
  const ox = Math.floor((box.width - size * width) / 2);
  const oy = Math.floor((box.height - size * height) / 2);
  return { x: box.x + ox + (x + 0.5) * size, y: box.y + oy + (y + 0.5) * size };
}

test('paints a grid and searches it', async ({ page }) => {
  await page.getByTestId('problem-type').selectOption('grid');
  await expect(page.locator('.cm-content')).toContainText('grid 8');
  await page.getByLabel('Moves').selectOption('4');

  // Drag a wall down column 10, leaving the bottom row open
  const from = await cellPosition(page, 10, 0, 20, 12);
  const to = await cellPosition(page, 10, 10, 20, 12);
  await page.mouse.move(from.x, from.y);
  await page.mouse.down();
  await page.mouse.move(to.x, to.y, { steps: 20 });
  await page.mouse.up();
  await expect(page.locator('.cm-content')).toContainText('..........X.........');

  await page.getByTestId('algorithm').selectOption('astar');
  await page.getByTestId('run').click();
  // Down 5 rows, along 19 columns and up 5 rows
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 29, 29 edges.');

  // Hovering shows the cell, its cost and its estimate
  const cell = await cellPosition(page, 3, 2, 20, 12);
  await page.mouse.move(cell.x, cell.y);
  await expect(page.getByTestId('grid-status')).toHaveText('Cell 3,2: cost 1, h 20, expanded');

  // Undo removes the wall
  await page.keyboard.press('ControlOrMeta+z');
  await expect(page.locator('.cm-content')).not.toContainText('X');
});

test('runs the maze example and generates its code', async ({ page }) => {
  await page.getByTestId('examples').selectOption('maze');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found');  await page.getByTestId('code-tab').click();
  await expect(page.getByTestId('code')).toContainText('private static final String[] MAP = {');
});

test('reports grid errors in the text', async ({ page }) => {
  await setText(page, 'grid 8\nS..S..G\n');
  await expect(page.getByText('The text has errors; the canvas shows the last valid graph.')).toBeVisible();
  await page.locator('.cm-lintRange-error').first().hover();
  await expect(page.getByText('There is more than one S: the grid has one start')).toBeVisible();
  await expect(page.getByTestId('run')).toBeDisabled();
});

test('opens with the algorithm chosen in the algorithm guide', async ({ page }) => {
  await page.goto('/#a=dijkstra');
  await expect(page.getByTestId('algorithm')).toHaveValue('dijkstra');
  await expect(page.locator('.cm-content')).toContainText('Arad');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 418');
  // and the other way: the guide link says what the designer knows
  await expect(page.getByTestId('guide-link')).toHaveAttribute('href',
    '../algorithm-guide.html#goal=path&changes=static&costs=positive&heuristic=admissible&memory=plenty&backward=yes&from=designer');
});

test.describe('algorithm guide', () => {
  const guide = 'file://' + new URL('../../../docs/algorithm-guide.html', import.meta.url).pathname;

  test('starts with the answers from the designer and links back to it', async ({ page }) => {
    await page.goto(guide + '#goal=path&changes=static&costs=positive&heuristic=admissible&memory=plenty&backward=yes&from=designer');
    await expect(page.getByText('Some answers come from your problem')).toBeVisible();
    await expect(page.getByRole('heading', { name: 'How good must the path be?' })).toBeVisible();
    await page.locator('.option', { hasText: 'The cheapest path, guaranteed' }).click();
    await page.locator('.option', { hasText: 'Only the cheapest path' }).click();
    await expect(page.locator('#result-title')).toContainText('A*');
    await expect(page.getByRole('link', { name: 'Open A* in the problem designer' }).first())
      .toHaveAttribute('href', 'https://gahrae.github.io/hipster/designer/#a=astar');
    await expect(page.getByRole('link', { name: 'Try A* in the designer' })).toHaveAttribute('href', 'https://gahrae.github.io/hipster/designer/#a=astar');
    // Going back asks the last question that was answered from the designer
    await page.getByRole('button', { name: '← Back' }).click();
    await expect(page.locator('#question-title')).toBeVisible();
  });

  test('links the table to the designer', async ({ page }) => {
    await page.goto(guide);
    await page.getByText('All algorithms at a glance').click();
    const row = page.locator('#table tr', { hasText: 'Greedy' }).first();
    await expect(row.getByRole('link', { name: 'Open' })).toHaveAttribute('href', 'https://gahrae.github.io/hipster/designer/#a=gbfs');
  });
});

test('moves, resizes and hides the side panels', async ({ page }) => {
  const canvasWidth = async () => (await page.getByTestId('canvas').boundingBox())!.width;
  const before = await canvasWidth();
  await page.getByRole('button', { name: 'Hide the Problem panel' }).click();
  await expect(page.getByRole('button', { name: 'Show the Problem panel' })).toBeVisible();
  expect(await canvasWidth()).toBeGreaterThan(before + 250);

  // The Search panel goes to the left of the canvas
  await page.getByRole('button', { name: 'Move the Search panel left' }).click();
  const slots = page.locator('main > *');
  await expect(slots.nth(0)).toHaveAttribute('data-panel', 'problem');
  await expect(slots.nth(1)).toHaveAttribute('data-panel', 'search');
  await expect(slots.nth(2)).toHaveClass(/center/);

  const separator = page.getByRole('separator', { name: 'Resize the Search panel' });
  await separator.focus();
  await page.keyboard.press('Shift+ArrowRight');
  await expect(separator).toHaveAttribute('aria-valuenow', '420');

  // The layout is kept
  await page.waitForFunction(() => localStorage.getItem('hipster-designer:layout')?.includes('420'));
  await page.reload();
  await expect(slots.nth(1)).toHaveAttribute('data-panel', 'search');
  await expect(page.getByRole('button', { name: 'Show the Problem panel' })).toBeVisible();
  await page.getByRole('button', { name: 'Show the Problem panel' }).click();
  await expect(page.getByRole('button', { name: 'Hide the Problem panel' })).toBeVisible();
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 418');
});

test('compares algorithms on the same problem', async ({ page }) => {
  await page.getByTestId('compare-tab').click();
  await page.getByTestId('compare-run').click();
  const table = page.getByTestId('compare-table');
  await expect(table.locator('tbody tr')).toHaveCount(6);
  await expect(page.getByTestId('compare-run')).toHaveText(/^Compare 6 algorithms$/);
  await expect(table.locator('tr[data-algorithm="astar"] td').nth(1)).toHaveText('418');
  await expect(table.locator('tr[data-algorithm="astar"] td.best')).toHaveCount(1);
  await expect(table.locator('tr[data-algorithm="bfs"] td').nth(1)).toHaveText('450 +8%');
  // A* explores less than Dijkstra
  const steps = async (id: string) => Number(await table.locator(`tr[data-algorithm="${id}"] td`).nth(3).textContent());
  expect(await steps('astar')).toBeLessThan(await steps('dijkstra'));

  // Replay one of them step by step
  await page.getByRole('button', { name: 'Replay A*' }).click();
  await expect(page.getByTestId('algorithm')).toHaveValue('astar');
  await expect(page.getByTestId('step-info')).toHaveText('Step 6 of 6: Bucharest (g 418, h 0)');
});

test('draws the paths of several algorithms on a grid', async ({ page }) => {
  await page.getByTestId('examples').selectOption('terrain');
  await page.getByTestId('compare-tab').click();
  await page.getByTestId('compare-run').click();
  await expect(page.getByTestId('compare-table').locator('tbody tr')).toHaveCount(6);
  await page.getByLabel('Draw every path on the grid').check();
  await expect(page.locator('.swatch')).toHaveCount(6);});

test('repairs the path with LPA* after a road gets longer', async ({ page }) => {
  await page.getByTestId('algorithm').selectOption('lpastar');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('Arad → Sibiu → Rimnicu_Vilcea → Pitesti → Bucharest');
  const text = await page.evaluate(() => (document.querySelector('.cm-content') as HTMLElement).innerText);
  await setText(page, text.replace('Bucharest -- Pitesti 101', 'Bucharest -- Pitesti 500'));
  await expect(page.getByTestId('replan-box')).toBeVisible();
  await page.getByTestId('replan').click();
  await expect(page.getByTestId('result-path')).toHaveText('Arad → Sibiu → Fagaras → Bucharest');
  await expect(page.getByTestId('replan-summary')).toContainText('Repaired after 2 changed edges');
  await expect(page.getByTestId('replan-box')).toHaveCount(0);
});

test('improves the path with AD*, then repairs it', async ({ page }) => {
  await page.getByTestId('algorithm').selectOption('adstar');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-path')).toHaveText('Arad → Sibiu → Rimnicu_Vilcea → Pitesti → Bucharest');
  const text = await page.evaluate(() => (document.querySelector('.cm-content') as HTMLElement).innerText);
  await setText(page, text.replace('Bucharest -- Pitesti 101', 'Bucharest -- Pitesti 500'));
  await page.getByTestId('replan').click();
  await expect(page.getByTestId('result-path')).toHaveText('Arad → Sibiu → Fagaras → Bucharest');
  await expect(page.getByTestId('replan-summary')).toContainText('Repaired after 2 changed edges');
});

test('repairs the path with D* Lite after painting a wall', async ({ page }) => {
  await setText(page, 'grid 4\nheuristic distance\n\nS.......\n........\n.......G\n');
  await page.getByTestId('algorithm').selectOption('dstarlite');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 9');
  await setText(page, 'grid 4\nheuristic distance\n\nS...X...\n....X...\n.......G\n');
  await page.getByTestId('replan').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 9');
  await expect(page.getByTestId('replan-summary')).toContainText('changed edges');
  await setText(page, 'grid 4\nheuristic distance\n\nS...X...\n....X...\n....X..G\n');
  await page.getByTestId('replan').click();
  await expect(page.getByTestId('result-summary')).toContainText('No path to the goal.');
});

test('solves the 8-puzzle and shows the boards', async ({ page }) => {
  await page.getByTestId('examples').selectOption('eightpuzzle');
  await expect(page.getByTestId('start-board')).toHaveAttribute('data-board', '_52/481/763');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 18');
  await expect(page.getByTestId('result-summary')).toContainText('18 moves');
  await page.getByRole('button', { name: 'Last step' }).click();
  await expect(page.getByTestId('path-boards').locator('.board')).toHaveCount(19);
  await expect(page.getByTestId('path-boards').locator('.board').last()).toHaveAttribute('data-board', '123/456/78_');
  // The Java code has the moves of the puzzle
  await page.getByTestId('code-tab').click();
  await expect(page.getByTestId('code')).toContainText('public static List<String> moves(String board)');
});

test('edits the puzzle by sliding tiles', async ({ page }) => {
  await page.getByTestId('examples').selectOption('new-puzzle');
  await setText(page, 'puzzle 3\nheuristic misplaced\nstart 123/456/78_\n');
  await expect(page.getByTestId('start-board')).toHaveAttribute('data-board', '123/456/78_');
  await page.getByTestId('start-board').getByRole('gridcell', { name: 'Tile 8' }).click();
  await page.getByTestId('start-board').getByRole('gridcell', { name: 'Tile 5' }).click();
  await expect(page.getByTestId('start-board')).toHaveAttribute('data-board', '123/4_6/758');
  await expect(page.locator('.cm-content')).toContainText('start 123/4_6/758');
  await page.getByTestId('algorithm').selectOption('bfs');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Path found: cost 2');
  await setText(page, 'puzzle 3\nstart 123/456/87_\n');
  await expect(page.getByTestId('problems')).toContainText("can't reach the goal");
});

test('solves 8 queens with local search and plots the score', async ({ page }) => {
  await page.getByTestId('examples').selectOption('queens');
  await expect(page.getByTestId('algorithm')).toHaveValue('hillclimbing');
  await expect(page.getByTestId('algorithm').locator('option[value="astar"]')).toHaveCount(0);
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('without a solution');
  await page.getByTestId('algorithm').selectOption('randomrestart');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('Solved: no queens attack each other');
  await expect(page.getByTestId('score-chart')).toBeVisible();
  await page.getByRole('button', { name: 'Last step' }).click();
  await expect(page.locator('[data-testid="current-queens"] .attacked')).toHaveCount(0);
  // Clicking the chart goes to that step
  await page.getByTestId('score-chart').click({ position: { x: 40, y: 50 } });
  await expect(page.getByTestId('current-queens')).toBeVisible();
  await page.getByTestId('code-tab').click();
  await expect(page.getByTestId('code')).toContainText('Hipster.createRandomRestartHillClimbing(generator, 20)');
});

test('moves a queen by clicking the start board', async ({ page }) => {
  await page.getByTestId('examples').selectOption('queens');
  await page.getByTestId('start-queens').getByRole('gridcell', { name: 'Row 2, column 3' }).click();
  await expect(page.getByTestId('start-queens')).toHaveAttribute('data-board', '0,2,0,0,0,0,0,0');
  await expect(page.locator('.cm-content')).toContainText('start 0 2 0 0 0 0 0 0');
});

test('opens a local search from the guide on N-Queens', async ({ page }) => {
  await page.goto('/#a=tabu');
  await expect(page.getByTestId('algorithm')).toHaveValue('tabu');
  await expect(page.getByTestId('queens-view')).toBeVisible();
});

test('finds the Pareto front of a graph with two costs', async ({ page }) => {
  await page.getByTestId('examples').selectOption('tradeoffs');
  await expect(page.getByTestId('algorithm')).toHaveValue('multiobjective');
  await page.getByTestId('run').click();
  await expect(page.getByTestId('result-summary')).toContainText('routes that no other route beats on both time and toll');
  const rows = page.getByTestId('front-row');
  expect(await rows.count()).toBeGreaterThan(1);
  await rows.nth(1).click();
  await expect(rows.nth(1)).toHaveClass(/current/);
  await page.getByTestId('code-tab').click();
  await expect(page.getByTestId('code')).toContainText('public final double toll;');
});

test.describe('problems written as text', () => {
  test('solves the water jugs as a state machine and shows the search tree', async ({ page }) => {
    await page.getByTestId('examples').selectOption('jugs');
    await expect(page.getByTestId('formulation')).toBeVisible();
    await page.getByTestId('algorithm').selectOption('bfs');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('Solution found: cost 6, 6 actions');
    await expect(page.getByTestId('text-view')).toBeVisible();
    await expect(page.getByTestId('ebf')).toBeVisible();
    await page.getByTestId('tree-tab').click();
    await expect(page.getByTestId('search-tree')).toBeVisible();
    expect(await page.locator('[data-testid="search-tree"] .solution').count()).toBeGreaterThan(1);
    await page.getByTestId('code-tab').click();
    await expect(page.getByTestId('code')).toContainText('StateMachine.parse(PROBLEM)');
  });

  test('plans with STRIPS and a planning heuristic', async ({ page }) => {
    await page.getByTestId('examples').selectOption('blocks');
    await page.getByTestId('algorithm').selectOption('astar');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('Solution found: cost 6');
    await page.getByTestId('code-tab').click();
    await expect(page.getByTestId('code')).toContainText('StripsProblem.parse(PROBLEM)');
  });

  test('pushes the boxes of a Sokoban level', async ({ page }) => {
    await page.getByTestId('examples').selectOption('sokoban');
    await page.getByTestId('algorithm').selectOption('astar');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('Solution found: cost 10');
    await expect(page.getByTestId('sokoban')).toBeVisible();
  });

  test('fills a Sudoku by backtracking', async ({ page }) => {
    await page.getByTestId('examples').selectOption('sudoku4');
    await page.getByTestId('algorithm').selectOption('dfs');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('cells filled');
    await expect(page.getByTestId('sudoku')).toBeVisible();
  });

  test('plans paths for several agents with CBS', async ({ page }) => {
    await page.getByTestId('examples').selectOption('mapf');
    await expect(page.getByTestId('algorithm')).toHaveValue('cbs');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText("sum of the agents' costs");
    await expect(page.getByTestId('agents')).toBeVisible();
    await page.getByTestId('code-tab').click();
    await expect(page.getByTestId('code')).toContainText('Hipster.createConflictBasedSearch(');
  });

  test('improves a tour of the cities with local search', async ({ page }) => {
    await page.getByTestId('examples').selectOption('tsp-local');
    await expect(page.getByTestId('algorithm')).toHaveValue('randomrestart');
    await expect(page.getByTestId('algorithm').locator('option[value="astar"]')).toHaveCount(0);
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('Best tour: length');
    await expect(page.getByTestId('tsp')).toBeVisible();
  });

  test('aligns two sequences', async ({ page }) => {
    await page.getByTestId('examples').selectOption('alignment');
    await page.getByTestId('algorithm').selectOption('astar');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('columns');
    await expect(page.getByTestId('alignment')).toBeVisible();
  });

  test('opens an example that fits an algorithm of the guide', async ({ page }) => {
    await page.goto('/#a=cbs');
    await expect(page.getByTestId('algorithm')).toHaveValue('cbs');
    await expect(page.getByTestId('agents')).toBeVisible();
  });

  test('finds the three shortest routes with Yen', async ({ page }) => {
    await page.getByTestId('examples').selectOption('romania-ksp');
    await expect(page.getByTestId('algorithm')).toHaveValue('ksp');
    await page.getByTestId('run').click();
    await expect(page.getByTestId('result-summary')).toContainText('cost 418');
  });
});

test('recommends CBS in the guide for several agents', async ({ page }) => {
  const guide = 'file://' + new URL('../../../docs/algorithm-guide.html', import.meta.url).pathname;
  await page.goto(guide);
  await page.locator('.option', { hasText: 'Paths for several agents that must not collide' }).click();
  await expect(page.locator('#result-title')).toContainText('Conflict-Based Search');
  await expect(page.getByRole('link', { name: 'Open Conflict-Based Search (CBS) in the problem designer' }).first())
    .toHaveAttribute('href', 'https://gahrae.github.io/hipster/designer/#a=cbs');
});
