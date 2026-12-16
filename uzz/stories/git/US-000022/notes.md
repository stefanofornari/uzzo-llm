# git/US-000022 — implementation notes

* The previous GitInit (commit 88f8f1a) was a stub failing with "repository already exists"; worse, the `GitTools` constructor demanded an existing repository, so GitInit could not run on a new directory. The check moved from the constructor to the first use of every other tool.
* `SandboxedRepository.Opener.create()` replaces `InitCommand`, which calls `readEnvironment()` (GIT_DIR, GIT_WORK_TREE...) and reads `user.dir` and `init.defaultBranch`. Because of this GitTools does not need to declare more resources in `@ToolResources`.
* JGit 7.8.1 does not copy template directories on init: it only creates `branches/` and an empty `hooks/`.
* Tested with the stand-in setup used for the other git stories (JGit built from source, Maven Central unreachable): `mvn test` still to be run.
