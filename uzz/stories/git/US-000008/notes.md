# git/US-000008 — implementation notes (covers the whole git domain)

## Decisions
* `SandboxedRepository` is the one place enforcing the safety rules: `filter.*` is hidden from the configuration, hooks are never found, the JGit file system refuses to run shell commands, redirects are off.
* It extends JGit's `internal` `FileRepository`: check it when upgrading JGit.
* Submodules are ignored (status, add check, fetch): otherwise JGit opens their repositories, with their own filters and URLs, outside these rules.
* The repository is opened, and checked, at every call.
* `.git` must be a real directory: linked worktrees and submodule checkouts are not accepted as root.

## Not covered
* `http.sslVerify=false` in the git configuration is still honoured.

## Verification status
* The git tests (54) passed against JGit 7.8.1 built from source, with a reduced stand-in for LangChain4j and `ConversationListener`: Maven Central was not reachable.
* `mvn test` has not been run: stories stay `WIP` until it passes.
