# US-000043 — Notes

## Technical plan
- `Chat.history()` returns an unmodifiable `List<dev.langchain4j.data.message.ChatMessage>` built from the chat's messages each time it is called, so it always reflects edits. The mapping lives in the package-private `HistoryBuilder`.

## Mapping
- `PromptMessage` -> `UserMessage`.
- A run of consecutive actor messages (`ThoughtMessage`, `ReplyMessage`, `ToolInvocationMessage`) -> one `AiMessage`: thoughts joined as its thinking, replies joined as its text, invocations as its tool execution requests, in order. Several thoughts or replies in one run are joined with a blank line.
- `ToolExecutionMessage` -> `ToolExecutionResultMessage`, linked to a tool request of the preceding `AiMessage`.
- `ErrorMessage` is shown but not sent: it is left out and does not split a run.

## Linking tool results to requests
The chat model stores no ids for tool invocations or results. Results are paired with the requests of the preceding `AiMessage` by position: the first result answers the first request, and so on. Each pair gets a generated id (`call-<n>`, unique in the history) used as the request id and the result id, and the result takes the request's tool name.
- A result with no request left to answer (e.g. its invocation was deleted) is left out.
- A request with no result (e.g. its result was deleted, or the tool is still running) is left out of the `AiMessage`, since providers reject tool calls without results; an `AiMessage` left with no text, thinking or requests is dropped.
- Dropped messages are logged at FINE.
- A chat always starts with its prompt, so the "empty chat" scenario of the story is checked as a chat with only its prompt, whose history is that prompt alone.
- Tool call ids are generated at each `history()` call and are not saved: they only need to match within one request. The ids a provider originally returned are not kept by the chat model.
- The AiMessage attributes are empty: no internal attribute reaches the model, and errors (the only messages carrying `uzzo.send=false`, in the saved JSON) are never in the history.

## Tests
`ChatHistoryTest` (11 tests: order with thinking, tool request and result; several results paired by position; unique call ids; errors left out; joined replies; edits and deletions; deleted invocation; request without result; empty AiMessage dropped; history accepted by a LangChain4j `ChatRequest`). `mvn clean install` passes; Viber compiles against the installed snapshot.
