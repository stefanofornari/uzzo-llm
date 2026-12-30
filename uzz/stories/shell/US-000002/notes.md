# shell/US-000002 — Notes

## Technical plan
- `ShellTools.execute` already chains commands by splitting on `|`; the split was a
  plain `String.split("\\|")`, so a `|` inside quotes (e.g. `grep 'a|b'`) broke the
  command. Replace it with a quote-aware split that only cuts on unquoted `|`.
- The tool description advertises pipes and the available commands (issue #3); this
  story makes that promise tested.
- Tests: one per acceptance scenario in `ShellToolsTest`.

## Decisions
- The unsupported-syntax check still runs on the raw command, so `;`, `>` etc. are
  rejected even inside quotes. Making that check quote-aware is out of this story.
- unix4j `grep` treats its pattern as a regular expression, so `grep 'a|b'` is an
  alternation, not the literal `a|b`; the quoted-pipe scenario uses `grep -F` to test
  the split itself.

### Keywords
- shell
- pipe
- notes
