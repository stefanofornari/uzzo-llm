# US-000023 Notes

- `ShellTools` passes `File` operands (absolute, resolved against the current directory) to unix4j `mv`, not string paths, so that wildcards are never expanded; a literal `*.txt` is reported by `mv` as a missing source. Options (arguments starting with `-`) are rejected.
- unix4j `mv` does not create missing destination parents; this is kept (unix `mv` behaviour).
- No `mv` option is exposed (backup, noClobber, update, verbose).

## Declared resources (unix4j fork 0.7-SNAPSHOT sources, `MvCommand`)

| Kind | Name | Why |
|---|---|---|
| variable | `SIMPLE_BACKUP_SUFFIX` | `MvCommand.execute` calls `getBackupSuffix` even without `--backup` |
| property | `line.separator` | `Line.LINE_ENDING` static initializer |
| property | `os.name` | `FileUtil.ROOT` via `OS.current()` static initializer |

`user.dir` is not reached: the working directory is set explicitly on the execution context.
