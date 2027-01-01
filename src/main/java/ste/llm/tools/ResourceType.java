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

/**
 * The kinds of host resource a tool can declare with {@link ToolResource}.
 */
public enum ResourceType {
    /** Environment variables. */
    VARIABLES,
    /** System properties. */
    PROPERTIES,
    /**
     * JVM-wide operations: registering exit hooks (name {@code shutdownHooks}),
     * starting child processes (name {@code processes}), creating threads that override the
     * context class loader methods (name {@code enableContextClassLoaderOverride}) and setting
     * the context class loader of a thread (name {@code setContextClassLoader}). The last two
     * are what the JDK common ForkJoinPool checks when it creates a worker, for example for
     * {@code CompletableFuture.supplyAsync}.
     */
    JVM
}
