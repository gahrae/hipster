import type { Analysis } from './analysis.ts';
import type { GraphModel } from './model.ts';

/**
 * Link to the algorithm guide ("Which Hipster4j algorithm should I use?") with the answers the
 * designer knows from the problem. The guide uses the answers that apply, in its own order, and
 * asks the rest (for example how good the path must be).
 */
export function guideLink(model: GraphModel, analysis: Analysis, base = '../algorithm-guide.html'): string {
  // N-Queens: a solution, with local optima, few neighbours, and random boards are easy to make
  if (model.objectives) return base + '#goal=multi&from=designer';
  if (model.queens) return base + '#goal=solution&traps=yes&neighbours=few&restart=yes&from=designer';
  const weights = new Set(model.edges.map((e) => e.weight));
  const answers: [string, string][] = [
    ['goal', 'path'],
    ['changes', 'static'],
    ['costs', analysis.negativeWeights ? 'negative' : weights.size <= 1 ? 'equal' : 'positive'],
    ['heuristic', (model.puzzle ? model.puzzle.heuristic : model.heuristic) === 'none' ? 'none' : analysis.overestimates ? 'rough' : 'admissible'],
    // The designer's problems fit in memory, and it knows the goal and the edges into each state
    ['memory', 'plenty'],
    ['backward', 'yes'],
    ['from', 'designer'],
  ];
  return base + '#' + answers.map(([k, v]) => `${k}=${v}`).join('&');
}
