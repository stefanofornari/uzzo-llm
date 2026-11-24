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

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import ste.lazyjava.safe.Safe;

/**
 * Represents a conversation: an ordered sequence of chats between a Viber and an Actor.
 */
public class Conversation implements Safe {
    private final List<Chat> chats = new CopyOnWriteArrayList<>();
    private Chat currentChat;
    private SystemMessage systemMessage;

    /**
     * Creates a new empty Conversation.
     */
    public Conversation() {
    }

    /**
     * Adds a chat to this conversation.
     *
     * @param chat the chat to add
     * @return this conversation, for fluent usage
     */
    public Conversation addChat(Chat chat) {
        chats.add(chat);
        return this;
    }

    /**
     * Returns the chat that new prompts are added to, if there is one. Chats added
     * with {@link #addChat(Chat)} do not become the current chat; only
     * {@link #prompt(PromptMessage)} starts one.
     *
     * @return an Optional containing the current chat, or empty if there is none
     */
    public synchronized Optional<Chat> currentChat() {
        return Optional.ofNullable(currentChat);
    }

    /**
     * Adds a prompt to the current chat. If there is no current chat, a new chat is
     * started with the prompt, added to this conversation and made the current chat.
     *
     * @param prompt the prompt to add
     * @return the chat the prompt belongs to
     * @throws IllegalArgumentException if prompt is null
     */
    public synchronized Chat prompt(PromptMessage prompt) {
        requireNonNull(prompt, "prompt");
        if (currentChat == null) {
            currentChat = new Chat(prompt);
            chats.add(currentChat);
        } else {
            currentChat.addMessage(prompt);
        }
        return currentChat;
    }

    /**
     * Closes the current chat (e.g. because it has been archived), so that the next
     * prompt starts a new chat. The closed chat stays in this conversation.
     *
     * @return this conversation, for fluent usage
     */
    public synchronized Conversation closeCurrentChat() {
        currentChat = null;
        return this;
    }

    /**
     * Returns an unmodifiable view of the chats in this conversation.
     *
     * @return the chats
     */
    public List<Chat> chats() {
        return Collections.unmodifiableList(chats);
    }

    /**
     * Sets the system message for this conversation.
     *
     * @param systemMessage the system message
     * @return this conversation, for fluent usage
     */
    public Conversation systemMessage(SystemMessage systemMessage) {
        this.systemMessage = systemMessage;
        return this;
    }

    /**
     * Returns the system message for this conversation, if present.
     *
     * @return an Optional containing the system message, or empty if none is set
     */
    public Optional<SystemMessage> systemMessage() {
        return Optional.ofNullable(systemMessage);
    }
}
