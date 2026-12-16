# git/US-000022 — implementation notes

* The previous GitInit (commit 88f8f1a) was a stub failing with "repository already exists"; worse, the `GitTools` constructor demanded an existing repository, so GitInit could not run on a new directory. The check moved from the constructor to the first use of every other tool.
* Uses JGit's `InitCommand`. It always receives `setDirectory`, `setGitDir` and `setInitialBranch`: `InitCommand` calls `readEnvironment()` first and these setters override `GIT_DIR`, `GIT_WORK_TREE` and `init.defaultBranch`. It reinitialises an existing repository silently, hence the explicit "already exists" check.
* Not covered: `GIT_OBJECT_DIRECTORY` and `GIT_COMMON_DIR` are also read by `readEnvironment()` and `InitCommand` has no setter to override them; if the application process has them set, init creates the objects (or refs) there. They are set by whoever starts the application, not by the assistant. Verified on JGit 7.8.1; `GIT_INDEX_FILE`, `GIT_ALTERNATE_OBJECT_DIRECTORIES` and `GIT_CEILING_DIRECTORIES` have no effect on init.
* The seven variables read by `readEnvironment()` are declared on `init` only (see resources/US-000020).
* JGit 7.8.1 does not copy template directories on init: it only creates `branches/` and an empty `hooks/`.
* Tested with the stand-in setup used for the other git stories (JGit built from source, Maven Central unreachable): `mvn test` still to be run.
