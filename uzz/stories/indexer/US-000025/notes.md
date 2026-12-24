# indexer/US-000025 — implementation notes

## Decisions
* The size cap is `snippetLimit` in characters (default 4000, `DEFAULT_SNIPPET_LIMIT`), set with the 4-argument constructor. The truncation marker `[truncated]` is the one added by Uzzo Indexer's `SnippetFetcher`.
* Spec sections were split out to US-000034: the indexer returns the whole file for a `spec:` id (bug description in that story). Not worked around in the tool.
