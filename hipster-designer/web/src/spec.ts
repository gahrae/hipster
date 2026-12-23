import { type AlgorithmDef, type ParamValues, cleanParams } from './algorithms.ts';
import { distanceScale, heuristicValues } from './heuristic.ts';
import { type GraphModel } from './model.ts';
import { KINDS, option, runtimeBody } from './textproblem.ts';

/** Text sent to the Java runtime (see GraphProblemSpec.java). */
export function toRuntimeSpec(model: GraphModel, def: AlgorithmDef, params: ParamValues, limit: number): string {
  if (model.text) {
    const p = model.text;
    const lines = [`problem ${p.kind}`];
    for (const o of KINDS[p.kind].options) {
      // Without a heuristic algorithm, the problem estimates 0 (like the generated code)
      const value = o.name === 'heuristic' && !def.usesHeuristic ? 'none' : option(p, o.name);
      lines.push(`option ${o.name} ${value}`);
    }
    if (p.kind === 'machine') lines.push(`option heuristic ${def.usesHeuristic ? 'on' : 'none'}`);
    if (p.kind === 'tsp') lines.push(`seed ${option(p, 'seed')}`);
    lines.push(`algorithm ${def.id}`);
    for (const [name, value] of Object.entries(cleanParams(def, params))) lines.push(`param ${name} ${value}`);
    lines.push(`limit ${limit}`);
    for (const line of runtimeBody(p).split('\n')) lines.push('|' + line);
    return lines.join('\n') + '\n';
  }
  if (model.queens) {
    const q = model.queens;
    const lines = [`queens ${q.size}`, `start ${q.start.join(',')}`, `seed ${q.seed}`, `algorithm ${def.id}`];
    for (const [name, value] of Object.entries(cleanParams(def, params))) lines.push(`param ${name} ${value}`);
    lines.push(`limit ${limit}`);
    return lines.join('\n') + '\n';
  }
  if (model.puzzle) {
    const p = model.puzzle;
    const lines = [`puzzle ${p.size}`, `start ${p.start}`, `goal ${p.goal}`, `heuristic ${def.usesHeuristic ? p.heuristic : 'none'}`, `algorithm ${def.id}`];
    for (const [name, value] of Object.entries(cleanParams(def, params))) lines.push(`param ${name} ${value}`);
    lines.push(`limit ${limit}`);
    return lines.join('\n') + '\n';
  }
  const lines = [`graph ${model.directed ? 'directed' : 'undirected'}`];
  if (model.objectives) lines.push('objectives 2');
  for (const e of model.edges) lines.push(model.objectives ? `edge ${e.from} ${e.to} ${e.weight} ${e.weight2 ?? 1}` : `edge ${e.from} ${e.to} ${e.weight}`);
  lines.push(`start ${model.start}`, `goal ${model.goal}`);
  for (const [state, value] of Object.entries(heuristicValues(model))) lines.push(`h ${state} ${value}`);
  if (def.pairHeuristic && (model.pairScale || model.heuristic === 'distance')) {
    const scale = model.pairScale ?? distanceScale(model);
    if (scale > 0) {
      lines.push(`hscale ${scale}`);
      for (const n of model.nodes) if (n.x !== undefined && n.y !== undefined) lines.push(`pos ${n.name} ${n.x} ${n.y}`);
    }
  }
  lines.push(`algorithm ${def.id}`);
  for (const [name, value] of Object.entries(cleanParams(def, params))) lines.push(`param ${name} ${value}`);
  lines.push(`limit ${limit}`);
  return lines.join('\n') + '\n';
}
