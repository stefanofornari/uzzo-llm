/*
 * Copyright 2026 Uzzo LLM project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ste.llm.tools;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Provides the declared-resources lookup used by the tool-specific tests and
 * checks it.
 */
public class DeclaredResourcesTest {

    /**
     * Returns the names of the given type declared by a tool: the union of
     * class-level and method-level declarations over the whole hierarchy.
     */
    public static Set<String> declared(final Class<?> tool, final ResourceType type) {
        final Set<String> names = new TreeSet<>();
        for (Class<?> c = tool; c != null; c = c.getSuperclass()) {
            collect(c.getAnnotation(ToolResources.class), type, names);
            for (final Method m : c.getDeclaredMethods()) {
                collect(m.getAnnotation(ToolResources.class), type, names);
            }
        }
        return names;
    }

    /**
     * Returns the names of the given type declared on the class only.
     */
    public static Set<String> declaredOnClass(final Class<?> tool, final ResourceType type) {
        final Set<String> names = new TreeSet<>();
        collect(tool.getAnnotation(ToolResources.class), type, names);
        return names;
    }

    private static void collect(final ToolResources r, final ResourceType type, final Set<String> names) {
        if (r == null) {
            return;
        }
        for (final ToolResource e : r.value()) {
            if (e.type() == type) {
                names.addAll(Set.of(e.names()));
            }
        }
    }

    @ToolResources(@ToolResource(type = VARIABLES, names = {"A"}))
    static class Base {
        @ToolResources(@ToolResource(type = VARIABLES, names = {"B"}))
        public void op() {
        }
    }

    @ToolResources(@ToolResource(type = VARIABLES, names = {"C"}))
    static class Derived extends Base {
    }

    @Test
    public void declared_unions_class_method_and_inherited_declarations() {
        then(declared(Derived.class, VARIABLES)).containsExactly("A", "B", "C");
    }

    @Test
    public void declared_filters_by_type_and_class_level() {
        then(declared(Derived.class, PROPERTIES)).isEmpty();
        then(declaredOnClass(Derived.class, VARIABLES)).containsExactly("C");
    }
}
