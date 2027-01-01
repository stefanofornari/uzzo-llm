# US-000042 — Notes

## Technical plan
- `Chat.update(ChatMessage message, ChatMessage replacement)` and `Chat.remove(ChatMessage message)`, addressing the message by the object the caller holds (reference identity, not `equals`, since messages are records and two equal messages are different messages).
- New `ChatListener` interface with default no-op methods `messageAdded`, `messageUpdated`, `messageRemoved`, `tokenUsageChanged`, `modelNameChanged`; `Chat.addListener` / `removeListener`.
- The change is applied before listeners are called; listeners run in registration order on the calling thread; an exception from a listener is logged and does not stop the others.
- The existing `addTokenUsageListener(Consumer<Chat>)` stays, because Viber uses it.

## Decisions
- Reply "parts": in the current chat model thinking, text and tool requests of a reply are already separate messages (`ThoughtMessage`, `ReplyMessage`, `ToolInvocationMessage`), so changing or deleting a part is changing or deleting that message. Grouping them back into one LangChain4j `AiMessage` belongs to US-000043.
- The first message is the chat's prompt: it can be updated with another `PromptMessage`, but not removed and not replaced by another type (`IllegalArgumentException`). `prompt()` returns the current first message.
- Mutations are serialized on the chat so concurrent updates cannot lose each other; reads keep using the copy-on-write list.
- `Chat` no longer keeps a separate `prompt` field: `prompt()` returns the first message, so an updated prompt is always consistent.
- Token usage and model name changes notify `ChatListener`s too; the legacy token usage `Consumer` listeners are still notified first.
- Restoring a chat with `ChatJSONCodec` adds messages before any listener can be registered, so a restore never notifies.

## Tests
`ChatEditTest` (12 tests: every acceptance scenario plus prompt rules, null arguments and token usage / model name notifications). `ChatJSONCodecTest` now also checks that editing one of two identical restored messages leaves the other unchanged (the part of US-000041 deferred here). `mvn clean package` passes with LangChain4j 1.24.1; Viber compiles against the installed snapshot (JDK 26).
