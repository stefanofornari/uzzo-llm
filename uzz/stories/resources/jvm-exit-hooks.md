# JVM exit hooks for tools

Decision record for the `resources` domain. Status: decided, to be turned into stories.

## Problem
`GitTools` fails under the sandbox. `GitInit` is denied with `Denied ("java.lang.RuntimePermission" "shutdownHooks")`, because shutdown hooks are never granted to tool code (`uzzo-mcp/resources/US-000021`, `DenyByDefaultTest`).

## Cause (read in the JGit source)
- `Runtime.addShutdownHook` is called in one place only, `CleanupService.register`, called from the constructor of the enum singleton `org.eclipse.jgit.internal.util.ShutdownHook`.
- It is first reached by the static initialiser of `FS.FileStoreAttributes`, which `GitInit` hits through `RepositoryCache.FileKey.isGitRepository(basepath, FS.DETECTED)`.
- The `SecurityException` is thrown inside an enum constructor, so it becomes an `ExceptionInInitializerError`. `ShutdownHook` and `FileStoreAttributes` stay broken for the life of the tool's class loader, so every later Git tool of that session is likely to fail, not only `GitInit`.
- Initialising JGit before the manager is installed (the `JdkWarmup` approach) does not help: JGit is loaded by a `ToolClassLoader`, with tool code on the stack.

## What the listeners are for
Cleanup when the JVM exits abnormally, nothing in normal operation.
- `LockFile` removes its `.lock` file (`index.lock`, ref locks) while it holds a lock.
- `FS.FileStoreAttributes` shuts down the executor that saves filesystem timestamp measurements.
- `GC` and `CloneCommand` (the latter not used by uzzo-llm) clean up half-done work.

If the hooks never run, the only visible effect is a stale `.lock` file when the server is killed in the middle of a Git write.

## Options considered
1. **Allow `shutdownHooks` always** (one line in `alwaysAllowed`, `DenyByDefaultTest` case flipped). Smallest change, but every tool can register hooks that run at JVM exit and keep its class loader alive. The sandbox cannot tell JGit's call from a tool's own, since a tool jar can define classes in any package.
2. **Rewrite the call in the tool's bytecode**: `ToolClassLoader.defineClass` replaces `Runtime.addShutdownHook(Thread)` with a call to a server shim (`ToolRuntime.addShutdownHook(Runtime, Thread)`) that does nothing. `java.lang.Runtime` cannot be replaced (a non-bootstrap loader cannot define `java.*`, and `--patch-module java.base` would change the server too). Needs ASM (Java 21) and covers only direct calls, enough since reflection and method handles are already denied. Strictest: no tool can ever register a hook, and the enum initialises normally.
3. **A grant**, the same way environment variables are handled: a resource `jvm` with an operation `e` (execute: run protected methods in the sandbox JVM, next to `ro`, `rw` and `r`), declared by the tool with `@ToolResource` and listed in the tool grant file (`config/tool-grants.json`) like `varenv` and `sysprops`, so a tool gets the permission only when the file allows it for that tool class.

## Decision
Option 3. Options 1 and 2 stay as the fallback and as a comparison: 2 is the strictest, 1 is the smallest. If the hook is granted, the sandbox allows `RuntimePermission shutdownHooks` only for a call whose session holds the `jvm:e` grant, like the other grants (`uzzo-mcp/resources/US-000024`, `uzzo-mcp/resources/US-000025`).

## What this repository does
Declaration only (see `scope.md`): `ResourceType.JVM`, the name `shutdownHooks`, and `GitTools` declaring it at class level. Grant file and enforcement are in the sandbox project, implemented by uzzo-mcp. Stories: `US-000019` (annotation) and `US-000020` (GitTools declaration).

## Open points
- Spelling of the target (`shutdownHooks` assumed). The operation `e` means "execute": executing protected methods in the sandbox JVM (confirmed by the user), so `jvm:e:shutdownHooks` grants calling `Runtime.addShutdownHook`.
- The entry in the tool grant file (`config/tool-grants.json`, keyed by `<jar>!<tool class>`, then resource type, then mode, then exact names), assumed to be `"jvm": { "e": ["shutdownHooks"] }` next to `varenv` and `sysprops`.
- How the declaration is written here: assumed a new `ResourceType.JVM`, with `@ToolResource(type = JVM, names = "shutdownHooks")`. The annotation has no mode, so the mode `e` would be derived by the sandbox from the type; to confirm.
- Whether the grant is requested by the agent at registration (`jvm:e:...`) or taken from what the tool declares.
- Whether `jvm` will later cover other JVM-wide operations (for example `Runtime.exit`, which stays never granted for now).

### Keywords
* shutdown hooks
* sandbox
* jvm resource
* JGit
* grants
