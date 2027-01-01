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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ChatTest {

    @Test
    void throws_on_null_prompt() {
        thenThrownBy(() -> new Chat(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("prompt must not be null");
    }

    @Test
    void concurrent_modification_when_messages_added_during_iteration() throws Exception {
        Chat chat = new Chat(new PromptMessage("Hello"));

        CyclicBarrier barrier = new CyclicBarrier(2);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread adder = new Thread(() -> {
            try {
                barrier.await();
                for (int i = 0; i < 5000; i++) {
                    chat.addMessage(new PromptMessage("msg-" + i));
                }
            } catch (Throwable t) {
                failure.compareAndSet(null, t);
            }
        });
        adder.setDaemon(true);
        adder.start();

        try {
            barrier.await();
            for (int i = 0; i < 500; i++) {
                int count = 0;
                for (ChatMessage msg : chat.messages()) {
                    count++;
                }
                then(count).isPositive();
            }
            adder.join(5000);
        } catch (Throwable t) {
            if (failure.get() == null) {
                failure.compareAndSet(null, t);
            }
        }

        then(failure.get()).isNull();
    }

    @Test
    void new_chat_has_no_usage() {
        final Chat chat = new Chat(new PromptMessage("Hello"));

        then(chat.tokenUsage()).isNull();
        then(chat.modelName()).isNull();
    }

    @Test
    void token_usage_is_set_not_accumulated() {
        final Chat chat = new Chat(new PromptMessage("Hello"));

        chat.tokenUsage(new ChatTokenUsage(10, 20, 30, 10));
        chat.tokenUsage(new ChatTokenUsage(15, 5, 20, 15));

        then(chat.tokenUsage()).isEqualTo(new ChatTokenUsage(15, 5, 20, 15));
    }

    @Test
    void setting_usage_notifies_listeners() {
        final Chat chat = new Chat(new PromptMessage("Hello"));
        final List<ChatTokenUsage> seen = new ArrayList<>();
        chat.addTokenUsageListener(c -> seen.add(c.tokenUsage()));

        chat.tokenUsage(new ChatTokenUsage(10, 20, 30, 10));
        chat.tokenUsage(null);

        then(seen).containsExactly(new ChatTokenUsage(10, 20, 30, 10), null);
    }

    @Test
    void removed_listeners_are_not_notified() {
        final Chat chat = new Chat(new PromptMessage("Hello"));
        final List<Chat> seen = new ArrayList<>();
        final java.util.function.Consumer<Chat> listener = seen::add;
        chat.addTokenUsageListener(listener);
        chat.removeTokenUsageListener(listener);

        chat.tokenUsage(new ChatTokenUsage(1, 1, 2, 1));

        then(seen).isEmpty();
    }

    @Test
    void model_name_is_remembered() {
        final Chat chat = new Chat(new PromptMessage("Hello"));

        chat.modelName("gpt-4o");

        then(chat.modelName()).isEqualTo("gpt-4o");
    }

    @Test
    void new_chats_get_different_non_blank_ids() {
        final Chat one = new Chat(new PromptMessage("one"));
        final Chat two = new Chat(new PromptMessage("two"));

        then(one.id()).isNotBlank();
        then(one.id()).isNotEqualTo(two.id());
    }

    @Test
    void keeps_a_given_id_and_rejects_a_blank_one() {
        then(new Chat("chat-1", new PromptMessage("hi")).id()).isEqualTo("chat-1");
        thenThrownBy(() -> new Chat(" ", new PromptMessage("hi")))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("id");
    }
}
