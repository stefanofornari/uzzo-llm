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
}
