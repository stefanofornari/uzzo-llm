# Project Name: Uzzo LLM – Maven domain
**Version:** 0.0.1-SNAPSHOT

## Overall Description
`MavenTools` lets the AI Assistant run Maven in the project base directory with the arguments it provides (for example `clean test -Dtest=FooTest`).

> **Broad access.** Running Maven means running arbitrary code: plugins, build extensions, tests and anything they start. A sandbox is unlikely to restrict a Maven build usefully, so the host application (e.g. uzzo-mcp) will probably relax its sandbox constraints for this tool's calls, ask the user for a session grant and log each invocation. That is the host's responsibility, not uzzo-llm's: uzzo-llm declares the tool `INTERACTIVE` and the README gives integrators these suggestions.

Decisions:
- **Execution**: Maven runs as a child process (`ProcessBuilder`) with `baseDir` as working directory. If `baseDir` contains the Maven wrapper (`mvnw`), it is used; otherwise `mvn` from the `PATH`. Arguments are given as a list of strings and passed as is, without a shell (no expansion, no `;`, `&&`, pipes or redirection). No restrictions on goals or arguments.
- **Result**: a structured result with `stdout`, `stderr` and `exitCode`, like the Shell tool.
- **Output limit**: stdout and stderr are truncated at a configurable limit (constructor argument, default 2048 characters, same as `ShellTools`). Maven output is long and the important part is usually at the end (build result, failures), so the tail is kept. When the output is truncated, the full output is saved to a file and the result tells the LLM the total size and the file path, so it can read it with another tool (for example the file system or shell tools).
- **Full output file**: saved in `baseDir/target/uzzo` (inside the project, so the file system tools can read it, and removed by `mvn clean`). Not configurable for now. One file per invocation, with a unique name.
- **JVM selection**: the tool method takes an optional `jvm` label. Labels are mapped to a `JAVA_HOME` in configuration, for example `"jvm": {"jdk21": "/opt/openjdk21", "jdk17": "/opt/openjdk17"}`. The integrating application reads the configuration and passes the mapping to the constructor (`Map<String, Path>`, optional, default empty); uzzo-llm does not read configuration files. With a label, Maven runs with `JAVA_HOME` set to the mapped path; without it, the inherited environment is used. An unknown label is an error (non-zero exit code, Maven not started) listing the available labels.
- **Dynamic tool description**: the `jvm` labels configured must be declared in the tool description seen by the LLM, so the description cannot be the static text of the `@Tool` annotation. `MavenTools` builds its LangChain4j `ToolSpecification` at construction: the parameters schema derived from the annotated method, and a description listing the configured labels (or stating that no JVM can be selected when the mapping is empty). The integrating application registers the tool with this specification (for example through a `ToolProvider` or the `tools(Map<ToolSpecification, ToolExecutor>)` builder), not by annotation scanning. This is new to the library: no other tool has a dynamic description today.
- **Grant**: uzzo-llm only declares the need. The tool is `@ToolPolicy(INTERACTIVE)` and declares its resources with `@ToolResources`, including a new `JVM` resource `processes` (starting a child process). Asking the user, storing the session grant and relaxing the sandbox belong to uzzo-mcp.
- **No warning log in uzzo-llm**: logging the invocation with a warning is done by the host application.
- **No timeout**: the call waits until Maven ends. Timeout and interruption stay out of scope, as for the Shell tool.
- No dependency on uzzo-mcp concepts (sessions, grants, sandbox).

## In-Scope Capabilities
* **maven** (`ste.llm.tools.maven`):
  - [ ] Public class `MavenTools` extending `AbstractTool`, constructor `baseDir: Path`, optional `outputLimit` (default 2048) and optional JVM label mapping (`Map<String, Path>`, default empty)
  - [ ] Single `@Tool` method running Maven with a list of arguments and an optional `jvm` label, returning `stdout`, `stderr` and `exitCode`
  - [ ] `MavenTools` exposes its `ToolSpecification` (and a matching `ToolExecutor`) whose description lists the configured JVM labels; with an empty mapping the description says no JVM can be selected
  - [ ] `jvm` label resolved through the mapping and set as `JAVA_HOME` of the child process; inherited environment when omitted; unknown label rejected with the list of available labels
  - [ ] Uses `mvnw` in `baseDir` if present, otherwise `mvn` from `PATH`; clear error with non-zero exit code if neither is found
  - [ ] Arguments passed without a shell
  - [ ] Output over the limit truncated keeping the tail; result reports truncation, total size and the path of the file with the full output
  - [ ] `@ToolPolicy(INTERACTIVE)`
  - [ ] `@ToolResources` declaring the `JVM` resource `processes` and the variables and properties really accessed (for example `PATH`, `JAVA_HOME`, `MAVEN_OPTS`, `user.dir`), found by analysis and tests, not guessed
  - [ ] Unit tests: wrapper vs `mvn` selection, missing Maven, JVM label resolution and unknown label, dynamic description with and without labels, exit code propagation, truncation and full output file, declared policy and resources

* **resources**:
  - [ ] New `JVM` resource name `processes` (starting child processes), extending the names defined in `resources/scope.md`

* **Documentation**:
  - [ ] README section on `MavenTools` with suggestions to integrators on broad access, sandboxing, session grant and logging

## Out-of-Scope / Future Enhancements
* Asking the user, storing the session grant, relaxing the sandbox and logging invocations (host application, e.g. uzzo-mcp)
* Timeout, cancellation, progress streaming of a running build
* Allowlist or validation of goals and arguments
* Running Maven in the same JVM (maven-embedder)
* Restricting what the build can do in uzzo-llm (sandboxing is the host application's decision)
* Parsing Maven output (test reports, compiler errors) into structured data
* Cleanup or rotation of full output files (besides `mvn clean`)
* Interactive input (stdin), choosing the Maven version
* Configurable full output directory
* A generic mechanism for dynamic descriptions in other tools (only `MavenTools` needs it now)
* Changing the JVM mapping after construction
* Reading the JVM configuration in uzzo-llm (done by the integrating application)
* Validating that a mapped `JAVA_HOME` exists or contains a JDK before running
* Running other external processes (`java`, `gradle`, ...)

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j, JUnit 5, AssertJ (BDD style)
* **Target Systems/Platforms**: Any JVM application using the tools, with Maven or a Maven wrapper available; under uzzo-mcp, a session grant and relaxed sandbox decided by uzzo-mcp
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`
  - Resources: `uzz/stories/resources/scope.md`

### Keywords
- maven
- build
- external process
- sandbox
- grant
- output truncation
- jvm
- java_home
- tool specification
- tools
