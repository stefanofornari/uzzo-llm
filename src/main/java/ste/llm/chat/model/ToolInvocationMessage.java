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

import ste.llm.tools.InvocationJSONObject;
import org.json.JSONObject;

public final class ToolInvocationMessage implements ChatMessage {
    public final InvocationJSONObject invocation;

    public ToolInvocationMessage(InvocationJSONObject invocation) {
        if (invocation == null) {
            throw new IllegalArgumentException("invocation cannot be null");
        }
        String name = invocation.name;
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("tool name cannot be empty");
        }
        this.invocation = invocation;
    }

    @Override
    public Role role() {
        return Role.ACTOR;
    }

    @Override
    public String content() {
        JSONObject json = new JSONObject();

        json.put("tool", invocation.name);
        json.put("arguments", invocation.arguments);

        return json.toString();
    }

    @Override
    public String contentType() {
        return "application/json";
    }
}