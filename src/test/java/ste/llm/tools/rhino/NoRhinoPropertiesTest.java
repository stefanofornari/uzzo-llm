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

import java.util.ServiceLoader;
import org.junit.jupiter.api.Test;
import org.mozilla.javascript.config.RhinoProperties;
import org.mozilla.javascript.config.RhinoPropertiesLoader;
import static org.assertj.core.api.BDDAssertions.then;

/**
 * Rhino reads all environment variables and system properties to configure
 * itself unless a RhinoPropertiesLoader is registered (see notes of
 * js/US-000047).
 */
public class NoRhinoPropertiesTest {

    @Test
    public void is_the_registered_rhino_properties_loader() {
        then(ServiceLoader.load(RhinoPropertiesLoader.class).stream().map((p) -> p.type().getName()))
            .containsExactly(NoRhinoProperties.class.getName());
    }

    @Test
    public void loads_no_configuration() {
        System.setProperty("rhino.printTrees", "true");
        try {
            final RhinoProperties properties = new RhinoProperties();
            new NoRhinoProperties().load(properties);
            then(properties.get("rhino.printTrees")).isNull();
        } finally {
            System.clearProperty("rhino.printTrees");
        }
    }
}
