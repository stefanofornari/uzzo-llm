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
package ste.llm.tools.unix4j;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.DeclaredResourcesTest.declared;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Checks the resources declared by ShellTools (see notes.md of US-000021).
 */
public class ShellToolsResourcesTest {

    @Test
    public void declares_properties_and_the_mv_backup_variable() {
        then(declared(ShellTools.class, VARIABLES)).containsExactly("SIMPLE_BACKUP_SUFFIX");
        then(declared(ShellTools.class, PROPERTIES)).containsExactlyInAnyOrder(
            "line.separator", "os.name", "user.home"
        );
        then(declared(ShellTools.class, JVM)).isEmpty();
    }
}
