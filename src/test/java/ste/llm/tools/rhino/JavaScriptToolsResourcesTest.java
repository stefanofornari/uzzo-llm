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

package ste.llm.tools.rhino;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.DeclaredResourcesTest.declared;
import static ste.llm.tools.DeclaredResourcesTest.declaredOnClass;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Checks the resources declared by JavaScriptTools (see notes.md of
 * js/US-000047).
 */
public class JavaScriptToolsResourcesTest {

    @Test
    public void declares_the_properties_rhino_reads() {
        then(declaredOnClass(JavaScriptTools.class, PROPERTIES))
            .containsExactlyInAnyOrder("rhino.debugConfig", "java.vm.name");
    }

    @Test
    public void declares_no_variables_and_no_jvm_operations() {
        then(declared(JavaScriptTools.class, VARIABLES)).isEmpty();
        then(declared(JavaScriptTools.class, JVM)).isEmpty();
    }
}
