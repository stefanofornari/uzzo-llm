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
    void removeChat_removes_only_the_given_chat() {
        Chat first = new Chat(new PromptMessage("first"));
        Chat second = new Chat(new PromptMessage("second"));
        Conversation conversation = new Conversation().addChat(first).addChat(second);

        then(conversation.removeChat(first)).isTrue();

        then(conversation.chats()).containsExactly(second);
    }

    @Test
    void removeChat_returns_false_when_the_chat_is_not_in_the_conversation() {
        Chat first = new Chat(new PromptMessage("first"));
        Conversation conversation = new Conversation().addChat(first);

        then(conversation.removeChat(new Chat(new PromptMessage("other")))).isFalse();
        then(conversation.removeChat(null)).isFalse();

        then(conversation.chats()).containsExactly(first);
    }
}
