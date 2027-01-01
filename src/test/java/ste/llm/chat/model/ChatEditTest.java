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

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ChatEditTest {

    private final List<String> events = new ArrayList<>();

    private final ChatListener recorder = new ChatListener() {
        @Override
        public void messageAdded(final Chat chat, final ChatMessage message) {
            events.add("added " + message.content());
        }

        @Override
        public void messageUpdated(final Chat chat, final ChatMessage message, final ChatMessage replacement) {
            events.add("updated " + message.content() + " -> " + replacement.content());
        }

        @Override
        public void messageRemoved(final Chat chat, final ChatMessage message) {
            events.add("removed " + message.content());
        }
    };

    @Test
    void adding_a_message_notifies_listeners_once() {
        final Chat chat = new Chat(new PromptMessage("hi"));
        chat.addListener(recorder);

        chat.addMessage(new ReplyMessage("hello"));

        then(events).containsExactly("added hello");
    }

    @Test
    void changing_a_message_keeps_its_position_and_notifies_old_and_new() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ReplyMessage b = new ReplyMessage("B");
        final ReplyMessage c = new ReplyMessage("C");
        chat.addMessage(b).addMessage(c);
        chat.addListener(recorder);

        chat.update(b, new ReplyMessage("B'"));

        then(chat.messages()).containsExactly(new PromptMessage("A"), new ReplyMessage("B'"), c);
        then(events).containsExactly("updated B -> B'");
    }

    @Test
    void deleting_a_message_notifies_its_removal() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ReplyMessage b = new ReplyMessage("B");
        final ReplyMessage c = new ReplyMessage("C");
        chat.addMessage(b).addMessage(c);
        chat.addListener(recorder);

        chat.remove(b);

        then(chat.messages()).containsExactly(new PromptMessage("A"), c);
        then(events).containsExactly("removed B");
    }

    @Test
    void only_the_addressed_message_changes_when_two_are_equal() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ReplyMessage first = new ReplyMessage("same");
        final ReplyMessage second = new ReplyMessage("same");
        chat.addMessage(first).addMessage(second);

        chat.remove(second);
        chat.update(first, new ReplyMessage("changed"));

        then(chat.messages()).containsExactly(new PromptMessage("A"), new ReplyMessage("changed"));
        then(chat.messages()).hasSize(2);
    }

    @Test
    void deleting_the_second_of_two_equal_messages_keeps_the_first_instance() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ReplyMessage first = new ReplyMessage("same");
        final ReplyMessage second = new ReplyMessage("same");
        chat.addMessage(first).addMessage(second);

        chat.remove(second);

        then(chat.messages().get(1)).isSameAs(first);
    }

    @Test
    void deleting_the_thinking_of_a_reply_leaves_its_text() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ThoughtMessage thinking = new ThoughtMessage("hmm");
        chat.addMessage(thinking).addMessage(new ReplyMessage("answer"));

        chat.remove(thinking);

        then(chat.messages()).containsExactly(new PromptMessage("A"), new ReplyMessage("answer"));
    }

    @Test
    void a_message_not_in_the_chat_is_rejected_and_nothing_is_notified() {
        final Chat chat = new Chat(new PromptMessage("A"));
        chat.addMessage(new ReplyMessage("B"));
        chat.addListener(recorder);
        final ReplyMessage stranger = new ReplyMessage("B");

        thenThrownBy(() -> chat.update(stranger, new ReplyMessage("X")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not in the chat");
        thenThrownBy(() -> chat.remove(stranger))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("not in the chat");

        then(chat.messages()).containsExactly(new PromptMessage("A"), new ReplyMessage("B"));
        then(events).isEmpty();
    }

    @Test
    void null_arguments_are_rejected() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final ReplyMessage b = new ReplyMessage("B");
        chat.addMessage(b);

        thenThrownBy(() -> chat.update(b, null)).isInstanceOf(IllegalArgumentException.class);
        thenThrownBy(() -> chat.remove(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_prompt_can_be_changed_but_not_removed_or_retyped() {
        final Chat chat = new Chat(new PromptMessage("A"));
        final PromptMessage prompt = chat.prompt();

        thenThrownBy(() -> chat.remove(prompt)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("prompt");
        thenThrownBy(() -> chat.update(prompt, new ReplyMessage("X"))).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("prompt");

        chat.update(prompt, new PromptMessage("A'"));

        then(chat.prompt()).isEqualTo(new PromptMessage("A'"));
        then(chat.messages()).containsExactly(new PromptMessage("A'"));
    }

    @Test
    void a_failing_listener_does_not_block_the_others() {
        final Chat chat = new Chat(new PromptMessage("A"));
        chat.addListener(new ChatListener() {
            @Override
            public void messageAdded(final Chat chat, final ChatMessage message) {
                throw new IllegalStateException("boom");
            }
        });
        chat.addListener(recorder);

        chat.addMessage(new ReplyMessage("B"));

        then(events).containsExactly("added B");
    }

    @Test
    void a_removed_listener_is_not_notified() {
        final Chat chat = new Chat(new PromptMessage("A"));
        chat.addListener(recorder);
        chat.removeListener(recorder);

        chat.addMessage(new ReplyMessage("B"));

        then(events).isEmpty();
    }

    @Test
    void token_usage_and_model_name_changes_are_notified() {
        final Chat chat = new Chat(new PromptMessage("A"));
        chat.addListener(new ChatListener() {
            @Override
            public void tokenUsageChanged(final Chat chat) {
                events.add("usage " + chat.tokenUsage().totalTokenCount());
            }

            @Override
            public void modelNameChanged(final Chat chat) {
                events.add("model " + chat.modelName());
            }
        });

        chat.tokenUsage(new ChatTokenUsage(1, 2, 3, 4));
        chat.modelName("m");

        then(events).containsExactly("usage 3", "model m");
    }
}
