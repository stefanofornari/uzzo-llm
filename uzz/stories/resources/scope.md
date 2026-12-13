# Project Name: Uzzo LLM – Resources domain
**Version:** 0.0.1-SNAPSHOT

## Overall Description
Tools declare the host resources they require access to (environment variables and system properties), so that the execution environment knows they may be requested and can give each tool a restricted view of them. The design of the sandbox is in `uzz/project/sandbox.md`. This domain covers the declaration only: enforcement, the Java agent and the view registry belong to the sandbox project.

Decisions:
- A single generic annotation, `@ToolResources`, holds one or more `@ToolResource(type, names)` entries, for example `@ToolResources({ @ToolResource(type = VARIABLES, names = {"A", "B"}), @ToolResource(type = PROPERTIES, names = {"x"}) })`.
- `ToolResource.type` is an enum (`VARIABLES`, `PROPERTIES`), so other resource kinds can be added later without changing the annotation.
- `names` is a `String[]` of exact names. No wildcards, no patterns, no default values.
- The annotation can be used on a tool class and on `@Tool` methods. The declarations of a class and of a method add up, and the declarations of a class are inherited by its subclasses.
- A tool declares everything it requires access to. There is no implicit base set.
- The sandbox identifies a tool by its class fully qualified name.

## In-Scope Capabilities

* **Annotation** (`ste.llm.tools`):
  - [ ] `@ToolResources` holding `@ToolResource(type, names)` entries, `RUNTIME` retention, targets `TYPE` and `METHOD`
  - [ ] `ResourceType` enum with `VARIABLES` and `PROPERTIES`
  - [ ] Declarations on a class are inherited by its subclasses
  - [ ] Unit tests: runtime retention and reflection access, several entries of the same type, class and method declarations adding up, inheritance by subclasses

* **Existing tools**:
  - [ ] `GitTools`, `ShellTools`, `FileSystemTools` and `UtilTools` declare the variables and properties they really require access to, libraries included, found by analysis and tests (for example `GIT_TRACE_PERFORMANCE` accessed by JGit's `SystemReader`), not guessed
  - [ ] A tool that accesses nothing declares nothing

## Out-of-Scope / Future Enhancements
* Enforcement, Java agent, view registry and per-instance view clones (sandbox project)
* Default values, wildcards and name patterns
* Resource types other than variables and properties (files, hosts, ...)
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
* system properties
* sandbox
* tools
