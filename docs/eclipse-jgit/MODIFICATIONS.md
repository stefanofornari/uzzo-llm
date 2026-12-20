# Modifications to Eclipse JGit

The shaded jar `uzzo-llm-<version>-all.jar` contains Eclipse JGit (EDL 1.0, BSD-3-Clause; see `LICENSE` and `NOTICE.md` in this folder), **with two classes modified** at build time by `ste.llm.tools.jgit.JGitSandboxPatch`, so that it runs under a SecurityManager based sandbox:

| Class | Change |
|-------|--------|
| `org.eclipse.jgit.lib.internal.WorkQueue$1` | the call `Thread.setContextClassLoader(null)` in `newThread` is removed |
| `org.eclipse.jgit.internal.util.CleanupService` | the call `Runtime.addShutdownHook(Thread)` in `register` is removed |

No source of JGit is copied or changed in this repository; the change is made to the compiled classes of the shaded jar. The plain `uzzo-llm-<version>.jar` does not contain JGit and is not modified. Reasons and alternatives: `uzz/stories/git/jgit-sandbox-friendliness.md`.
