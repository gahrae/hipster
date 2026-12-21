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

package es.usc.citius.hipster.examples;

import es.usc.citius.hipster.algorithm.Hipster;
import org.junit.Test;

import java.io.File;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Checks that the algorithm selection guide ({@code docs/algorithm-guide.html}) is in sync
 * with the code: it only names factory methods that exist, it mentions every factory method
 * of {@link Hipster}, and its references to the maze visualizer match the algorithms there.
 */
public class AlgorithmGuideTest {

    private static String guide() throws Exception {
        // Tests run from the module directory
        File file = new File("../docs/algorithm-guide.html");
        assertTrue("Guide not found: " + file.getAbsolutePath(), file.exists());
        return new String(Files.readAllBytes(file.toPath()), "UTF-8");
    }

    private static Set<String> matches(String text, String regex) {
        Set<String> result = new HashSet<String>();
        Matcher m = Pattern.compile(regex).matcher(text);
        while (m.find()) {
            result.add(m.group(1));
        }
        return result;
    }

    private static Set<String> factoryMethods() {
        Set<String> result = new HashSet<String>();
        for (Method method : Hipster.class.getMethods()) {
            if (Modifier.isStatic(method.getModifiers()) && method.getName().startsWith("create")) {
                result.add(method.getName());
            }
        }
        return result;
    }

    @Test
    public void testFactoryMethodsExist() throws Exception {
        String guide = guide();
        Set<String> named = matches(guide, "factory: '(create\\w+)'");
        named.addAll(matches(guide, "Hipster\\.(create\\w+)"));
        assertFalse(named.isEmpty());
        Set<String> existing = factoryMethods();
        for (String name : named) {
            assertTrue("The guide names Hipster." + name + ", which does not exist", existing.contains(name));
        }
    }

    @Test
    public void testEveryFactoryMethodIsInTheGuide() throws Exception {
        String guide = guide();
        for (String name : factoryMethods()) {
            assertTrue("Add Hipster." + name + " to the algorithm guide", guide.contains(name));
        }
    }

    @Test
    public void testVisualizerAlgorithmsMatch() throws Exception {
        Set<String> labels = new HashSet<String>();
        for (String label : ASCIIMazeVisualizer.ALGORITHMS) {
            labels.add(label.trim());
        }
        Set<String> named = matches(guide(), "visualizer: '([^']*)'");
        for (String label : named) {
            assertTrue("The guide names a visualizer algorithm that does not exist: " + label, labels.contains(label));
        }
        for (String label : labels) {
            assertTrue("Add the visualizer algorithm to the guide: " + label, named.contains(label));
        }
    }
}
