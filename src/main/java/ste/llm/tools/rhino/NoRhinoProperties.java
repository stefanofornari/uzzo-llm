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

import org.mozilla.javascript.config.RhinoProperties;
import org.mozilla.javascript.config.RhinoPropertiesLoader;

/**
 * A Rhino configuration loader that loads nothing, so that Rhino runs with its
 * built-in defaults.
 * <p>
 * Without a registered {@link RhinoPropertiesLoader}, Rhino configures itself
 * with {@code RhinoProperties.loadDefaults()}, which takes the whole
 * {@code System.getenv()} and {@code System.getProperties()} and looks for
 * {@code rhino.config} files in the working directory. Rhino only reads debug
 * switches from its configuration, whose defaults are what JavaScriptTools
 * needs, so this loader avoids the bulk reads and the file lookups. It is
 * registered in {@code META-INF/services}.
 */
public class NoRhinoProperties implements RhinoPropertiesLoader {

    /**
     * Loads nothing: Rhino keeps its built-in defaults.
     *
     * @param properties the Rhino configuration, left empty
     */
    @Override
    public void load(final RhinoProperties properties) {
    }
}
