# US-000041 — Notes

## Technical plan
- New `ste.llm.chat.model.ChatJSONCodec` with instance methods `toJSON(Chat)` and `fromJSON(String)` (no static helpers, per coding standard).
- `Chat` gets an id (`UUID` string, generated) and a constructor `Chat(String id, PromptMessage prompt)` to restore it.
- Wrapper `{formatVersion: 1, id, modelName, tokenUsage, messages}` built with `org.json`; `messages` is the array produced by LangChain4j `ChatMessageSerializer.messagesToJson`, parsed and embedded as a JSON array, and read back with `ChatMessageDeserializer`.

## Message mapping (chat message -> LangChain4j message)
The type is recovered from the LangChain4j message structure, so no type attribute is needed:

| Chat message | LangChain4j message |
|---|---|
| PromptMessage | UserMessage (text) |
| ThoughtMessage | AiMessage with thinking and no text |
| ToolInvocationMessage | AiMessage with one tool execution request (name, arguments as JSON text) |
| ReplyMessage | AiMessage with text |
| ToolExecutionMessage | ToolExecutionResultMessage (text; no request id or tool name, which the chat model does not have) |
| ErrorMessage | CustomMessage with attributes `content` and `uzzo.send=false` |

## Decisions and deviations
- The Chat keeps its current message types; the LangChain4j form exists only in the JSON for now. Keeping the history as LangChain4j messages in memory is deferred to US-000043, where the history to send needs it.
- Message ids are not needed: US-000042 addresses messages by object identity. Editing one of two identical restored messages is tested in `ChatJSONCodecTest`.
- The only attribute is `uzzo.send` on errors, with the `uzzo.` prefix instead of `viber.`: this is a library and Viber is only one consumer.
- `ErrorMessage.cause` is not persisted (a Throwable is not restorable); a restored error has a null cause.
- uzzo-llm now builds with LangChain4j 1.24.1, the same as Viber.
- Errors: every restore failure is an `IllegalArgumentException` whose message starts with `invalid chat JSON:` (malformed JSON, missing or unsupported `formatVersion`, no leading prompt, unsupported message type). Nothing is returned on failure, so there is no partial chat.
- `modelName` and `tokenUsage` are omitted from the JSON when null; each token count is restored as null when missing.
- ToolExecutionMessage is not linked to its ToolInvocationMessage in the saved JSON; US-000043 links them by position when building the history.

## Tests
`ChatJSONCodecTest` (9 tests, one per acceptance scenario plus the leading-prompt check) and two id tests in `ChatTest`. `mvn clean package` passes.
