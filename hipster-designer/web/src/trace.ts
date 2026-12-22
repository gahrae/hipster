/** Result of a search run by the Java runtime (see GraphSearchRunner.java). */

export interface RunError {
  ok: false;
  error: string;
}

export interface RunSuccess {
  ok: true;
  found: boolean;
  limitReached: boolean;
  iterations: number;
  timeMs: number;
  goalNode?: number;
  states: string[];
  /** Four numbers per node: state, parent node (-1 for none), cost, estimation (null if none). */
  nodes: (number | null)[];
  /** Node returned at each step. */
  steps: number[];
  /** Nodes with the goal state, in order (several for ARA*). */
  solutions: number[];
}

export type RunResult = RunError | RunSuccess;

export class Trace {
  readonly result: RunSuccess;

  constructor(result: RunSuccess) {
    this.result = result;
  }

  get length(): number {
    return this.result.steps.length;
  }

  state(node: number): string {
    return this.result.states[this.result.nodes[node * 4] as number];
  }

  parent(node: number): number {
    return this.result.nodes[node * 4 + 1] as number;
  }

  cost(node: number): number | null {
    return this.result.nodes[node * 4 + 2];
  }

  estimate(node: number): number | null {
    return this.result.nodes[node * 4 + 3];
  }

  /** States of the path of a node, from the root of the search to the node. */
  path(node: number): string[] {
    const states: string[] = [];
    for (let n = node; n >= 0; n = this.parent(n)) states.push(this.state(n));
    return states.reverse();
  }

  nodeAt(step: number): number {
    return this.result.steps[step];
  }

  get goalNode(): number | undefined {
    return this.result.found ? this.result.goalNode : undefined;
  }

  get solutionPath(): string[] | undefined {
    const g = this.goalNode;
    return g === undefined ? undefined : this.path(g);
  }

  get solutionCost(): number | undefined {
    const g = this.goalNode;
    return g === undefined ? undefined : (this.cost(g) ?? undefined);
  }
}

/**
 * Number of times each state has been returned up to a step, updated incrementally as the
 * playback moves back and forth.
 */
export class ExpansionCounter {
  private readonly trace: Trace;
  readonly counts = new Map<string, number>();
  /** Number of steps applied (the step shown is position - 1). */
  position = 0;

  constructor(trace: Trace) {
    this.trace = trace;
  }

  moveTo(position: number): void {
    const target = Math.max(0, Math.min(position, this.trace.length));
    while (this.position < target) {
      const s = this.trace.state(this.trace.nodeAt(this.position++));
      this.counts.set(s, (this.counts.get(s) ?? 0) + 1);
    }
    while (this.position > target) {
      const s = this.trace.state(this.trace.nodeAt(--this.position));
      const c = (this.counts.get(s) ?? 0) - 1;
      if (c <= 0) this.counts.delete(s); else this.counts.set(s, c);
    }
  }
}
