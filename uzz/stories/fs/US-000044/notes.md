# fs/US-000044 — Notes

- The check is a private `check(path)` of `FileSystemTools`, used by all eight tools instead of `AbstractTool.checkPath`; `AbstractTool.checkPath` is unchanged, so `ShellTools`, `GitTools` and the others keep their own check.
- The default function is `path -> path.startsWith(basepath)`, the same rule as `checkPath` (absolute normalized path, base directory as real path).
- `FindFile` did not check its path before; it now does, with the same function. With the default function this is a behaviour change: a search rooted outside the project is refused.
- The check works on the normalized path and does not resolve links: with the default function a link inside the project that points outside is still followed. An application that needs link-safe confinement gives its own function or, like UzzoMCP, relies on its sandbox.
- The refusal message is "the path <path> may not be used", the same for the default and for a given function.

### Keywords
- fs
- path-check
- implementation-notes
