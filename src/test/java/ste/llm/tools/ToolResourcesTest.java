/*
 * Copyright 2026 the original author or authors from the Uzzo LLM project
 * (https://github.com/stefanofornari/uzzo-llm).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ste.llm.tools;

import dev.langchain4j.agent.tool.Tool;
import static org.assertj.core.api.BDDAssertions.then;
import org.junit.jupiter.api.Test;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

public class ToolResourcesTest {

    @ToolResources({
        @ToolResource(type = VARIABLES, names = {"A", "B"}),
        @ToolResource(type = PROPERTIES, names = {"x"})
    })
    static class VariablesAndProperties {
    }

    @ToolResources({
        @ToolResource(type = VARIABLES, names = {"A"}),
        @ToolResource(type = VARIABLES, names = {"B"})
    })
    static class TwoVariableEntries {
    }

    @ToolResources({
        @ToolResource(type = VARIABLES, names = {"A"}),
        @ToolResource(type = PROPERTIES, names = {"x"}),
        @ToolResource(type = JVM, names = {"shutdownHooks"})
    })
    static class VariablesPropertiesAndJvm {
    }

    static class Undeclared {
        @Tool
        public void operation() {
        }
    }

    @ToolResources(@ToolResource(type = VARIABLES, names = {"A"}))
    static class ClassAndMethod {
        @Tool
        @ToolResources(@ToolResource(type = VARIABLES, names = {"B"}))
        public void declared() {
        }

        @Tool
        public void undeclared() {
        }
    }

    static class SubclassWithoutDeclaration extends ClassAndMethod {
    }

    @ToolResources(@ToolResource(type = VARIABLES, names = {"C"}))
    static class SubclassWithDeclaration extends ClassAndMethod {
    }

    @Test
    public void class_declares_variables_and_properties() {
        final ToolResource[] entries =
            VariablesAndProperties.class.getAnnotation(ToolResources.class).value();

        then(entries).hasSize(2);
        then(entries[0].type()).isEqualTo(VARIABLES);
        then(entries[0].names()).containsExactly("A", "B");
        then(entries[1].type()).isEqualTo(PROPERTIES);
        then(entries[1].names()).containsExactly("x");
    }

    @Test
    public void class_declares_jvm_shutdown_hooks() {
        final ToolResource[] entries =
            VariablesPropertiesAndJvm.class.getAnnotation(ToolResources.class).value();

        then(entries).hasSize(3);
        then(entries[2].type()).isEqualTo(JVM);
        then(entries[2].names()).containsExactly("shutdownHooks");
    }

    @Test
    public void jvm_comes_next_to_variables_and_properties_in_declaration_order() {
        final ToolResource[] entries =
            VariablesPropertiesAndJvm.class.getAnnotation(ToolResources.class).value();

        then(entries[0].type()).isEqualTo(VARIABLES);
        then(entries[0].names()).containsExactly("A");
        then(entries[1].type()).isEqualTo(PROPERTIES);
        then(entries[1].names()).containsExactly("x");
    }

    @Test
    public void resource_types_keep_variables_and_properties() {
        then(ResourceType.values()).contains(VARIABLES, PROPERTIES, JVM);
    }

    @Test
    public void several_entries_of_the_same_type_keep_declaration_order() {
        final ToolResource[] entries =
            TwoVariableEntries.class.getAnnotation(ToolResources.class).value();

        then(entries).hasSize(2);
        then(entries[0].names()).containsExactly("A");
        then(entries[1].names()).containsExactly("B");
    }

    @Test
    public void class_without_declaration_has_no_annotation() {
        then(Undeclared.class.getAnnotation(ToolResources.class)).isNull();
    }

    @Test
    public void method_declaration_adds_to_class_declaration() throws Exception {
        final ToolResources onClass = ClassAndMethod.class.getAnnotation(ToolResources.class);
        final ToolResources onMethod =
            ClassAndMethod.class.getMethod("declared").getAnnotation(ToolResources.class);

        then(onClass.value()[0].names()).containsExactly("A");
        then(onMethod.value()[0].names()).containsExactly("B");
    }

    @Test
    public void method_declaration_does_not_leak_to_other_methods() throws Exception {
        then(ClassAndMethod.class.getMethod("undeclared").getAnnotation(ToolResources.class)).isNull();
        then(ClassAndMethod.class.getAnnotation(ToolResources.class).value()[0].names())
            .containsExactly("A");
    }

    @Test
    public void subclass_without_declaration_inherits_class_declaration() {
        final ToolResources inherited =
            SubclassWithoutDeclaration.class.getAnnotation(ToolResources.class);

        then(inherited.value()[0].names()).containsExactly("A");
    }

    @Test
    public void subclass_with_declaration_hides_the_inherited_one_only_for_itself() {
        then(SubclassWithDeclaration.class.getAnnotation(ToolResources.class).value()[0].names())
            .containsExactly("C");
        then(ClassAndMethod.class.getAnnotation(ToolResources.class).value()[0].names())
            .containsExactly("A");
    }
}
