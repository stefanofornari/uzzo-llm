# Project Name: Uzzo LLM — domain "shell"
**Version:** 0.0.1-SNAPSHOT

## Overall Description
The shell domain provides a generic LangChain4j tool that executes Unix command pipelines using the unix4j library. It is a standalone tool class with `@Tool` annotated methods, designed to be used by any LangChain4j-based application. It has no dependency on uzzo-mcp concepts (sessions, grants, DotEnv, sandbox, temporary directories).

The tool takes a command string (pipe-only syntax) and returns a structured result with stdout, stderr, and exit code. The working directory for each call is the base directory provided at construction time; `cd` is supported within the command but does not persist across calls. Output is truncated at a configurable limit (default 2 KB).

### Engine
Commands are executed via tools4j/unix4j (MIT licence, Maven Central, `org.unix4j:unix4j-command:0.6`). unix4j is a Java library with a fluent API; the tool adds a thin layer that parses the pipe expression into a unix4j chain.

### Commands
`cat`, `cd`, `cut`, `echo`, `find`, `grep`, `head`, `ls`, `mv`, `sed`, `sort`, `tail`, `uniq`, `wc`, `xargs`, with the options unix4j supports, in the usual Unix spelling. An unknown command or an invalid option is reported on stderr with a non-zero exit code; the error lists the available commands. The tool and parameter descriptions given to the LLM list the available commands and the syntax limits, so the model does not assume a full Unix shell (issue #3).

### Expression syntax
A pipe-only string such as `cat a.txt | grep -i foo | sort | uniq`. Arguments may be single or double quoted. There is no other shell syntax in this version: `;`, `&&`, `||`, `>`, `>>`, `<`, `$()` and backticks are reported on stderr with a non-zero exit code.

### Working directory
Each call uses the base directory provided to the tool's constructor. The `cd` command changes the working directory for the duration of that command only; it does not persist across calls.

### Results and failures
Every call returns a structured result containing stdout, stderr, and an exit code: 0 on success, non-zero on failure. Unknown commands, unsupported syntax, invalid options are reported as text on stderr with a non-zero exit code, never as a protocol error.

### Output limit
Output returned to the caller is truncated at a configurable limit (default 2 KB / 2048 bytes, never cutting a UTF-8 character). When the output exceeds the limit, the result indicates truncation and provides the total size. The full output is not saved anywhere (no session temporary directory in this module).

### Read-write
`ShellTools` may run commands that modify files; its `execute` method is declared `@ToolPolicy(READWRITE)` and the resources required by the commands are declared on the class. Every file-modifying command must keep all paths inside the base directory. `mv` moves or renames files and directories, with the usual behaviour: an existing destination file is overwritten, several sources can be moved into an existing directory, a missing destination parent directory is an error (it is not created). It supports the unix4j options `-b`, `-f`, `-n`, `-T`, `-u`, `-v`, `--suffix SUFFIX` and `--targetDirectory DIR` (named operands require `--paths` before the files), `*` and `?` are expanded in the sources, and it cannot be used in a pipeline (it fails as an unknown command there). The `--targetDirectory` value must also stay inside the base directory, and the `--suffix` value must not contain a path separator. `cp`, `rm`, `tee` and redirection stay in scope for later investigation.

### Adding a command
See the class Javadoc of `ShellTools` for the checklist: whitelist, source/processor command builders, resources, docs and tests.

## In-Scope Capabilities
* **Shell tool class**:
  - [ ] A public class `ShellTools` (or `ShellTool`) with `@Tool` annotated method(s)
  - [ ] Constructor takes `baseDir` as `java.nio.file.Path` and optional `outputLimit` (int, default 2048)
  - [ ] Single `@Tool` method `execute(command: String)` returning a result object with `stdout`, `stderr`, `exitCode`
  - [ ] Uses unix4j (`org.unix4j:unix4j-command:0.6`) to execute pipe-only command strings
  - [ ] Supports commands: cat, cd, cut, echo, find, grep, head, ls, mv, sed, sort, tail, uniq, wc, xargs
  - [ ] `execute` is annotated `@ToolPolicy(READWRITE)`; paths of file-modifying commands must stay inside the base directory
  - [ ] Rejects unsupported syntax (`;`, `&&`, `||`, `>`, `>>`, `<`, `$()`, backticks) with error on stderr and non-zero exit code
  - [ ] Output truncated at configured limit; truncation indicated in result with total size
  - [ ] No dependency on uzzo-mcp (no sessions, grants, DotEnv, sandbox, temporary directory)
  - [ ] Unit tests for command execution, syntax rejection, output truncation, working directory handling

* **mv command** (in `ShellTools`):
  - [ ] `mv <sources...> <destination>`: rename, move into a directory, move several sources into a directory, overwrite of an existing destination file
  - [ ] `mv` options (`-b`, `-f`, `-n`, `-T`, `-u`, `-v`, `--suffix`, `--targetDirectory`) and wildcard expansion of sources
  - [ ] Uses the unix4j `mv` command (`unix4j-command` 0.7-SNAPSHOT)
  - [ ] Paths outside the base directory are rejected; missing sources, missing destination parents and invalid options are reported on stderr with a non-zero exit code

## Out-of-Scope / Future Enhancements
* Persistent working directory across calls (`cd` that sticks)
* File mutation commands in `ShellTools` other than `mv`: `cp`, `rm`, `tee`, redirection (`>`, `>>`)
* `mv`: creation of missing destination parent directories, GNU short forms `-t` and `-S`
* Additional shell syntax: `;`, `&&`, `||`, `<`, command substitution, globbing, variables, environment expansion, script files
* Running external processes (`java`, `mvn`, etc.)
* One MCP tool per command, structured (JSON) pipeline input
* Interactive input (stdin), output paging
* Timeout or interruption of running pipelines
* Saving full output to a temporary directory (requires session context)
* Integration with uzzo-mcp's session/grants/sandbox (that belongs in uzzo-mcp, not here)

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j 1.21.0, unix4j-command 0.6 (MIT)
* **Target Systems/Platforms**: Any JVM application using LangChain4j tools
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`

### Keywords
* shell
* unix4j
* langchain4j-tool
* pipe
* output-limit
* command-execution
* mv

## References
- uzzo-mcp tools scope: `../uzzo-mcp/uzz/stories/tools/scope.md` (for original Shell tool design)