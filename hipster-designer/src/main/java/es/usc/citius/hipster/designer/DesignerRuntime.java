/*
 * Copyright 2014 CITIUS <http://citius.usc.es>, University of Santiago de Compostela.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */

package es.usc.citius.hipster.designer;

import org.teavm.jso.JSExport;

/**
 * Entry point of the code compiled to JavaScript by TeaVM. The methods annotated with
 * {@link JSExport} are exported by the generated ES module, which the designer page runs
 * in a Web Worker.
 */
public final class DesignerRuntime {

    private DesignerRuntime() {
    }

    public static void main(String[] args) {
        // Nothing to do: the page calls the exported methods
    }

    /**
     * Runs an algorithm on a graph problem.
     *
     * @param problem problem and algorithm, in the format described in {@link GraphProblemSpec}
     * @return JSON with the result and the nodes returned by the algorithm, step by step
     */
    @JSExport
    public static String runGraphSearch(String problem) {
        return GraphSearchRunner.run(problem);
    }

    /**
     * Runs LPA* or D* Lite on a problem, changes it to another one and records how the algorithm
     * repairs its path.
     *
     * @param before problem of the first search
     * @param after the same problem with other edges or weights
     * @return JSON like {@link #runGraphSearch}, with the steps of the replanning and a
     *         {@code replanning} object (steps of the first search and of a new search)
     */
    @JSExport
    public static String runReplanning(String before, String after) {
        return ReplanningRunner.run(before, after);
    }
}
