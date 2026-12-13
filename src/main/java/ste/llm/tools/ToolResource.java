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

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;

/**
 * Names the resources of one {@link ResourceType} that a tool requires access
 * to. Names are exact: no wildcards or patterns. Used inside
 * {@link ToolResources}.
 */
@Retention(RetentionPolicy.RUNTIME)
public @interface ToolResource {

    /** The kind of resource the names refer to. */
    ResourceType type();

    /** The exact names of the resources. */
    String[] names();
}
