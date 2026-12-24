# indexer/US-000024 — implementation notes

## Decisions
* The application supplies the `RepositoryIndexer` (not a searcher): every call acquires a fresh searcher from it and releases it, which is what makes each call see the latest index. `HybridSearcher` and the other readers of Uzzo Indexer take a fixed `IndexSearcher`, so they are built per call.
* The constructor is `IndexerTools(Path, RepositoryIndexer, EmbeddingGenerator)`. The `IndexWriter` needed by AddSummary (US-000029) will be added to it then.
* Hits are returned as a JSON array (`id`, `path`, `fqn`, `headingPath`, `score`; absent values are `null`), so the result is a `String` like the other tools and an empty result can be a message.
* No `@ToolResources` yet: that is US-000031.

## Verification
* `uzzo-indexer` is not published: it was built from `stefanofornari/uzzo-indexer` (main, `507e317`) and installed in the local Maven repository (`mvnd install -DskipTests`). LangChain4j stays at 1.21.0.
* Tests use an in-memory Lucene directory and a stub embedding model (`IndexerTestSupport`).
