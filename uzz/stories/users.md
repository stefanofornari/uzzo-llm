# Users

Actors referenced by the `AS A [role]` clause of user stories. This list is
authoritative: stories must not invent roles that are not listed here. Add a
role only when the project genuinely has it.

- **Tool Developer**: A developer who creates LangChain4j tools using the uzzo-llm library. They need well-designed, reusable tool classes that follow LangChain4j conventions.
- **Application Developer**: A developer who integrates uzzo-llm tools into their application (e.g., a NetBeans plugin, an MCP server, a chat application). They configure and use the tools in their agent pipelines.
- **AI Assistant**: The language model that invokes the tools at runtime. The tool's input schema, behavior, and output format must be clear and predictable for the AI to use effectively.

### Keywords
- users
- actors
- personas
- roles