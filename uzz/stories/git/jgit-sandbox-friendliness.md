# JGit under the sandbox: problem and proposed patch

Decision record for the `git` domain. Status: problem confirmed, interim grants in place, patch decided, scoped and implemented (`ste.llm.tools.jgit.JGitSandboxPatch`, see Implementation); not yet verified by a real Maven build nor under the sandbox. Tracked by `resources/US-000020`, no story of its own. Complements `uzz/stories/resources/jvm-exit-hooks.md`, which covers the first of the denials below.

## Problem
`GitTools` runs inside the uzzo-mcp sandbox (a custom `SecurityManager`, deny by default, any tool class on the call stack makes the call restricted, `doPrivileged` does not elevate). JGit was not written for that: it does JVM-wide things in static initialisers and at JVM exit. Observed denials, in the order they appear in `GitInit`:

| Denial | Where (JGit source read, master) |
|--------|----------------------------------|
| `RuntimePermission accessUserInformation` | owner lookup in `FileUtils`; a user-facing grant `userinfo:r:/` is scoped in uzzo-mcp (`uzz/stories/sandbox/scope.md`), not implemented yet |
| `RuntimePermission shutdownHooks` | `ShutdownHook` enum constructor -> `CleanupService.register` -> `Runtime.addShutdownHook` (see `jvm-exit-hooks.md`) |
| `RuntimePermission setContextClassLoader` | `WorkQueue.<clinit>` creates a `ScheduledThreadPoolExecutor` whose thread factory calls `setContextClassLoader(null)` (JGit bug 517107, class loader leak) and `prestartAllCoreThreads()` |
| `RuntimePermission modifyThread`, at JVM exit | `ShutdownHook.cleanup()` calls `Executors.newWorkStealingPool()` before running the listeners, so under the sandbox no cleanup listener runs and a `SecurityException` is printed on stderr |

### Why `setContextClassLoader` is hit by every Git tool
`Repository.close()` calls the static `RepositoryCache.isCached(this)`, so every close initialises `RepositoryCache`. Its constructor runs `configureEviction`, which takes `WorkQueue.getExecutor()` and schedules the cleaner. No JGit configuration option avoids this.

### Why configuration or wrapping does not help
- The calls are in static initialisers, reached from almost any command; there is no entry point to wrap that skips them.
- Initialising JGit before the manager is installed does not work: JGit is loaded by a `ToolClassLoader` with tool code on the stack.
- Other sandbox-hostile spots exist (thread pools in `GC`, `PackWriter`, `IsolatedOutputStream`, `FS`; `getenv` in about 10 files; process execution in `FS*`, `TransportGitSsh`, `TransportLocal`, `DirCacheCheckout`, `PatchApplier`, `WorkingTreeIterator`), most on paths `GitTools` does not take, but not all verified.

## Interim solution (done, in uzzo-mcp)
`config/tool-grants.json`, entry for `GitTools`: `"jvm": { "e": ["setContextClassLoader", "shutdownHooks"] }`, plus `fs` grants for the Git configuration (see `uzzo-mcp/server/US-000041`).

Cost: a tool granted `setContextClassLoader` can change the context loader of server threads it runs on. `modifyThread` at exit stays denied, so the cleanup listeners never run (visible effect: a stale `.lock` file if the server is killed during a Git write, and the timestamp measurements of `FS.FileStoreAttributes` are not saved).

## Proposed solution: Byte Buddy patch at build time
Change the two JGit call sites so that JGit no longer needs these permissions, in the shaded jar that this repository delivers (`uzzo-llm-<version>-all.jar`, built by `maven-shade-plugin` with classifier `all`).

1. `WorkQueue$1.newThread`: drop the `setContextClassLoader(null)` call. Worker threads then inherit the creating thread's loader. Safe in our setting: the leak that bug 517107 fixes concerns application servers that redeploy; here the loader is the tool's own.
2. `CleanupService.register`: do not add the JVM shutdown hook. No hook, so no `shutdownHooks` grant, and no `modifyThread` at exit.

