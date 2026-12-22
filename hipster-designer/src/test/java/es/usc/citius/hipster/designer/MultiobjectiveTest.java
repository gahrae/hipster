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

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MultiobjectiveTest {

    // The graph of MultiobjectiveShortestPathTest: the front is v1-v3-v4-v6 (4, 10) and v1-v2-v6 (9, 3)
    static final String SPEC = "graph directed\nobjectives 2\nedge v1 v2 7 1\nedge v1 v3 1 7\nedge v1 v4 8 4\n"
            + "edge v2 v4 2 1\nedge v2 v6 2 2\nedge v3 v4 1 1\nedge v4 v5 6 4\nedge v4 v6 2 2\n"
            + "start v1\ngoal v6\nalgorithm multiobjective\n";

    static List<Double> numbers(String json, String field) {
        Matcher m = Pattern.compile("\"" + field + "\":\\[([^\\]]*)\\]").matcher(json);
        assertTrue(field + " in " + json, m.find());
        List<Double> out = new ArrayList<Double>();
        for (String s : m.group(1).split(",")) if (!s.isEmpty()) out.add(Double.parseDouble(s));
        return out;
    }

    @Test
    public void findsTheParetoFrontSortedByTheFirstCost() {
        String json = GraphSearchRunner.run(SPEC);
        assertTrue(json, json.contains("\"found\":true"));
        List<Double> front = numbers(json, "front");
        List<Double> nodes = numbers(json, "nodes");
        assertEquals(2, front.size());
        int a = front.get(0).intValue();
        int b = front.get(1).intValue();
        assertEquals(4d, nodes.get(a * 4 + 2), 0);
        assertEquals(10d, nodes.get(a * 4 + 3), 0);
        assertEquals(9d, nodes.get(b * 4 + 2), 0);
        assertEquals(3d, nodes.get(b * 4 + 3), 0);
    }

    @Test
    public void anUnreachableGoalHasAnEmptyFront() {
        String json = GraphSearchRunner.run(SPEC.replace("goal v6", "goal v1x").replace("edge v4 v5 6 4", "edge v4 v5 6 4\nedge v9 v1x 1 1"));
        assertTrue(json, json.contains("\"found\":false"));
        assertEquals(0, numbers(json, "front").size());
    }

    @Test
    public void onlyMultiobjectiveLSRunsOnTwoCosts() {
        assertTrue(GraphSearchRunner.run(SPEC.replace("multiobjective", "astar")).contains("Only Multiobjective LS"));
    }
}
