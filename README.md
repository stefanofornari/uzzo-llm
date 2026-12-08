# Uzzo LLM

Uzzo LLM is a Java framework providing chat model abstractions and tooling for
LLM-powered assistants. It is built on top of [LangChain4j](https://github.com/langchain4j/langchain4j)
and offers:

- A conversation model (`Conversation`, `Chat`, and typed `ChatMessage` records) for
  structuring Viber/Actor exchanges.
- A tool framework (`Tool`, `AbstractTool`) with policy annotations
  (`@ToolPolicy`) to classify read-only vs. read-write/interactive operations.
- File system tools (`FileSystemTools`) for safe, project-scoped file read/write
  operations.
- Git tools (`GitTools`), in pure Java with [Eclipse JGit](docs/eclipse-jgit):
  status, history, commit, branches, fetch, pull and push. They never run filters
  or hooks, and only talk to the repository URL given by the application.
- Utility tools (`UtilTools`, `InputTool`) for echoing and interactive input.

## Requirements

- Java 21+
- Maven 3.9+

## Build

```bash
mvn clean install
```

Run the tests:

```bash
mvn test
```

## Usage

Add the dependency to your project (once published):

```xml
<dependency>
    <groupId>com.github.stefanofornari</groupId>
    <artifactId>uzzo-llm</artifactId>
    <version>0.0.0-SNAPSHOT</version>
</dependency>
```

## License

This project is licensed under the Apache License, Version 2.0. See the
[LICENSE](LICENSE) file for details.
