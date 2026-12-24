## US-000030 notes

- Reuses the indexer's `IndexFileService` with the base directory as the only root; the tool vets the path with `checkPath` first, so escaping paths throw instead of answering `FAILED`.
- Unlike AddSummary, the tool does not commit: the indexer refreshes the searcher itself and the file hash lets the application's next `reindex` pick up whatever was not committed.
- `IGNORED` is exercised with a `.png` file, `FAILED` with a non-UTF-8 `.java` file; what is ignored remains up to the indexer.
