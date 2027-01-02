# Project Name: Uzzo LLM – JavaScript domain
**Version:** 0.0.1-SNAPSHOT

## Overall Description
Provides `JavaScriptTools`, a tool that lets a model run a piece of JavaScript for pure computation (calculations, string and data transformations) and get back its result as a string. Scripts run in an embedded, sandboxed Mozilla Rhino engine in interpreted mode.

Decisions:
- Single `@Tool` method `execute(script: String)`, exposed to the model as the tool `JavaScript`: the only input is the script text; no separate input data or bindings are passed.
- The result is a string: the value of the last evaluated expression of the script converted to string as JavaScript's `String(value)` does (objects become `[object Object]`; a script wanting JSON ends with `JSON.stringify(...)`). Script errors (syntax or runtime) are thrown as LangChain4j's `ToolExecutionException` (as the other tools do) whose message, visible to the LLM, states the kind of error, its message and, when known, the line and column.
- Engine decision (2027-01-02): Mozilla Rhino (`org.mozilla:rhino`, MPL 2.0) in interpreted mode, replacing OpenJDK Nashorn. Nashorn has no interpreter: it compiles every script to JVM bytecode, which needs `createClassLoader`, `accessSystemModules`, `suppressAccessChecks` and other permissions that `@ToolResources` cannot express and the uzzo-mcp sandbox denies to tool code (measured, see `js/US-000047/notes.md`); `--loader-per-compile=false` only removes `createClassLoader` per call. Rhino's interpreter generates no classes. Accepted trade-offs: lower speed on long or hot scripts (irrelevant for small one-shot scripts, where Rhino is usually faster since nothing is compiled) and less exact ES5.1 conformance; gained: ES6 as default language level, and an instruction observer that makes the future timeout enforceable.
- Isolation is at engine level: safe standard objects only (`initSafeStandardObjects`, no `Packages`/`java` globals), a `ClassShutter` denying every Java class, a fresh scope per call. Scripts have no access to Java, files, network, processes or the environment, and nothing persists between calls.
- Scripts target the language level of the Rhino default (ES6).
- No timeout: a long-running or endless script blocks the call (tracked as a future enhancement).
- Like every tool, `JavaScriptTools` declares with `@ToolResources` what it really requires access to (Rhino included), found by analysis and tests, not guessed (see `resources/scope.md`).
- Package `ste.llm.tools.rhino`, named after what it is built on; it uses only the public API of `ste.llm.tools`.

## In-Scope Capabilities
* **js** (`ste.llm.tools.rhino`):
  - [ ] `JavaScriptTools` with one `@Tool` method `execute(script)`, tool name `JavaScript`, returning a `String`, with a `@ToolPolicy` (READONLY: it changes nothing outside the engine)
  - [ ] Dependency `org.mozilla:rhino:1.9.1`, interpreted mode
  - [ ] Result of the last expression returned as string; syntax and runtime errors thrown as `ToolExecutionException` with a clear message (kind, message, line/column when known)
  - [ ] Java access denied (`Packages`, `java.*`, `JavaImporter` unavailable) and no global to load scripts or exit
  - [ ] No state shared between calls (globals defined in one call are not visible in the next)
  - [ ] `@ToolResources` declarations for what the engine really requires access to
  - [ ] Unit tests: evaluation, error reporting, Java and global-function denial, isolation between calls, declared resources

## Out-of-Scope / Future Enhancements
* Execution timeout and interruption of runaway scripts (future evolution; Rhino's instruction observer in interpreted mode allows stopping a runaway script)
* Running scripts in a separate process with hard CPU/memory limits
* Passing input data (JSON, bindings) to the script
* Structured result (separate result, console output, error fields) and capturing `print`/`console.log`
* Calling other tools, Java objects or host services from scripts
* File, network or environment access from scripts
* Limits on heap usage, regex backtracking, script or result size
* Compiled (bytecode) mode of Rhino, OpenJDK Nashorn, GraalJS and other engines

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j 1.21.0, Mozilla Rhino 1.9.1 (MPL 2.0), JUnit 5, AssertJ (BDD style)
* **Target Systems/Platforms**: Any JVM application using LangChain4j tools
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`
  - Nashorn Sandbox Guide (superseded engine, kept for the isolation rules): `uzz/library/sandboxed_openjdk_nashorn_guide.md`

### Keywords
- javascript
- rhino
- sandbox
- script
- tools
- langchain4j
