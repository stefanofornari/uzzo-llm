# maven/US-000036 — Notes

## Plan
- `ste.llm.tools.maven.MavenTools` (extends `AbstractTool`), `@Tool("Maven")` method `mvn(List<String> arguments)` annotated `@ToolPolicy(INTERACTIVE)`.
- `ste.llm.tools.maven.MavenResult`: record with `stdout`, `stderr`, `exitCode` (truncation fields come with maven/US-000037).
- Executable: `baseDir/mvnw` if it exists and is executable, otherwise the first executable `mvn` in the directories of `PATH`. Resolved at each call, so adding a wrapper later is picked up.
- `ProcessBuilder(command + arguments)`, working directory `baseDir`; stdout and stderr read concurrently (stderr on a separate thread) to avoid a full pipe blocking the build.
- Maven not found: no exception, `MavenResult` with exit code 127 (shell convention for "command not found") and a message on stderr.

## Decisions
- `PATH` is read through the protected method `path()` so tests can provide a controlled `PATH` with a subclass, instead of changing the process environment.
- Tests use fake `mvnw`/`mvn` shell scripts that print their arguments and exit with a chosen code: no real Maven build in unit tests.
- An interrupted wait kills the process, restores the interrupt flag and returns a non-zero exit code.

## Implementation notes
- The `WARNING` log at every invocation was implemented and then removed: logging the invocation is the host application's job (see `maven/scope.md`).
- `MavenTools` declares no `@ToolResources` yet: `JVM` `processes` and the accessed variables/properties are maven/US-000039.
- Output is not truncated yet: maven/US-000037.
