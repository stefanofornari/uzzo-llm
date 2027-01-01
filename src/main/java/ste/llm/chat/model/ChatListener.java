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
 * Receives the changes made to a {@link Chat}.
 * <p>
 * Each method is called after the change has been applied, on the thread
 * that made it. All methods do nothing by default.
 */
public interface ChatListener {

    /**
     * Called after a message was added to the chat.
     *
     * @param chat the chat
     * @param message the added message
     */
    default void messageAdded(final Chat chat, final ChatMessage message) {
    }

    /**
     * Called after a message of the chat was replaced.
     *
     * @param chat the chat
     * @param message the message that was replaced
     * @param replacement the message now at its position
     */
    default void messageUpdated(final Chat chat, final ChatMessage message, final ChatMessage replacement) {
    }

    /**
     * Called after a message was removed from the chat.
     *
     * @param chat the chat
     * @param message the removed message
     */
    default void messageRemoved(final Chat chat, final ChatMessage message) {
    }

    /**
     * Called after the chat's token usage changed.
     *
     * @param chat the chat
     */
    default void tokenUsageChanged(final Chat chat) {
    }

    /**
     * Called after the chat's model name changed.
     *
     * @param chat the chat
     */
    default void modelNameChanged(final Chat chat) {
    }
}
