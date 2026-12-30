# Development Framework

## Purpose

How the Uzzo LLM library is built, tested, and run.

## Technology Stack

- **Language / Runtime**: Java 21 LTS (run with `-Djava.security.manager=allow`)
- **Frameworks / Libraries**: LangChain4j, com.github.stefanofornari:lazy-java
- **Build Tool**: Maven
- **Test Tools**: JUnit Jupiter and AssertJ, Maven Surefire

## Development Workflow

- Follow TDD where practical: write a failing test, make it pass, then refactor.
- Keep the server buildable and startable after every change.
- Verify changes with `mvn clean package` before handing them over.

## Build and Execution

- **Build**: `mvn clean package`
- **Test**: `mvn test`
- **Install**: `mvn clean install`

### Keywords
- development-framework
- toolchain
- build
- testing
- workflow
