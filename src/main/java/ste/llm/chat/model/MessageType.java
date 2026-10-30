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

package ste.llm.chat.model;

/**
 * Represents the type of a message exchanged in a conversation.
 */
public enum MessageType {
    /**
     * A message initiating a request, usually text or image.
     */
    PROMPT,
    /**
     * A response message, usually text or markdown.
     */
    REPLY,
    /**
     * An internal thought or reasoning message, usually text.
     */
    THOUGHT,
    /**
     * A request to execute a tool, containing the tool's name and arguments.
     */
    TOOL_EXECUTION_REQUEST,
    /**
     * The output returned from a tool execution.
     */
    TOOL_EXECUTION_RESPONSE
}
