## US-000029 notes

- The constructors now take the application's `IndexWriter` too (`basedir, indexer, writer, embeddings[, snippetLimit]`), as anticipated in US-000024.
- The tool calls `writer.commit()` after each summary so it survives a restart (the indexer only writes it in the NRT view); tested by reading the committed directory with a fresh reader.
- "Rejected for methods and constructors" is mapped from the indexer's `IllegalArgumentException`; it is the only reason that exception can occur.
- Null `keywords`/`responsibilities` are treated as empty; they are optional for the model.
