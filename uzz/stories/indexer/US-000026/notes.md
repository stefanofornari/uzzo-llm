## US-000026 notes

- The index stores paths relative to the repository root, so `outline` normalizes the argument (`fullPath` + `relativize`) before querying; absolute paths inside the base directory work too.
- Result is a JSON array of `{id, kind, signature, firstJavadocLine}`; the empty-result message is "No symbol found in '<path>'…", which covers both non-indexed files and files without symbols (the indexer does not distinguish them).
