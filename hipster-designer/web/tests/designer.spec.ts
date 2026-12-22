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
  await expect(page.getByTestId('code')).toContainText('assertEquals(Arrays.asList("Arad", "Sibiu", "Rimnicu_Vilcea", "Pitesti", "Bucharest"),');
  const download = page.waitForEvent('download');
  await page.getByRole('button', { name: 'Download Maven project' }).click();
  expect((await download).suggestedFilename()).toBe('GraphProblem.zip');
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