### How
- Byte Buddy rewrites the two methods in the shaded jar, after `maven-shade-plugin`. The Byte Buddy Maven plugin only transforms the project's own classes, so the step is a small program run with `exec-maven-plugin` in the `package` phase, reading the shaded jar and writing it back.
- The step fails the build if the expected pattern is not found (method missing, call not present exactly once), so a JGit upgrade cannot silently skip the patch.
- Tests: a unit test that loads the patched classes and checks that the two calls are gone; `GitTools` tests under the sandbox (uzzo-mcp side) that run without the two `jvm` grants.
- Licensing: JGit is EDL 1.0 (BSD-3). Keep the notices in `docs/eclipse-jgit/` and state in the docs that the shipped jar contains modified JGit classes.
- Once the patch is in, the `jvm` grants for `GitTools` can be removed from `tool-grants.json`, and the `shutdownHooks` `jvm` declaration on `GitTools` (resources/US-000020) with them. `ResourceType.JVM` stays.
- Only the `-all` jar is patched. The plain jar depends on the unpatched `org.eclipse.jgit`, so sandboxed use needs the `-all` jar (to be stated in the README).

### Alternatives considered
- **Shadow-source copies** of `WorkQueue` and `CleanupService` (about 200 lines) in our own source tree, ahead of JGit on the class path: no bytecode tooling, but silent divergence on every JGit upgrade.
- **Patched classes on the server class path**: rejected. The stack rule still denies, state would be shared between tools, and `ToolJarLoader` refuses tool classes the server can load.
- **Load-time patching in uzzo-mcp**: rejected. The server must stay tool-agnostic; tool-specific patches belong here.
- **Frame matching in the sandbox** (allow the call when the stack looks like JGit's) and **Git outside the sandbox**: rejected by the user.

## Upstream
Both changes are good candidates for JGit itself; the user will submit the PRs. Pitch them as laziness and avoiding needless threads, not as SecurityManager support (deprecated for removal).
1. Make the `RepositoryCache` cleaner (and so `WorkQueue`) lazy: initialise it only when a repository is actually cached, not on `close()`.
2. Run the `ShutdownHook` listeners without `newWorkStealingPool()`.

When a JGit release with both changes is adopted, remove the Byte Buddy step.

## Implementation
- `src/test/java/ste/llm/tools/jgit/JGitSandboxPatch.java`: Byte Buddy (`AsmVisitorWrapper`) removes the two calls (`INVOKEVIRTUAL`, replaced by two `POP`) and requires exactly one match per call; nothing is written otherwise. Lives in the test tree so that it is not shipped and Byte Buddy is a `test` dependency; run by `exec-maven-plugin` (`java` goal, `classpathScope` test, phase `package`, declared after `maven-shade-plugin`) on `target/<finalName>-all.jar`.
- `JGitSandboxPatchTest`: both calls gone and the rest of each method kept; other entries copied unchanged; a patched `WorkQueue` creates a worker thread that inherits the context class loader (unpatched: null); patched `CleanupService.register` runs; a second run, or a jar without the class, fails and leaves the jar untouched.
- The type pool resolves referenced types (slf4j) through the class loader of the patch class, because exec-maven-plugin and surefire do not use the system class path.
- `docs/eclipse-jgit/MODIFICATIONS.md` and the README state that the `-all` jar contains modified JGit classes.
- Checked here with a JGit 7.8.1 built from source and Byte Buddy 1.14.13, not with Maven. The Maven wiring (exec-maven-plugin 3.5.0, the shade file name `<finalName>-all.jar`) is untested.

## Decisions (scoping, 2026-12-19)
- Patched artifact: the shaded `-all` jar only. Options: also state the requirement in the README (done as part of the documentation item), or patch the plain jar too (rejected: it does not contain JGit classes).
- Fate of the `jvm` declaration: kept as the interim, dropped with the grants. Option of removing it now rejected, since the grants are still needed until the patch is adopted. Note: the interim grant lists `setContextClassLoader` as well, which `GitTools` does not declare; to align when the stories are written.
- Third call site (`FS.FileStoreAttributes`): not in this cycle, only the two agreed sites.

## Open points
- Confirm the build step against the exact JGit version used (7.8.1) when implementing.
- Whether `FS.FileStoreAttributes` (static initialiser creating pools, saving to `~/.config/jgit`) needs a third call site; to find out by running `GitTools` under the sandbox (later story).
- The tests have not been run in the development sandbox (no Maven access); the denial list comes from user-provided stack traces plus the JGit source.

### Keywords
* JGit
* sandbox
* Byte Buddy
* bytecode patch
* WorkQueue
* shutdown hooks
* setContextClassLoader
* upstream PR
