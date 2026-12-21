# US-000020 Notes

Names were derived by static analysis of JGit 7.8.1 (tag `v7.8.1.202611041320-r`), tracing the APIs `GitTools` calls. Repositories are opened with `FileRepositoryBuilder.setGitDir().setWorkTree().setFS().setup()` (no `readEnvironment()`), commit identity is an explicit `PersonIdent`, and there is no clone or SSH. The only exception is `init`, which uses `InitCommand` and so reaches `readEnvironment()`.

## Declared at class level

| Kind | Name | Source in JGit |
|---|---|---|
| variable | `GIT_TRACE_PERFORMANCE` | `SystemReader` static initializer (direct `System.getenv`) |
| variable | `GIT_CONFIG_NOSYSTEM` | `SystemReader` system config lookup |
| variable | `XDG_CONFIG_HOME` | `SystemReader` user config location |
| variable | `PATH` | `FS_POSIX`/`FS_Win32` git executable discovery |
| variable | `HOME`, `HOMEDRIVE`, `HOMEPATH`, `HOMESHARE` | `FS_Win32` user home discovery (Windows only) |
| property | `user.home` | `FS.userHome` |
| property | `os.name`, `java.vendor`, `java.version` | `FS`, `FS.FileStoreAttributes` |
| property | `native.encoding` | default charset when running processes |
| property | `REVWALK_USE_PRIORITY_QUEUE` | `RevWalk` |
| property | `org.eclipse.jgit.util.sha1.implementation`, `...sha1.detectCollision` | `SHA1` |
| property | `jgit.fs.debug` | `FS` (only in a failure path) |
| property | `java.library.path`, `jgit.usecygpath` | Cygwin support (Windows only) |
| jvm | `shutdownHooks` | `CleanupService.register` via `ShutdownHook` and `FS.FileStoreAttributes` static initialiser (`Runtime.addShutdownHook`) |

## Declared on `fetch`, `pull`, `push` only

- variable `GIT_HTTP_USER_AGENT`
- properties `http.maxRedirects`, `https.protocols` (HTTP transport)

## Declared on `init` only

- variables `GIT_DIR`, `GIT_COMMON_DIR`, `GIT_OBJECT_DIRECTORY`, `GIT_ALTERNATE_OBJECT_DIRECTORIES`, `GIT_WORK_TREE`, `GIT_INDEX_FILE`, `GIT_CEILING_DIRECTORIES` (`InitCommand` through `readEnvironment()`)

## Declared on `commit` only

- variables `GIT_AUTHOR_NAME`, `GIT_AUTHOR_EMAIL`, `GIT_COMMITTER_NAME`, `GIT_COMMITTER_EMAIL`: found at runtime, JGit reads them (identity fallbacks of `UserConfig`/`PersonIdent`) even if the identity is explicit.

## Analysed and not declared

- `XDG_CACHE_HOME`: unused outside `SystemReader`.
- `GIT_SSH`: SSH is not supported.
- `user.name`, `user.email` fallbacks: not reached, identity is explicit (but see `GIT_AUTHOR_*`, `GIT_COMMITTER_*` on `commit`).
- `GIT_DIR`, `GIT_COMMON_DIR`, `GIT_OBJECT_DIRECTORY`, `GIT_ALTERNATE_OBJECT_DIRECTORIES`, `GIT_WORK_TREE`, `GIT_INDEX_FILE`, `GIT_CEILING_DIRECTORIES`: only read by `readEnvironment()`, which only `init` (`InitCommand`) reaches. They are declared on `init` only (method level): see git/US-000022.
- `jgit.usemsys2bash`, `line.separator` (`ThrowingPrintWriter`, unused), S3 properties.
- Accesses made by JDK classes (`ProxySelector`, `java.util.logging`).

## FileSystemTools, UtilTools

No env or property accesses found in their code: java.nio, commons-lang3 `StringUtils`, lambda-loop, lazyjava, and `java.util.logging` (JDK frame). They declare nothing. The accesses of lazyjava, lambda-loop and `AbstractTool` were not inspected in depth.

## Caveat

The analysis is static; a name missed here would only show up at runtime when the access is denied. Update this list (and `GitToolsResourcesTest`) when JGit is upgraded.
