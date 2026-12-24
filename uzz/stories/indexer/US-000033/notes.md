# US-000033 Notes

- The README example is exercised by `ShadedJarCheck` (run by `ShadedJarIT`), which follows the same wiring: `IndexDirectories.open` on-disk index inside the repository, `RepositoryIndexer`, first `reindex`, `IndexerTools` with the real `LangChain4jEmbeddingGenerator`, then `Search`. The optional `RepositoryWatcher` part is documented but not run.
- The README lists the known limits that matter to a user, including the FetchSnippet restriction to code (US-000034), instead of repeating the indexer's own limitations, which are linked.
- The required-resources paragraph points to the annotation rather than copying the 18 names, to avoid two lists to keep in sync.
