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
import dev.langchain4j.model.chat.request.ChatRequest;
import org.json.JSONObject;
import ste.llm.tools.InvocationJSONObject;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.BDDAssertions.then;

class ChatHistoryTest {

    @Test
    void a_chat_with_only_its_prompt_sends_the_prompt() {
        final Chat chat = new Chat(new PromptMessage("hello"));

        then(chat.history()).containsExactly(UserMessage.from("hello"));
    }

    @Test
    void sends_prompt_reply_with_tool_request_and_tool_result_in_order() {
        final Chat chat = new Chat(new PromptMessage("read a.txt"));
        chat.addMessage(new ThoughtMessage("I need the file"));
        chat.addMessage(invocation("read", "a.txt"));
        chat.addMessage(new ToolExecutionMessage("content of a"));
        chat.addMessage(new ReplyMessage("it says: content of a"));

        then(chat.history()).containsExactly(
            UserMessage.from("read a.txt"),
            AiMessage.builder()
                .thinking("I need the file")
                .toolExecutionRequests(java.util.List.of(request("call-1", "read", "a.txt")))
                .build(),
            ToolExecutionResultMessage.from("call-1", "read", "content of a"),
            AiMessage.from("it says: content of a")
        );
    }

    @Test
    void pairs_several_tool_results_with_their_requests_by_position() {
        final Chat chat = new Chat(new PromptMessage("read two"));
        chat.addMessage(invocation("read", "a.txt"));
        chat.addMessage(invocation("stat", "b.txt"));
        chat.addMessage(new ToolExecutionMessage("A"));
        chat.addMessage(new ToolExecutionMessage("B"));

        then(chat.history()).containsExactly(
            UserMessage.from("read two"),
            AiMessage.from(request("call-1", "read", "a.txt"), request("call-2", "stat", "b.txt")),
            ToolExecutionResultMessage.from("call-1", "read", "A"),
            ToolExecutionResultMessage.from("call-2", "stat", "B")
        );
    }

    @Test
    void tool_call_ids_are_unique_across_the_history() {
        final Chat chat = new Chat(new PromptMessage("one"));
        chat.addMessage(invocation("read", "a.txt"));
        chat.addMessage(new ToolExecutionMessage("A"));
        chat.addMessage(new PromptMessage("two"));
        chat.addMessage(invocation("read", "b.txt"));
        chat.addMessage(new ToolExecutionMessage("B"));

        then(chat.history().get(4)).isEqualTo(AiMessage.from(request("call-2", "read", "b.txt")));
        then(chat.history().get(5)).isEqualTo(ToolExecutionResultMessage.from("call-2", "read", "B"));
    }

    @Test
    void errors_are_shown_but_not_sent() {
        final Chat chat = new Chat(new PromptMessage("hi"));
        chat.addMessage(new ErrorMessage("rate limited", null));
        chat.addMessage(new ReplyMessage("hello"));

        then(chat.history()).containsExactly(UserMessage.from("hi"), AiMessage.from("hello"));
    }

    @Test
    void consecutive_replies_are_joined_into_one_ai_message() {
        final Chat chat = new Chat(new PromptMessage("hi"));
        chat.addMessage(new ReplyMessage("part one"));
        chat.addMessage(new ErrorMessage("glitch", null));
        chat.addMessage(new ReplyMessage("part two"));

        then(chat.history()).containsExactly(UserMessage.from("hi"), AiMessage.from("part one\n\npart two"));
    }

    @Test
    void history_reflects_edits_and_deletions() {
        final Chat chat = new Chat(new PromptMessage("first"));
        final ReplyMessage reply = new ReplyMessage("old answer");
        final PromptMessage last = new PromptMessage("second");
        chat.addMessage(reply).addMessage(last);

        chat.update(reply, new ReplyMessage("new answer"));
        chat.remove(last);

        then(chat.history()).containsExactly(UserMessage.from("first"), AiMessage.from("new answer"));
    }

    @Test
    void a_tool_result_whose_invocation_was_deleted_is_left_out() {
        final Chat chat = new Chat(new PromptMessage("read"));
        final ToolInvocationMessage invocation = invocation("read", "a.txt");
        chat.addMessage(invocation).addMessage(new ToolExecutionMessage("A")).addMessage(new ReplyMessage("done"));

        chat.remove(invocation);

        then(chat.history()).containsExactly(UserMessage.from("read"), AiMessage.from("done"));
    }

    @Test
    void a_tool_request_without_result_is_left_out() {
        final Chat chat = new Chat(new PromptMessage("read"));
        chat.addMessage(new ReplyMessage("let me look"));
        chat.addMessage(invocation("read", "a.txt"));

        then(chat.history()).containsExactly(UserMessage.from("read"), AiMessage.from("let me look"));
    }

    @Test
    void an_ai_message_left_empty_is_dropped() {
        final Chat chat = new Chat(new PromptMessage("read"));
        chat.addMessage(invocation("read", "a.txt"));
        chat.addMessage(new PromptMessage("never mind"));

        then(chat.history()).containsExactly(UserMessage.from("read"), UserMessage.from("never mind"));
    }

    @Test
    void the_history_is_a_valid_chat_request() {
        final Chat chat = new Chat(new PromptMessage("read a.txt"));
        chat.addMessage(invocation("read", "a.txt"));
        chat.addMessage(new ToolExecutionMessage("A"));
        chat.addMessage(new ErrorMessage("oops", null));
        chat.addMessage(new ReplyMessage("done"));

        final ChatRequest request = ChatRequest.builder().messages(chat.history()).build();

        then(request.messages()).hasSize(4);
        then(request.messages()).allSatisfy((message) -> then(message.type()).isNotEqualTo(
            dev.langchain4j.data.message.ChatMessageType.CUSTOM
        ));
    }

    private ToolInvocationMessage invocation(final String tool, final String path) {
        return new ToolInvocationMessage(new InvocationJSONObject(tool, new JSONObject().put("path", path)));
    }

    private ToolExecutionRequest request(final String id, final String tool, final String path) {
        return ToolExecutionRequest.builder()
            .id(id).name(tool).arguments(new JSONObject().put("path", path).toString()).build();
    }
}
