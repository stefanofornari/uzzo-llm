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
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.data.message.CustomMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import ste.lazyjava.safe.Safe;
import ste.llm.tools.InvocationJSONObject;

/**
 * Saves a {@link Chat} to JSON and restores it.
 * <p>
 * The JSON is an object {@code {formatVersion, id, modelName, tokenUsage, messages}}
 * where {@code messages} is the array written by LangChain4j's
 * {@link ChatMessageSerializer}. Each chat message is stored as the LangChain4j
 * message that best represents it, so its type is recovered from the message
 * structure:
 * <ul>
 * <li>{@link PromptMessage}: {@link UserMessage}</li>
 * <li>{@link ThoughtMessage}: {@link AiMessage} with thinking only</li>
 * <li>{@link ToolInvocationMessage}: {@link AiMessage} with one tool execution request</li>
 * <li>{@link ReplyMessage}: {@link AiMessage} with text</li>
 * <li>{@link ToolExecutionMessage}: {@link ToolExecutionResultMessage}</li>
 * <li>{@link ErrorMessage}: {@link CustomMessage}, marked as not to be sent</li>
 * </ul>
 * The cause of an {@link ErrorMessage} is not saved, and null content is
 * saved as empty text.
 */
public class ChatJSONCodec implements Safe {

    /** Version of the JSON format written by this codec. */
    public static final int FORMAT_VERSION = 1;

    static final String ATTRIBUTE_CONTENT = "content";
    static final String ATTRIBUTE_SEND = "uzzo.send";

    /**
     * Returns the JSON representation of the given chat.
     *
     * @param chat the chat to save
     * @return the chat as JSON
     * @throws IllegalArgumentException if chat is null
     */
    public String toJSON(final Chat chat) {
        requireNonNull(chat, "chat");

        final List<dev.langchain4j.data.message.ChatMessage> messages = new ArrayList<>();
        for (ChatMessage message : chat.messages()) {
            messages.add(toLangChain4j(message));
        }

        final JSONObject json = new JSONObject();
        json.put("formatVersion", FORMAT_VERSION);
        json.put("id", chat.id());
        json.put("modelName", chat.modelName());
        safe(chat.tokenUsage(), (usage) -> json.put("tokenUsage", toJSON(usage)));
        json.put("messages", new JSONArray(ChatMessageSerializer.messagesToJson(messages)));

        return json.toString();
    }

    /**
     * Restores a chat from its JSON representation.
     *
     * @param json the chat as JSON
     * @return the restored chat
     * @throws IllegalArgumentException if json is blank, malformed, has a
     *         missing or unsupported format version, or does not describe a chat
     */
    public Chat fromJSON(final String json) {
        requireNonBlank(json, "json");

        final JSONObject object = parse(json);
        checkFormatVersion(object);

        try {
            final List<dev.langchain4j.data.message.ChatMessage> messages =
                ChatMessageDeserializer.messagesFromJson(object.getJSONArray("messages").toString());
            if (messages.isEmpty() || !(messages.get(0) instanceof UserMessage)) {
                throw new IllegalArgumentException("invalid chat JSON: a chat must start with a prompt");
            }

            final Chat chat = new Chat(object.getString("id"), (PromptMessage) fromLangChain4j(messages.get(0)));
            for (int i = 1; i < messages.size(); ++i) {
                chat.addMessage(fromLangChain4j(messages.get(i)));
            }
            chat.modelName(object.optString("modelName", null));
            if (object.has("tokenUsage")) {
                chat.tokenUsage(toTokenUsage(object.getJSONObject("tokenUsage")));
            }
            return chat;
        } catch (IllegalArgumentException x) {
            throw x;
        } catch (RuntimeException x) {
            throw new IllegalArgumentException("invalid chat JSON: " + x.getMessage(), x);
        }
    }

    // --------------------------------------------------------- private methods

    private JSONObject parse(final String json) {
        try {
            return new JSONObject(json);
        } catch (JSONException x) {
            throw new IllegalArgumentException("invalid chat JSON: " + x.getMessage(), x);
        }
    }

    private void checkFormatVersion(final JSONObject object) {
        if (!object.has("formatVersion")) {
            throw new IllegalArgumentException("invalid chat JSON: missing formatVersion");
        }
        final Object version = object.get("formatVersion");
        if (!Integer.valueOf(FORMAT_VERSION).equals(version)) {
            throw new IllegalArgumentException("invalid chat JSON: unsupported formatVersion " + version);
        }
    }

    private dev.langchain4j.data.message.ChatMessage toLangChain4j(final ChatMessage message) {
        return switch (message) {
            case PromptMessage prompt -> UserMessage.from(prompt.content());
            case ThoughtMessage thought -> AiMessage.builder().thinking(text(thought)).build();
            case ReplyMessage reply -> AiMessage.from(text(reply));
            case ToolInvocationMessage invocation -> AiMessage.from(
                ToolExecutionRequest.builder()
                    .name(invocation.invocation.name)
                    .arguments(invocation.invocation.arguments.toString())
                    .build()
            );
            case ToolExecutionMessage execution -> ToolExecutionResultMessage.from(null, null, text(execution));
            case ErrorMessage error -> CustomMessage.from(Map.of(
                ATTRIBUTE_CONTENT, text(error), ATTRIBUTE_SEND, false
            ));
        };
    }

    private ChatMessage fromLangChain4j(final dev.langchain4j.data.message.ChatMessage message) {
        return switch (message) {
            case UserMessage user -> new PromptMessage(user.singleText());
            case AiMessage ai when ai.hasToolExecutionRequests() -> {
                final ToolExecutionRequest request = ai.toolExecutionRequests().get(0);
                yield new ToolInvocationMessage(
                    new InvocationJSONObject(request.name(), new JSONObject(request.arguments()))
                );
            }
            case AiMessage ai when ai.text() == null -> new ThoughtMessage(ai.thinking());
            case AiMessage ai -> new ReplyMessage(ai.text());
            case ToolExecutionResultMessage result -> new ToolExecutionMessage(result.text());
            case CustomMessage custom -> new ErrorMessage((String) custom.attributes().get(ATTRIBUTE_CONTENT), null);
            default -> throw new IllegalArgumentException("unsupported message type " + message.type());
        };
    }

    // null content is saved as empty text, since LangChain4j messages do not accept it
    private String text(final ChatMessage message) {
        return message.content() == null ? "" : message.content();
    }

    private JSONObject toJSON(final ChatTokenUsage usage) {
        final JSONObject json = new JSONObject();
        json.put("inputTokenCount", usage.inputTokenCount());
        json.put("outputTokenCount", usage.outputTokenCount());
        json.put("totalTokenCount", usage.totalTokenCount());
        json.put("contextTokenCount", usage.contextTokenCount());
        return json;
    }

    private ChatTokenUsage toTokenUsage(final JSONObject json) {
        return new ChatTokenUsage(
            integer(json, "inputTokenCount"), integer(json, "outputTokenCount"),
            integer(json, "totalTokenCount"), integer(json, "contextTokenCount")
        );
    }

    private Integer integer(final JSONObject json, final String key) {
        return json.has(key) ? json.getInt(key) : null;
    }
}
