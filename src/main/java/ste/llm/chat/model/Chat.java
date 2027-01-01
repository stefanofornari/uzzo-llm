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
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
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
    private final String id;
    private final List<ChatMessage> messages = new CopyOnWriteArrayList<>();
    private static final Logger LOG = Logger.getLogger(Chat.class.getName());

    private final List<ChatListener> listeners = new CopyOnWriteArrayList<>();
    private final List<Consumer<Chat>> tokenUsageListeners = new CopyOnWriteArrayList<>();
    private volatile ChatTokenUsage tokenUsage;
    private volatile String modelName;

    public Chat(PromptMessage prompt) {
        this(UUID.randomUUID().toString(), prompt);
    }

    /**
     * Creates a chat with the given id, e.g. to restore a saved chat.
     *
     * @param id the chat id
     * @param prompt the initial prompt
     * @throws IllegalArgumentException if id is blank or prompt is null
     */
    public Chat(final String id, final PromptMessage prompt) {
        requireNonBlank(id, "id");
        requireNonNull(prompt, "prompt");
        this.id = id;
        messages.add(prompt);
    }

    /**
     * Returns the chat id, stable across save and restore.
     *
     * @return the chat id
     */
    public String id() {
        return id;
    }

    public PromptMessage prompt() {
        return (PromptMessage) messages.get(0);
    }

    public Chat addMessage(ChatMessage message) {
        synchronized (messages) {
            messages.add(message);
        }
        notifyListeners((listener) -> listener.messageAdded(this, message));
        return this;
    }

    public List<ChatMessage> messages() {
        return Collections.unmodifiableList(messages);
    }

    /**
     * Returns the LangChain4j messages to send to a model to continue this
     * chat, in order, built from the current messages: messages that are only
     * shown (errors) are left out.
     *
     * @return an unmodifiable list of the messages to send
     */
    public List<dev.langchain4j.data.message.ChatMessage> history() {
        return new HistoryBuilder().build(messages());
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
        notifyListeners((listener) -> listener.tokenUsageChanged(this));
    }

    /**
     * Replaces the given message with another one at the same position.
     * <p>
     * The message is the very object held by the chat: an equal but different
     * message is not in the chat. The first message, the chat's prompt, can
     * only be replaced by another {@link PromptMessage}.
     *
     * @param message the message to replace
     * @param replacement the new message
     * @throws IllegalArgumentException if an argument is null, the message is
     *         not in the chat, or the prompt would be replaced by another type
     */
    public void update(final ChatMessage message, final ChatMessage replacement) {
        requireNonNull(message, "message");
        requireNonNull(replacement, "replacement");
        synchronized (messages) {
            final int index = indexOf(message);
            if (index == 0 && !(replacement instanceof PromptMessage)) {
                throw new IllegalArgumentException("the prompt can only be replaced by another prompt");
            }
            messages.set(index, replacement);
        }
        notifyListeners((listener) -> listener.messageUpdated(this, message, replacement));
    }

    /**
     * Removes the given message.
     * <p>
     * The message is the very object held by the chat: an equal but different
     * message is not in the chat. The chat's prompt cannot be removed.
     *
     * @param message the message to remove
     * @throws IllegalArgumentException if message is null, is not in the chat,
     *         or is the chat's prompt
     */
    public void remove(final ChatMessage message) {
        requireNonNull(message, "message");
        synchronized (messages) {
            final int index = indexOf(message);
            if (index == 0) {
                throw new IllegalArgumentException("the prompt of a chat cannot be removed");
            }
            messages.remove(index);
        }
        notifyListeners((listener) -> listener.messageRemoved(this, message));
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
        notifyListeners((listener) -> listener.modelNameChanged(this));
    }

    /**
     * Registers a listener notified of every change to this chat.
     *
     * @param listener the listener
     * @throws IllegalArgumentException if listener is null
     */
    public void addListener(final ChatListener listener) {
        requireNonNull(listener, "listener");
        listeners.add(listener);
    }

    /**
     * Unregisters a listener; does nothing if it is not registered.
     *
     * @param listener the listener
     */
    public void removeListener(final ChatListener listener) {
        listeners.remove(listener);
    }

    private int indexOf(final ChatMessage message) {
        for (int i = 0; i < messages.size(); ++i) {
            if (messages.get(i) == message) {
                return i;
            }
        }
        throw new IllegalArgumentException("message is not in the chat");
    }

    private void notifyListeners(final Consumer<ChatListener> event) {
        for (ChatListener listener : listeners) {
            try {
                event.accept(listener);
            } catch (RuntimeException x) {
                LOG.log(Level.WARNING, "chat listener failed", x);
            }
        }
    }

    private void notifyTokenUsageListeners() {
        tokenUsageListeners.forEach(listener -> listener.accept(this));
    }
}
