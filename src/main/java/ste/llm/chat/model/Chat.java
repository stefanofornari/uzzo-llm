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

import dev.langchain4j.model.output.TokenUsage;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import ste.lazyjava.safe.Safe;

public class Chat implements Safe {
    private final PromptMessage prompt;
    private final List<ChatMessage> messages = new CopyOnWriteArrayList<>();
    private TokenUsage tokenUsage;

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

    public TokenUsage tokenUsage() {
        return tokenUsage;
    }

    public void tokenUsage(TokenUsage tokenUsage) {
        this.tokenUsage = tokenUsage;
    }
}
