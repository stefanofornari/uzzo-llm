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

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares the host resources (environment variables and system properties) a
 * tool requires access to, so that the execution environment knows they may be
 * requested.
 * <p>
 * A declaration on a method adds to the one on the class and applies to that
 * method only. The annotation is inherited by subclasses, but a subclass that
 * declares its own hides the inherited one for reflection: whoever reads it
 * must walk the class hierarchy and union the declarations. This annotation
 * only declares; it enforces nothing.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Inherited
public @interface ToolResources {

    /** The declared resources, one entry per resource type and group of names. */
    ToolResource[] value();
}
