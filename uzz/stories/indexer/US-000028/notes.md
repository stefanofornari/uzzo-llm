## US-000028 notes

- Result is a nested JSON object: directories `{name, type:"directory", children}`, files `{name, type:"file", summarized, summary?}`; `summary` is omitted for unsummarized files. The root has an empty name.
- File summaries are attached to `file:<path>` documents, so summaries added to symbols or spec sections do not show in the map.
- The indexer filters by path prefix, so a directory that is actually a file path yields the "No indexed file" message.
