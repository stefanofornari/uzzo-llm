# US-000021 Notes

Names were derived by static analysis of **upstream** unix4j (`tools4j/unix4j`), not the `0.7-SNAPSHOT` fork actually used by the project. Re-verify against the fork if its sources change.

`ShellTools.executeCommand` builds a `DefaultExecutionContext` and sets the current directory from the tool's base path, so `user.dir` is not reached.

## Declared at class level

| Kind | Name | Source in unix4j |
|---|---|---|
| property | `line.separator` | `Line.LINE_ENDING` static initializer, always reached |
| property | `os.name` | `FileUtil.ROOT` via `OS.current()`, static initializer |
| property | `user.home` | `cd` without argument via `getUserHome()` |

## Analysed and not declared

- `user.name`: `getUser()` and `PropertyUtil.getUserName`, only reached through `$variable` resolution / property files (not observed).
- `java.io.tmpdir`: `getTempDirectory()`, only through variable resolution.
- Bulk `System.getenv()` and `System.getProperties()`: `DefaultExecutionContext.getEnv()/getSys()` and the variable context, only on variable expansion, which is out of scope.
- `user.dir`: replaced by the explicit working directory.

## Caveat

If variable expansion is ever supported, the bulk accesses must be declared or an explicit execution context provided.
