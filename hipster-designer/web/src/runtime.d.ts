declare module '@runtime' {
  /** Runs an algorithm on a graph problem (see GraphProblemSpec.java); returns JSON. */
  export function runGraphSearch(spec: string): string;
  /** Plans with LPA*, D* Lite or AD* on "before", then repairs the path for "after" (see ReplanningRunner.java); returns JSON. */
  export function runReplanning(before: string, after: string): string;
}
