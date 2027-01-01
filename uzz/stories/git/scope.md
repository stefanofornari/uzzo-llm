# Project Name: Uzzo LLM — domain "git"
**Version:** 0.0.1-SNAPSHOT

## Overall Description
The git domain provides LangChain4j tools for git, implemented in pure Java with Eclipse JGit (no external `git` process is needed to run operations). A `GitTools` class exposes one `@Tool` method per operation, each with its own `@ToolPolicy`, following the style of `FileSystemTools`.

### Repository
The base directory given to the constructor is the repository root and must be an existing directory. Every tool except GitInit fails, with a readable error, if it is not the root of a non-bare git repository. Parent directories are never searched. `clone` is not provided: the application prepares the repository, or the assistant creates an empty one with GitInit.

### Operations
| Tool | Policy | Behaviour |
|------|--------|-----------|
| GitInit | READWRITE | create an empty repository in the base directory; initial branch given or `main`; fails if one already exists |
| GitStatus | READONLY | current branch, staged, unstaged, untracked and conflicting files |
| GitDiff | READONLY | unstaged or staged changes, optionally limited to a path |
| GitLog | READONLY | latest commits (default 20), optionally limited to a path |
| GitShow | READONLY | metadata and diff of one commit |
| GitBranchList | READONLY | local and remote-tracking branches |
| GitAdd | READWRITE | stage the given paths, deletions included |
| GitCommit | READWRITE | commit the staged changes with a message |
| GitBranchCreate | READWRITE | create a local branch |
| GitCheckout | READWRITE | switch branch; `force` flag, default false |
| GitFetch | READWRITE | fetch from a configured remote (default `origin`) |
| GitPull | READWRITE | fast-forward only |
| GitPush | READWRITE | push a branch to a configured remote; `force` flag, default false |

### Force
`force` is allowed on checkout and push and is off unless the assistant asks for it. A forced checkout discards local changes; a forced push overwrites remote history. Both are READWRITE, so human-in-the-middle approval is the safeguard.

### Authentication
HTTPS only. The application passes a username and token to `GitTools`; they are never tool parameters and never appear in results, progress messages or logs. Without credentials, remote operations are anonymous.

### Allowed repository URL
The application states the one repository URL the tools may talk to; it is never a tool parameter. This protects against a rewritten remote in `.git/config` (for instance through `FileSystemTools`).
* GitFetch, GitPull and GitPush run only if the URL actually used (including `pushurl` and `insteadOf` rewrites) is the allowed URL, otherwise they fail before connecting. This applies to forced pushes too. A remote with several URLs fails if any of those used differs.
* URLs match on HTTPS scheme, host, port and path; a trailing `/` or `.git` is ignored.
* Redirects are not followed.
* TLS certificates are always verified, whatever the git configuration says (`http.sslVerify`).
* With no allowed URL configured, remote operations are refused.

### No filters, no hooks
The git tools never run external filters (`clean`, `smudge`, `process`) or repository hooks, wherever they are configured. Otherwise anyone able to write `.git/config` or `.git/hooks` could run commands through the tools, read-only ones included. Files are handled with their content as is, so repositories relying on filters or hooks behave differently from command-line git.

### Results and failures
Results are text. Failures throw `ToolExecutionException` with a readable message. Empty results are reported with a message, never as an empty string (langchain4j issue 4300). Output is truncated at a configurable limit (default 2048 bytes, never cutting a UTF-8 character) and says so, with the total size.

### Sandbox friendliness
JGit does JVM-wide things (shutdown hook, thread-pool and context class loader changes in static initialisers) that the uzzo-mcp sandbox denies. Interim: `jvm` grants in the tool grants file. The common `ForkJoinPool` worker that JGit starts through `CompletableFuture.supplyAsync` (`FS.FileStoreAttributes`) needs `enableContextClassLoaderOverride` and `setContextClassLoader`; these are not patched, `GitTools` declares them and the host grants them explicitly. Decision: patch two JGit call sites (`WorkQueue` thread factory, `CleanupService.register`) with Byte Buddy at build time, in the shaded `-all` jar only; the plain jar and the unpatched `org.eclipse.jgit` dependency are not patched. Problem, evidence, options and plan are in `jgit-sandbox-friendliness.md`. A third call site (`FS.FileStoreAttributes`) and the upstream pull requests are out of this cycle. The `shutdownHooks` `jvm` declaration on `GitTools` stays as the interim and is removed once the patch is adopted and the grants are dropped.

### Commit identity
Author and committer come from the git configuration; the commit fails if none is configured. Commits are not signed.

## In-Scope Capabilities
* **GitTools class**:
  - [ ] Public class `GitTools` extending `AbstractTool`, built on `org.eclipse.jgit:org.eclipse.jgit`
  - [ ] Constructor takes `baseDir` as `java.nio.file.Path`, optional allowed repository URL, optional HTTPS credentials and optional output limit
  - [ ] Paths outside the base directory are rejected
  - [ ] Progress messages notified to listeners
  - [ ] Output truncation as described above
  - [ ] External filters and repository hooks are never run
* **Local read**:
  - [ ] GitStatus, GitDiff, GitLog, GitShow, GitBranchList
* **Local write**:
  - [ ] GitInit (initial branch `main` by default; `GIT_DIR`, `GIT_WORK_TREE` and the user configuration never drive it; `GIT_OBJECT_DIRECTORY` and `GIT_COMMON_DIR` still apply when set in the application environment, a known gap, see `US-000022/notes.md`)
  - [ ] GitAdd, GitCommit, GitBranchCreate, GitCheckout (with `force`)
* **Remote**:
  - [ ] GitFetch, GitPull (fast-forward only), GitPush (with `force`)
  - [ ] HTTPS token authentication
  - [ ] Remote operations restricted to the allowed repository URL, as described above
  - [ ] TLS certificates always verified
* **Sandbox friendliness**:
  - [ ] Build step patching, with Byte Buddy, `WorkQueue` (no `setContextClassLoader(null)` in the thread factory) and `CleanupService.register` (no JVM shutdown hook) in the shaded `-all` jar
  - [ ] The build fails if the expected pattern is not found exactly once, so a JGit upgrade cannot skip the patch silently
  - [ ] Tests: the patched classes no longer contain the two calls; `GitTools` still works on them
  - [ ] Documentation that the `-all` jar contains modified JGit classes, notices kept in `docs/eclipse-jgit/`
* **Quality and licensing**:
  - [ ] Unit tests against temporary repositories, with no network access
  - [x] JGit license and notice in `docs/eclipse-jgit/`

## Out-of-Scope / Future Enhancements
* `clone`
* SSH remotes (needs `org.eclipse.jgit.ssh.apache` and key handling)
* Merge, including a merging pull; rebase; cherry-pick; conflict resolution
* Reset, revert, unstage, restoring single files
* Branch deletion and rename, tags, stash
* Adding or changing remotes and git configuration
* Commit and tag signing
* Running external filters or hooks, even as an option
* Patching the plain jar or the `org.eclipse.jgit` dependency; patching `FS.FileStoreAttributes` or other JGit sites not proven needed (a later story, found by running `GitTools` under the sandbox)
* The upstream JGit pull requests (submitted by the user) and removing the patch when they are released
* Submodules, worktrees, LFS, blame

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j 1.21.0, Eclipse JGit 7.8.1.202611041320-r (EDL 1.0 / BSD-3-Clause)
* **Target Systems/Platforms**: Any JVM application using LangChain4j tools
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* git
* jgit
* langchain4j-tool
* version-control
* https-token
* tool-policy
