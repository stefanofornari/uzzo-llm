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

package ste.llm.tools.maven;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.DeclaredResourcesTest.declared;
import static ste.llm.tools.DeclaredResourcesTest.declaredOnClass;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Checks the resources declared by MavenTools (see notes.md of US-000039).
 */
public class MavenToolsResourcesTest {

    @Test
    public void declares_process_execution() {
        then(declaredOnClass(MavenTools.class, JVM))
            .containsExactlyInAnyOrder("processes", "enableContextClassLoaderOverride", "setContextClassLoader");
    }

    @Test
    public void declares_the_variables_and_properties_it_accesses() {
        then(declared(MavenTools.class, VARIABLES)).containsExactly("PATH");
        then(declared(MavenTools.class, PROPERTIES)).isEmpty();
    }
}
