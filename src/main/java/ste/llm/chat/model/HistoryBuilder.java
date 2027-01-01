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

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;

/**
 * Builds the LangChain4j messages to send to a model from a chat's messages.
 * <p>
 * A prompt becomes a {@link UserMessage}. A run of consecutive thoughts,
 * replies and tool invocations becomes one {@link AiMessage}; the tool results
 * that follow it answer its tool requests by position and become
 * {@link ToolExecutionResultMessage}s with a generated id ({@code call-<n>})
 * shared with their request. Errors are only shown and are left out. A tool
 * result with no request to answer, and a tool request with no result, are
 * left out as well, since providers reject them; an {@link AiMessage} left
 * empty is dropped.
 */
class HistoryBuilder {

    private static final Logger LOG = Logger.getLogger(HistoryBuilder.class.getName());

    private static final String SEPARATOR = "\n\n";

    private final List<dev.langchain4j.data.message.ChatMessage> history = new ArrayList<>();
    private int calls = 0;
    private Turn turn = null;

    /**
     * Returns the history to send for the given chat messages.
     *
     * @param messages the chat messages, in order
     * @return the LangChain4j messages to send, in order
     */
    List<dev.langchain4j.data.message.ChatMessage> build(final List<ChatMessage> messages) {
        for (ChatMessage message : messages) {
            switch (message) {
                case PromptMessage prompt -> {
                    flush();
                    history.add(UserMessage.from(prompt.content()));
                }
                case ThoughtMessage thought -> actorTurn().thoughts.add(thought.content());
                case ReplyMessage reply -> actorTurn().replies.add(reply.content());
                case ToolInvocationMessage invocation -> actorTurn().invocations.add(invocation);
                case ToolExecutionMessage result -> {
                    if (turn == null) {
                        LOG.fine(() -> "tool result without a tool request left out of the history");
                    } else {
                        turn.results.add(result.content());
                    }
                }
                case ErrorMessage error -> {
                    // shown only, never sent
                }
            }
        }
        flush();
        return Collections.unmodifiableList(history);
    }

    // --------------------------------------------------------- private methods

    /**
     * Returns the current actor turn, starting a new one if there is none or
     * if the current one already received tool results.
     */
    private Turn actorTurn() {
        if (turn == null || !turn.results.isEmpty()) {
            flush();
            turn = new Turn();
        }
        return turn;
    }

    private void flush() {
        if (turn == null) {
            return;
        }
        final int pairs = Math.min(turn.invocations.size(), turn.results.size());
        if (pairs < turn.invocations.size() || pairs < turn.results.size()) {
            LOG.fine(() -> "unpaired tool requests or results left out of the history");
        }

        final List<ToolExecutionRequest> requests = new ArrayList<>();
        for (int i = 0; i < pairs; ++i) {
            final ToolInvocationMessage invocation = turn.invocations.get(i);
            requests.add(ToolExecutionRequest.builder()
                .id("call-" + (++calls))
                .name(invocation.invocation.name)
                .arguments(invocation.invocation.arguments.toString())
                .build());
        }

        final String thinking = join(turn.thoughts);
        final String text = join(turn.replies);
        if (thinking != null || text != null || !requests.isEmpty()) {
            final AiMessage.Builder ai = AiMessage.builder().text(text).thinking(thinking);
            if (!requests.isEmpty()) {
                ai.toolExecutionRequests(requests);
            }
            history.add(ai.build());
        }
        for (int i = 0; i < pairs; ++i) {
            history.add(ToolExecutionResultMessage.from(requests.get(i), turn.results.get(i)));
        }

        turn = null;
    }

    private String join(final List<String> parts) {
        return parts.isEmpty() ? null : String.join(SEPARATOR, parts);
    }

    /**
     * The actor messages of one turn and the tool results that answer it.
     */
    private static final class Turn {
        final List<String> thoughts = new ArrayList<>();
        final List<String> replies = new ArrayList<>();
        final List<ToolInvocationMessage> invocations = new ArrayList<>();
        final List<String> results = new ArrayList<>();
    }
}
