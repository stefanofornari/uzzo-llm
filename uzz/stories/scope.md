# Project Name: Uzzo LLM
**Version:** 0.0.1-SNAPSHOT

## Overall Description
Uzzo LLM is a library that provides LangChain4j tools for various domains. It is a generic module intended to provide tools to different types of modules (NetBeans platform, MCP servers, etc.) without tying them to any specific framework.

Tools that take a base directory use `java.nio.file.Path` in their constructors.

Packages: the code shared by all tools (`Tool`, `AbstractTool`, `ToolPolicy`, `@ToolResources`, `ResourceType`, `InputTool`, `InvocationJSONObject`, `ToolNotFoundException`) is in `ste.llm.tools`; each tool lives in its own subpackage named after what it is built on: `ste.llm.tools.fs` (`FileSystemTools`), `ste.llm.tools.unix4j` (`ShellTools`, `ShellResult`), `ste.llm.tools.jgit` (`GitTools` and its helpers, and the build step that patches JGit), `ste.llm.tools.indexer` (`IndexerTools`) and `ste.llm.tools.util` (`UtilTools`). A tool needs only the public API of `ste.llm.tools`.

Functional domains:
- **model**: The chat model (`ste.llm.chat.model`): saving and restoring a chat as JSON, editing and deleting messages with change notifications, and the history to send to the model. Domain scope: `model/scope.md`.
- **shell**: Provides a `Shell` tool that executes Unix command pipelines using unix4j, returning structured results with stdout, stderr, and exit code. No dependency on uzzo-mcp concepts (sessions, grants, sandbox).
- **filesystem**: Provides file system operations (read, write, find, search, list, create, delete) with policy-based access control (READONLY, READWRITE).
- **git**: Provides `GitTools`, git status, history, commit, branch and remote operations in pure Java with Eclipse JGit. Domain scope: `git/scope.md`.
- **indexer**: Provides `IndexerTools`, search and navigation of an indexed repository, built on [Uzzo Indexer](https://github.com/stefanofornari/uzzo-indexer), which documents the indexing itself. Domain scope: `indexer/scope.md`.
- **maven**: Provides `MavenTools`, running Maven with given arguments as a child process. It has broad access: sandboxing, session grant and logging are left to the host application (see `maven/scope.md`). Domain scope: `maven/scope.md`.
- **js**: Provides `JavaScriptTools`, running a JavaScript string in a sandboxed Rhino engine (interpreted mode) and returning its result as a string. Domain scope: `js/scope.md`.
- **resources**: Provides the `@ToolResources` annotation with which tools declare the environment variables, system properties and JVM operations (exit hooks) they require access to, for a sandbox to enforce. Domain scope: `resources/scope.md`.

## In-Scope Capabilities

* **shell**:
  - [ ] A public class `ShellTools` with `@Tool` annotated method(s)
  - [ ] Constructor takes `baseDir: Path` and optional `outputLimit` (default 2048)
  - [ ] Single `@Tool` method `execute(command: String)` returning a result object with `stdout`, `stderr`, `exitCode`
  - [ ] Uses unix4j (`org.unix4j:unix4j-command:0.6`) to execute pipe-only command strings
  - [ ] Supports commands: cat, cd, cut, echo, find, grep, head, ls, sed, sort, tail, uniq, wc, xargs
  - [ ] Rejects unsupported syntax with error on stderr and non-zero exit code
  - [ ] Output truncated at configured limit; truncation indicated in result with total size
  - [ ] No dependency on uzzo-mcp (no sessions, grants, DotEnv, sandbox, temporary directory)
  - [ ] Unit tests for command execution, syntax rejection, output truncation, working directory handling

* **filesystem**:
  - [ ] File system tools (read, write, find, search, list, create, delete) with `@Tool` annotations
  - [ ] Constructor takes the base directory as `Path`
  - [ ] Policy-based access control via `@ToolPolicy` (READONLY, READWRITE, INTERACTIVE, UNKNOWN)
  - [ ] Base directory enforcement (paths outside base directory are rejected)
  - [ ] Human-in-the-middle support for interactive approval

* **git** (details in `git/scope.md`):
  - [ ] `GitTools` with one `@Tool` method per operation and a `@ToolPolicy` each
  - [ ] Constructor takes the repository base directory as `Path`
  - [ ] Local read and write operations; fetch, fast-forward pull and push over HTTPS

* **indexer** (details in `indexer/scope.md`):
  - [ ] `IndexerTools` with one `@Tool` method per operation: Search, FetchSnippet, Outline, Neighbors, RepoMap, AddSummary, IndexFile

* **maven** (details in `maven/scope.md`):
  - [ ] `MavenTools` running Maven with given arguments, output truncation with full output saved to file, `INTERACTIVE` policy for a session grant

* **js** (details in `js/scope.md`):
  - [ ] `JavaScriptTools` with `execute(script)` returning the result as a string, no Java, I/O or network access

* **resources** (details in `resources/scope.md`):
  - [ ] `@ToolResources` / `@ToolResource` annotation to declare environment variables, system properties and JVM operations, on tool classes and `@Tool` methods
  - [ ] Existing tools declare the resources they really require access to

## Out-of-Scope / Future Enhancements
* Persistent working directory across calls (`cd` that sticks)
* File mutation commands in shell tool: `cp`, `mv`, `rm`, `tee`, redirection (`>`, `>>`)
* Additional shell syntax: `;`, `&&`, `||`, `<`, command substitution, globbing, variables, environment expansion, script files
* Running external processes other than Maven (`java`, `gradle`, etc.; Maven is in `maven/scope.md`)
* One MCP tool per command, structured (JSON) pipeline input
* Interactive input (stdin), output paging
* Timeout or interruption of running pipelines
* Saving full output to a temporary directory (requires session context)
* Integration with uzzo-mcp's session/grants/sandbox (belongs in uzzo-mcp)
* Git: clone, SSH, merge, rebase, reset (see `git/scope.md`)
* The index itself (classification, parsing, ranking, persistence, watching): belongs to Uzzo Indexer

## Technical Context & Infrastructure

* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j 1.21.0, unix4j-command 0.6 (MIT), lambda-loop 0.6.1, lazyjava-core 0.0.1, Mozilla Rhino 1.9.1 (MPL 2.0), Eclipse JGit 7.8.1 (EDL 1.0), uzzo-indexer 0.0.0-SNAPSHOT
* **Target Systems/Platforms**: Any JVM application using LangChain4j tools
* **Project Reference Docs**:
  - Project Overview: `uzz/project/overview.md`
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
- scope
- requirements
- boundaries
- in-scope
- out-of-scope
- langchain4j
- tools
- shell
- unix4j
- filesystem
- git
- jgit
- indexer
- maven
- javascript
- rhino
