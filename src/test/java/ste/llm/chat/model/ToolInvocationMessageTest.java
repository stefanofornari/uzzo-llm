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
import ste.llm.chat.model.Role;
import ste.llm.tools.InvocationJSONObject;


import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ToolInvocationMessageTest {

    @Test
    void constructor_nullInvocation_throws() {
        thenThrownBy(() -> {
            new ToolInvocationMessage(null);
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_nullName_throws() {
        thenThrownBy(() -> {
            new ToolInvocationMessage(createInvocation(null, new JSONObject()));
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_emptyName_throws() {
        thenThrownBy(() -> {
            new ToolInvocationMessage(createInvocation("", new JSONObject()));
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_blankName_throws() {
        thenThrownBy(() -> {
            new ToolInvocationMessage(createInvocation("   ", new JSONObject()));
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void constructor_validInvocation_setsFields() {
        JSONObject inner = new JSONObject();
        inner.put("arg1", "value1");
        inner.put("arg2", 42);
        InvocationJSONObject invocation = createInvocation("testTool", inner);

        ToolInvocationMessage msg = new ToolInvocationMessage(invocation);

        then(msg.invocation).isSameAs(invocation);
        then(msg.invocation.name).isEqualTo("testTool");
        final JSONObject args = msg.invocation.arguments;
        then(args.length()).isEqualTo(2);
        then(args.get("arg1")).isEqualTo("value1");
        then(args.get("arg2")).isEqualTo(42);
    }

    @Test
    void content_returnsJsonRepresentation() {
        JSONObject inner = new JSONObject();
        inner.put("msg", "hello");
        inner.put("num", 7);
        InvocationJSONObject invocation = createInvocation("echo", inner);

        ToolInvocationMessage msg = new ToolInvocationMessage(invocation);
        String content = msg.content();

        // Parse back to verify
        JSONObject json = new JSONObject(content);
        then(json.getString("tool")).isEqualTo("echo");
        json = json.getJSONObject("arguments");
        then(json.getString("msg")).isEqualTo("hello");
        then(json.getInt("num")).isEqualTo(7);
    }

    @Test
    void role_returnsActor() {
        JSONObject inner = new JSONObject();
        InvocationJSONObject invocation = createInvocation("test", inner);
        ToolInvocationMessage msg = new ToolInvocationMessage(invocation);
        then(msg.role()).isEqualTo(Role.ACTOR);
    }

    @Test
    void contentType_returnsApplicationJson() {
        JSONObject inner = new JSONObject();
        InvocationJSONObject invocation = createInvocation("test", inner);
        ToolInvocationMessage msg = new ToolInvocationMessage(invocation);
        then(msg.contentType()).isEqualTo("application/json");
    }

    // --------------------------------------------------------- private methods

    private InvocationJSONObject createInvocation(String name, JSONObject innerArgs) {
        return new InvocationJSONObject(name, innerArgs);
    }
}