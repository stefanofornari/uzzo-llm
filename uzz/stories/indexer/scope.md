# Project Name: Uzzo LLM — domain "indexer"
**Version:** 0.0.1-SNAPSHOT

## Overall Description
The indexer domain provides LangChain4j tools that let an AI Assistant navigate a repository (search it, look at the shape of a file, fetch source, follow calls, record what it has understood) without reading every file into its context.

The tools are a thin layer over the [Uzzo Indexer](https://github.com/stefanofornari/uzzo-indexer) library. Indexing, ranking, parsing, storage and file watching belong to that project and are not scoped here: see its [scope](https://github.com/stefanofornari/uzzo-indexer/blob/main/uzz/stories/scope.md) and stories for the details.

The tools were first implemented in Uzzo Indexer (package `ste.uzzo.kb.tools`, last present in commit `507e317`), which is the reference for their behaviour.

### Tool class
An `IndexerTools` class in `ste.llm.tools.indexer` exposes one `@Tool` method per operation, each with its own `@ToolPolicy`, in the style of `GitTools`. The application supplies the indexer objects and the repository base directory (`java.nio.file.Path`). The application owns the index: opening, first indexing, watching and closing it.

Every call sees the latest state of the index, including changes made by AddSummary, IndexFile and the application's own re-indexing.

### Operations
| Tool | Policy | Behaviour |
|------|--------|-----------|
| Search | READONLY | `query`, `maxResults`: ranked hits (id, fileId, path, fully qualified name, heading path, score); the description explains the `sym:`, `kb:` and `file:` ids over code and knowledge base (md) documents, by keyword and by meaning; never the content |
| FetchSnippet | READONLY | `id`: exact source text of a portion of a file (a symbol, or a kb section without its subsections), capped in size; `file:<path>` (or `kb:<path>` without section) returns the first part of the file up to the cap; a truncated result is marked as such |
| Outline | READONLY | `path`: for a code file, id, kind, signature and first javadoc line of each symbol; for an md file, the whole file entry then each heading section with id, heading path, first line of text and line range; for any other file, its `file:<path>` entry only; in source order, no content |
| Neighbors | READONLY | `id` of a method, `direction` `callees` or `callers`: callees are returned as the names of the called methods, callers as document ids; calls are resolved within the same file only |
| RepoMap | READONLY | `directory` (empty or `.` for all): file tree with the summary line of each file; files without a summary are marked unsummarized, never given an invented one |
| AddSummary | READWRITE | `id`, `summary`, `keywords`, `responsibilities`: records them on a document for later searches and sessions; rejected for methods and constructors |
| IndexFile | READWRITE | `path`: makes one added, edited or deleted file searchable before returning; answers `INDEXED`, `UNCHANGED`, `REMOVED`, `IGNORED` or `FAILED: reason` |

### Results and failures
As for the other tools: an unknown id, a wrong `direction` or a rejected summary throws `ToolExecutionException` with a readable message, and an empty result is reported with a message, never as an empty value (langchain4j issue 4300). IndexFile reports a problem with the file as `FAILED: reason`.

### Documentation
Like other tools, IndexerTools are documented in the project README, and covers in particular how to glue the indexer object (which is not provided by  `IndexerTools`) with the `IndexerTools` instance

## In-Scope Capabilities
* **IndexerTools class**:
  - [ ] Public class `IndexerTools` extending `AbstractTool`, built on `ste.ai:uzzo-indexer`
  - [ ] Constructor takes the base directory as `java.nio.file.Path` and the indexer objects supplied by the application
  - [ ] Paths outside the base directory are rejected
  - [ ] Every call sees the latest state of the index
* **Read**:
  - [ ] Search, FetchSnippet, Outline, Neighbors, RepoMap
* **Write**:
  - [ ] AddSummary, IndexFile
* **Quality**:
  - [ ] `@ToolResources` declarations for the tools and the libraries they use, found by analysis and tests (see `resources/scope.md`)
  - [ ] Unit tests against a temporary repository and index, with no network access
  - [ ] The shaded `-all` jar still works with the indexer libraries (Lucene loads its codecs through `META-INF/services` files, which must be merged)
  - [ ] Project readme update

## Out-of-Scope / Future Enhancements
* Anything inside the index: classification, parsing, analyzers, ranking, embeddings, persistence, file watching (Uzzo Indexer)
* Automatic summarization
* More than one repository root per `IndexerTools` instance
* Call resolution across files; spec-to-code tracing

## Technical Context & Infrastructure
* **Development Toolchain**: Java 21 (LTS), Maven, LangChain4j 1.21.0, `ste.ai:uzzo-indexer` 0.0.0-SNAPSHOT (which brings Lucene, JavaParser and an in-process embedding model; it is built against LangChain4j 1.20.2, so the versions must be aligned)
* **Target Systems/Platforms**: Any JVM application using LangChain4j tools
* **Project Reference Docs**:
  - Coding Standard: `uzz/project/coding_standard.md`
  - Development Framework: `uzz/project/development_framework.md`
  - Uzzo Indexer: https://github.com/stefanofornari/uzzo-indexer

### Keywords
* indexer
* uzzo-indexer
* langchain4j-tool
* code-search
* repository-navigation
* tool-policy
