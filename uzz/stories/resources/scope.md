# Project Name: Uzzo LLM – Resources domain
**Version:** 0.0.1-SNAPSHOT

## Overall Description
Tools declare the host resources they require access to (environment variables, system properties and JVM-wide operations such as exit hooks), so that the execution environment knows they may be requested and can give each tool a restricted view of them. The design of the sandbox is in `uzz/project/sandbox.md`. This domain covers the declaration only: enforcement, the Java agent and the view registry belong to the sandbox project.

Decisions:
- A single generic annotation, `@ToolResources`, holds one or more `@ToolResource(type, names)` entries, for example `@ToolResources({ @ToolResource(type = VARIABLES, names = {"A", "B"}), @ToolResource(type = PROPERTIES, names = {"x"}) })`.
- `ToolResource.type` is an enum (`VARIABLES`, `PROPERTIES`, `JVM`), so other resource kinds can be added later without changing the annotation.
- `names` is a `String[]` of exact names. No wildcards, no patterns, no default values.
- The annotation can be used on a tool class and on `@Tool` methods. The declarations of a class and of a method add up, and the declarations of a class are inherited by its subclasses.
- A tool declares everything it requires access to. There is no implicit base set.
- The sandbox identifies a tool by its class fully qualified name.
- JVM exit hooks (decision, see `jvm-exit-hooks.md` for the options and considerations): a tool that needs `Runtime.addShutdownHook` (JGit does, through `ShutdownHook` and `FS.FileStoreAttributes`) declares it with a `JVM` resource named `shutdownHooks`, and the sandbox grants the permission only to the tools that declare it and that the tool grant file allows. Always allowing it and rewriting the tool bytecode are kept as fallbacks, not implemented.
- This domain only declares. The grant file entry, the operation mode and the enforcement belong to the sandbox project.

## In-Scope Capabilities

* **Annotation** (`ste.llm.tools`):
  - [ ] `@ToolResources` holding `@ToolResource(type, names)` entries, `RUNTIME` retention, targets `TYPE` and `METHOD`
  - [ ] `ResourceType` enum with `VARIABLES`, `PROPERTIES` and `JVM`
  - [ ] Declarations on a class are inherited by its subclasses
  - [ ] `JVM` names are exact names of JVM-wide operations; the names defined now are `shutdownHooks`, `processes` (starting child processes, declared by `MavenTools`, see `maven/scope.md`), `enableContextClassLoaderOverride` and `setContextClassLoader` (what the JDK common `ForkJoinPool` checks when it creates a worker, for `CompletableFuture.supplyAsync`; declared by `GitTools` and `MavenTools`)
  - [ ] Unit tests: runtime retention and reflection access, several entries of the same type, class and method declarations adding up, inheritance by subclasses

* **Existing tools**:
  - [ ] `GitTools`, `ShellTools`, `FileSystemTools` and `UtilTools` declare the variables and properties they really require access to, libraries included, found by analysis and tests (for example `GIT_TRACE_PERFORMANCE` accessed by JGit's `SystemReader`), not guessed
  - [ ] `GitTools` declares `JVM` `shutdownHooks` at class level (any Git tool can reach JGit's hook registration, and a denied registration breaks JGit's classes for the life of the tool class loader)
  - [ ] `GitTools` and `MavenTools` declare `JVM` `enableContextClassLoaderOverride` and `setContextClassLoader` at class level: JGit measures the timestamp resolution of the file system (`FS.FileStoreAttributes`, reached for example by listing branches) and `MavenTools` reads the error output of the build with `CompletableFuture.supplyAsync`, and the common pool creates a worker (`InnocuousForkJoinWorkerThread`) that overrides and sets its context class loader. Idle workers exit after a while, so any call can be the one that creates the next worker
  - [ ] A tool that accesses nothing declares nothing

## Out-of-Scope / Future Enhancements
* Enforcement, Java agent, view registry and per-instance view clones (sandbox project)
* Default values, wildcards and name patterns
* Resource types other than variables, properties and JVM operations (files, hosts, ...)
* JVM operations other than `shutdownHooks`, `processes`, `enableContextClassLoaderOverride` and `setContextClassLoader` (for example `Runtime.exit`, which stays never granted)
* Always allowing `shutdownHooks`, and rewriting `Runtime.addShutdownHook` in tool bytecode (kept as fallbacks, see `jvm-exit-hooks.md`)
* The grant file entry, the operation mode (`e`) and its enforcement (sandbox project, implemented by uzzo-mcp: `uzzo-mcp/resources/US-000021`, `uzzo-mcp/resources/US-000024`, `uzzo-mcp/resources/US-000025`)
* A shared reader of declarations in uzzo-llm (the sandbox reads them by reflection)
* A `SystemReader` delegate or any other JVM-wide override in `GitTools`
* Validation of names against the real environment

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, JUnit 5, AssertJ (BDD style)
* **Target Systems/Platforms**: Any JVM application using the tools; enforcement requires the sandbox (SecurityManager plus agent)
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`
  - Sandbox Design: `uzz/project/sandbox.md`

### Keywords
* resources
* annotation
* environment variables
* jvm
* shutdown hooks
* system properties
* sandbox
* tools
