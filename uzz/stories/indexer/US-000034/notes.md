## Outcome

The bug below was fixed in Uzzo Indexer; `IndexerTools.fetchSnippet` needed no change and two tests were added (`fetchSnippet_returns_only_the_requested_spec_section`, `fetchSnippet_caps_a_large_spec_section`). Rebuild the local `uzzo-indexer` snapshot before running them.

## Bug to submit to stefanofornari/uzzo-indexer

**Title**: `FetchSnippet` returns the whole file, not the section, for a spec id

**Description**: `SnippetFetcher.fetchById(id)` returns the whole content of the file for a document that stores no `startLine`/`endLine`. The section documents that `RepositoryIndexer.specDocument` writes for Markdown/AsciiDoc files (`type=spec`, id `spec:<path>#<slug>`; for example the articles of a Uzzo knowledge base, or any README) store `path`, `headingPath` and `text`, but no line range, so `FetchSnippet` on the id of a section returns the entire markdown file. This defeats the purpose of the tool (reading only what is needed) and, for large documents, hits the cap and gets truncated before the requested section.

**Steps to reproduce**
1. Index a file `docs/guide.md` containing `# First\n\nfirst text\n\n# Second\n\nsecond text\n`.
2. Search for "Second" and take the id of the hit with heading path `Second`.
3. Call `SnippetFetcher.fetchById(id)`.

**Expected**: the text of the section "Second" only.
**Actual**: the whole file, including "First".

**Suggested fix**: store `startLine` and `endLine` for each `SpecSection` (as for symbols), so that `fetchById` returns the range of the section; or return the stored `text` of the section. Cover it with a test in the snippet tests. Note that short sections are merged into their parent (`MIN_SECTION_LENGTH`), so the range of a section must include the merged children, and the test document needs sections of at least 200 characters.
