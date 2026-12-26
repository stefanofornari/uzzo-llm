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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import ste.lazyjava.safe.Safe;

/**
 * A chat: a prompt followed by the messages exchanged with the counterpart.
 *
 * <p>Besides the messages, a chat holds its {@link ChatTokenUsage} (including
 * the context in use) and the name of the model answering. They are plain
 * state, set by the client (e.g. the actor talking to the LLM), which decides
 * how to compute them. Usage listeners are notified, on the thread of the
 * caller, each time the token usage is set.
 */
public class Chat implements Safe {
    private final PromptMessage prompt;
    private final List<ChatMessage> messages = new CopyOnWriteArrayList<>();
    private final List<Consumer<Chat>> tokenUsageListeners = new CopyOnWriteArrayList<>();
    private volatile ChatTokenUsage tokenUsage;
    private volatile String modelName;

    public Chat(PromptMessage prompt) {
        requireNonNull(prompt, "prompt");
        this.prompt = prompt;
        messages.add(prompt);
    }

    public PromptMessage prompt() {
        return prompt;
    }

    public Chat addMessage(ChatMessage message) {
        messages.add(message);
        return this;
    }

    public List<ChatMessage> messages() {
        return Collections.unmodifiableList(messages);
    }

    public ChatTokenUsage tokenUsage() {
        return tokenUsage;
    }

    /**
     * Sets the token usage of this chat and notifies the usage listeners.
     *
     * @param tokenUsage the token usage, may be null
     */
    public void tokenUsage(ChatTokenUsage tokenUsage) {
        this.tokenUsage = tokenUsage;
        notifyTokenUsageListeners();
    }

    /**
     * Registers a listener notified each time the token usage is set.
     *
     * @param listener the listener, receiving this chat
     */
    public void addTokenUsageListener(final Consumer<Chat> listener) {
        requireNonNull(listener, "listener");
        tokenUsageListeners.add(listener);
    }

    /**
     * Removes a listener added with {@link #addTokenUsageListener(Consumer)}.
     *
     * @param listener the listener to remove
     */
    public void removeTokenUsageListener(final Consumer<Chat> listener) {
        tokenUsageListeners.remove(listener);
    }

    /** @return the name of the model answering in this chat, or null */
    public String modelName() {
        return modelName;
    }

    /** @param modelName the name of the model answering in this chat */
    public void modelName(final String modelName) {
        this.modelName = modelName;
    }

    private void notifyTokenUsageListeners() {
        tokenUsageListeners.forEach(listener -> listener.accept(this));
    }
}
