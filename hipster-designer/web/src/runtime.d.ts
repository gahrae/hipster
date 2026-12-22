declare module '@runtime' {
  /** Runs an algorithm on a graph problem (see GraphProblemSpec.java); returns JSON. */
  export function runGraphSearch(spec: string): string;
}
