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

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ConversationTest {

    @Test
    void stores_and_retrieves_system_message() {
        Conversation conversation = new Conversation();
        SystemMessage systemMessage = new SystemMessage("You are a helpful assistant");

        conversation.systemMessage(systemMessage);

        then(conversation.systemMessage()).contains(systemMessage);
        then(conversation.systemMessage().get().content()).isEqualTo("You are a helpful assistant");
    }

    @Test
    void system_message_is_empty_by_default() {
        Conversation conversation = new Conversation();

        then(conversation.systemMessage()).isEmpty();
    }

    @Test
    void fluent_addChat_and_systemMessage() {
        Conversation conversation = new Conversation();
        Chat chat = new Chat(new PromptMessage("test"));

        conversation.addChat(chat).systemMessage(new SystemMessage("test"));

        then(conversation.chats()).containsExactly(chat);
        then(conversation.systemMessage()).isPresent();
    }

    @Test
    void current_chat_is_empty_by_default() {
        then(new Conversation().currentChat()).isEmpty();
    }

    @Test
    void prompt_starts_a_new_chat_when_there_is_no_current_chat() {
        Conversation conversation = new Conversation();
        PromptMessage prompt = new PromptMessage("hello");

        Chat chat = conversation.prompt(prompt);

        then(chat.prompt()).isSameAs(prompt);
        then(conversation.chats()).containsExactly(chat);
        then(conversation.currentChat()).containsSame(chat);
    }

    @Test
    void prompt_adds_to_the_current_chat_when_there_is_one() {
        Conversation conversation = new Conversation();
        PromptMessage first = new PromptMessage("one");
        PromptMessage second = new PromptMessage("two");

        Chat chat = conversation.prompt(first);
        then(conversation.prompt(second)).isSameAs(chat);

        then(conversation.chats()).containsExactly(chat);
        then(chat.prompt()).isSameAs(first);
        then(chat.messages()).containsExactly(first, second);
    }

    @Test
    void closing_the_current_chat_makes_the_next_prompt_start_a_new_chat() {
        Conversation conversation = new Conversation();
        Chat first = conversation.prompt(new PromptMessage("one"));

        then(conversation.closeCurrentChat()).isSameAs(conversation);
        then(conversation.currentChat()).isEmpty();

        Chat second = conversation.prompt(new PromptMessage("two"));

        then(second).isNotSameAs(first);
        then(conversation.chats()).containsExactly(first, second);
        then(conversation.currentChat()).containsSame(second);
    }

    @Test
    void chats_added_with_addChat_do_not_become_the_current_chat() {
        Conversation conversation = new Conversation();
        conversation.addChat(new Chat(new PromptMessage("loaded")));

        then(conversation.currentChat()).isEmpty();
    }

    @Test
    void prompt_requires_a_prompt() {
        thenThrownBy(() -> new Conversation().prompt(null))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("prompt must not be null");
    }
}
