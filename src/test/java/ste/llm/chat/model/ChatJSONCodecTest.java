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

import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import ste.llm.tools.InvocationJSONObject;

import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ChatJSONCodecTest {

    private final ChatJSONCodec codec = new ChatJSONCodec();

    @Test
    void restores_a_chat_with_only_its_prompt() {
        final Chat chat = new Chat(new PromptMessage("hello"));

        final Chat restored = codec.fromJSON(codec.toJSON(chat));

        then(restored.id()).isEqualTo(chat.id());
        then(restored.messages()).containsExactly(new PromptMessage("hello"));
    }

    @Test
    void restores_model_name_token_usage_and_all_message_types_in_order() {
        final Chat chat = new Chat(new PromptMessage("read the file"));
        chat.modelName("gpt-test");
        chat.tokenUsage(new ChatTokenUsage(10, 20, 30, 40));
        chat.addMessage(new ThoughtMessage("I should read it"));
        chat.addMessage(new ToolInvocationMessage(
            new InvocationJSONObject("read", new JSONObject().put("path", "a.txt"))
        ));
        chat.addMessage(new ToolExecutionMessage("file content"));
        chat.addMessage(new ReplyMessage("done"));
        chat.addMessage(new ErrorMessage("boom", new RuntimeException("boom")));

        final Chat restored = codec.fromJSON(codec.toJSON(chat));

        then(restored.modelName()).isEqualTo("gpt-test");
        then(restored.tokenUsage()).isEqualTo(new ChatTokenUsage(10, 20, 30, 40));
        then(restored.messages()).hasSize(6);
        then(restored.messages().get(0)).isEqualTo(new PromptMessage("read the file"));
        then(restored.messages().get(1)).isEqualTo(new ThoughtMessage("I should read it"));
        then(restored.messages().get(2)).isInstanceOf(ToolInvocationMessage.class);
        then(((ToolInvocationMessage) restored.messages().get(2)).invocation)
            .isEqualTo(new InvocationJSONObject("read", new JSONObject().put("path", "a.txt")));
        then(restored.messages().get(3)).isEqualTo(new ToolExecutionMessage("file content"));
        then(restored.messages().get(4)).isEqualTo(new ReplyMessage("done"));
        then(restored.messages().get(5)).isInstanceOf(ErrorMessage.class);
        then(restored.messages().get(5).content()).isEqualTo("boom");
    }

    @Test
    void keeps_content_containing_json_unchanged() {
        final String prompt = "parse {\"x\":[1,\"}\"],\"q\":\"a \\\"b\\\"\"} and \\n";
        final String result = "{\"ok\":true,\"path\":\"c:\\\\dir\"}";
        final Chat chat = new Chat(new PromptMessage(prompt));
        chat.addMessage(new ToolExecutionMessage(result));

        final Chat restored = codec.fromJSON(codec.toJSON(chat));

        then(restored.messages()).containsExactly(new PromptMessage(prompt), new ToolExecutionMessage(result));
    }

    @Test
    void restores_identical_messages_as_distinct_messages() {
        final Chat chat = new Chat(new PromptMessage("again"));
        chat.addMessage(new ReplyMessage("same"));
        chat.addMessage(new ReplyMessage("same"));

        final Chat restored = codec.fromJSON(codec.toJSON(chat));

        then(restored.messages()).hasSize(3);
        then(restored.messages().get(1)).isNotSameAs(restored.messages().get(2));

        restored.update(restored.messages().get(1), new ReplyMessage("edited"));

        then(restored.messages().get(1)).isEqualTo(new ReplyMessage("edited"));
        then(restored.messages().get(2)).isEqualTo(new ReplyMessage("same"));
    }

    @Test
    void restores_a_chat_without_token_usage_or_model_name() {
        final Chat restored = codec.fromJSON(codec.toJSON(new Chat(new PromptMessage("hi"))));

        then(restored.tokenUsage()).isNull();
        then(restored.modelName()).isNull();
    }

    @Test
    void rejects_malformed_json() {
        thenThrownBy(() -> codec.fromJSON("{not json"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("invalid chat JSON");
    }

    @Test
    void rejects_missing_format_version() {
        final JSONObject json = new JSONObject(codec.toJSON(new Chat(new PromptMessage("hi"))));
        json.remove("formatVersion");

        thenThrownBy(() -> codec.fromJSON(json.toString()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("missing formatVersion");
    }

    @Test
    void rejects_unknown_format_version() {
        final JSONObject json = new JSONObject(codec.toJSON(new Chat(new PromptMessage("hi"))));
        json.put("formatVersion", 99);

        thenThrownBy(() -> codec.fromJSON(json.toString()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("unsupported formatVersion 99");
    }

    @Test
    void rejects_a_chat_not_starting_with_a_prompt() {
        final JSONObject json = new JSONObject(codec.toJSON(new Chat(new PromptMessage("hi"))));
        json.put("messages", new org.json.JSONArray());

        thenThrownBy(() -> codec.fromJSON(json.toString()))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("must start with a prompt");
    }

    @Test
    void restores_messages_with_null_content_as_empty() {
        final Chat chat = new Chat(new PromptMessage("hi"));
        chat.addMessage(new ErrorMessage(null, new RuntimeException()));
        chat.addMessage(new ReplyMessage(null));

        final Chat restored = codec.fromJSON(codec.toJSON(chat));

        then(restored.messages().get(1)).isInstanceOf(ErrorMessage.class);
        then(restored.messages().get(1).content()).isEmpty();
        then(restored.messages().get(2)).isEqualTo(new ReplyMessage(""));
    }
}
