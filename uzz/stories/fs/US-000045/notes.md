# fs/US-000045 — Notes

- One `@Tool` method `readFile(path, unit, from, to)` (LangChain4j tools cannot be overloaded by name); the range parameters are `@P(required = false)` and boxed (`String`, `Integer`) so they can be left out. A plain `readFile(String)` without `@Tool` is kept for Java callers and reads the whole file.
- Lines end at `\n`, so `\r\n` is kept as it is in the file; a lone `\r` does not end a line. Lines are read with a buffered reader up to `to`, never the whole file.
- Bytes are read from a `SeekableByteChannel` at offset `from - 1` into a buffer of the range size and decoded with `Charset.defaultCharset()`, the charset of the whole-file read; a character cut by the range becomes a replacement character. A range is held in one buffer, so a byte range larger than 2 GB is not supported.
- A `from` past the end is a `ToolExecutionException` with the size of the file in lines or bytes, so the model learns the valid range from the error. This also avoids an empty result (LangChain4j issue 4300). An empty file has 0 lines and 0 bytes, so any range on it is this error.
- Line count: lines are counted while reading; a last line without a terminator counts as one.
- Invalid arguments are `ToolExecutionException`s naming the parameter, like the other failures of the tool.

### Keywords
- fs
- read-file
- partial-read
- implementation-notes
