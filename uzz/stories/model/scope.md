# Project Name: Uzzo LLM (domain: model)
**Version:** 0.0.1-SNAPSHOT

## Overall Description
The chat model (`ste.llm.chat.model`: `Conversation`, `Chat`, messages, `ChatTokenUsage`) is used by chat applications such as Viber. This domain makes a chat persistable and editable: the chat keeps its history as LangChain4j messages and exposes application messages (prompt, reply, thought, tool invocation, tool result, error) as views addressed by the message object and its part; messages can be changed and deleted with change notifications; ids are internal and used only to keep identity in the saved JSON; the history to send to the model is built from the chat, skipping display-only messages (`viber.send=false`); and a chat is serialized to JSON `{formatVersion, id, modelName, tokenUsage, messages}` with LangChain4j's `ChatMessageSerializer`.

Driven by Viber's [chat persistence scope](https://github.com/stefanofornari/viber/blob/main/uzz/stories/persistence/scope.md).

## In-Scope Capabilities
* **model**:
  - [x] Save a chat to JSON and restore it exactly, including model name and token usage
  - [x] Edit and delete messages (or parts of a reply) with added/updated/removed notifications
  - [x] Ordered history to send to the model, leaving out shown-only messages

## Out-of-Scope / Future Enhancements
* Files, folders, discussions and save triggers (application side, e.g. Viber)
* Wiring actors or `ChatMemoryStore` (application side)
* Format migration between versions; atomic writes
* UI editing of messages

## Technical Context & Infrastructure
* **Development Toolchain**: Java, Maven, LangChain4j 1.24.x, JUnit 5, AssertJ
* **Target Systems/Platforms**: Java library
* **Project Reference Docs**:
  - Coding Standard: `project/coding_standard.md`
  - Development Framework: `project/development_framework.md`

### Keywords
- chat-model
- persistence
- message-identity
- langchain4j
- serialization
