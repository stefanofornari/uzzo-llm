/*
 * Copyright 2026 the original author or authors from the Uzzo LLM project
 * (https://github.com/stefanofornari/uzzo-llm).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package ste.llm.tools.indexer;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.exception.ToolExecutionException;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.NoSuchElementException;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.apache.lucene.search.TopDocs;
import org.json.JSONArray;
import org.json.JSONObject;
import ste.lazyjava.safe.Safe;
import ste.llm.tools.AbstractTool;
import ste.llm.tools.ResourceType;
import ste.llm.tools.ToolPolicy;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.embedding.EmbeddingGenerator;
import ste.uzzo.kb.indexer.neighbors.Direction;
import ste.uzzo.kb.indexer.neighbors.NeighborFinder;
import ste.uzzo.kb.indexer.outline.FileOutliner;
import ste.uzzo.kb.indexer.outline.OutlineEntry;
import ste.uzzo.kb.indexer.pipeline.IndexFileResult;
import ste.uzzo.kb.indexer.pipeline.IndexFileService;
import ste.uzzo.kb.indexer.pipeline.RepositoryIndexer;
import ste.uzzo.kb.indexer.repomap.RepoMapBuilder;
import ste.uzzo.kb.indexer.repomap.TreeNode;
import ste.uzzo.kb.indexer.search.HybridSearcher;
import ste.uzzo.kb.indexer.search.SearchHit;
import ste.uzzo.kb.indexer.summary.DocumentSummaryWriter;
import ste.uzzo.kb.indexer.snippet.SnippetFetcher;
import static ste.llm.tools.ToolPolicy.Policy.READONLY;
import static ste.llm.tools.ToolPolicy.Policy.READWRITE;

/**
 * Tools to navigate a repository through its index, built on
 * <a href="https://github.com/stefanofornari/uzzo-indexer">Uzzo Indexer</a>.
 * <p>
 * The application owns the index: it opens it, indexes the repository, watches
 * it for changes and closes it. These tools only read the state of the index
 * at the time of each call, so changes made by the application in the meantime
 * are always seen.
 */
@ToolResources({
    // read by Lucene (Constants, BitUtil, StringHelper, ConcurrentMergeScheduler, the vectorization provider)
    @ToolResource(type = ResourceType.PROPERTIES, names = {
        "java.vendor", "java.vm.info", "java.vm.name", "java.vm.vendor",
        "os.arch", "os.name", "os.version", "sun.arch.data.model",
        "lucene.cms.override_core_count", "lucene.useScalarFMA", "lucene.useVectorFMA",
        "org.apache.lucene.codecs.lucene90.compressing.Lucene90CompressingStoredFieldsWriter.enableBulkMerge",
        "org.apache.lucene.store.defaultReadAdvice",
        "org.apache.lucene.vectorization.upperJavaFeatureVersion",
        "tests.seed", "tests.forceintegervectors", "tests.vectorsize",
        // read by JavaParser (LineSeparator)
        "line.separator"
    })
})
public class IndexerTools extends AbstractTool implements Safe {

    /** default maximum size of a snippet, in characters */
    public static final int DEFAULT_SNIPPET_LIMIT = 4000;

    private final RepositoryIndexer indexer;
    private final IndexWriter writer;
    private final EmbeddingGenerator embeddings;
    private final int snippetLimit;

    /**
     * @param basedir the root of the repository
     * @param indexer the indexer of the repository, owned by the application
     * @param writer the writer of the index, owned by the application
     * @param embeddings the model that turns a query into a vector
     *
     * @throws IOException if the directory can not be accessed
     */
    public IndexerTools(
        final Path basedir, final RepositoryIndexer indexer, final IndexWriter writer,
        final EmbeddingGenerator embeddings
    ) throws IOException {
        this(basedir, indexer, writer, embeddings, DEFAULT_SNIPPET_LIMIT);
    }

    /**
     * @param basedir the root of the repository
     * @param indexer the indexer of the repository, owned by the application
     * @param writer the writer of the index, owned by the application
     * @param embeddings the model that turns a query into a vector
     * @param snippetLimit the maximum size of the text returned by FetchSnippet, in characters
     *
     * @throws IOException if the directory can not be accessed
     */
    public IndexerTools(
        final Path basedir, final RepositoryIndexer indexer, final IndexWriter writer,
        final EmbeddingGenerator embeddings, final int snippetLimit
    ) throws IOException {
        super(basedir);
        requireNonNull(indexer, "indexer");
        requireNonNull(writer, "writer");
        requireNonNull(embeddings, "embeddings");
        if (snippetLimit <= 0) {
            throw new IllegalArgumentException("snippetLimit must be greater than 0");
        }
        this.indexer = indexer;
        this.writer = writer;
        this.embeddings = embeddings;
        this.snippetLimit = snippetLimit;
    }

    /**
     * Returns the exact source text of a document, capped in size.
     *
     * @param id the id of a document, as returned by Search
     *
     * @return the source text; a truncated text ends with a truncation marker
     */
    @Tool(name = "FetchSnippet", value = {
        "Fetches the exact source text of a portion of a file, given its id as returned by Search, Outline or Neighbors:",
        "a symbol (sym:<path>#<symbol>) or a knowledge base section (kb:<path>#<heading/subheading>);",
        "a section id returns the text of that section only, not its subsections.",
        "For a file with no portions, or to see a file from its start, use file:<path> (also kb:<path> without #section):",
        "it returns the first part of the file, up to the size cap.",
        "The text is capped in size: a truncated text ends with '[truncated]'."
    })
    @ToolPolicy(READONLY)
    public String fetchSnippet(@P("the id of the document") final String id) {
        if (id == null || id.isBlank()) {
            throw new ToolExecutionException("id can not be null or blank");
        }
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                return new SnippetFetcher(searcher, basepath, snippetLimit).fetchById(id).text();
            } finally {
                indexer.releaseSearcher(searcher);
            }
        } catch (NoSuchElementException x) {
            throw new ToolExecutionException("no document with id " + id);
        } catch (IOException x) {
            throw new ToolExecutionException("can not read the source of " + id + ": " + x.getMessage());
        }
    }

    /**
     * Searches code and knowledge base documents by keyword and by meaning.
     *
     * @param query the words or the description of what to look for
     * @param maxResults the maximum number of hits
     *
     * @return the ranked hits as a JSON array, never with their content
     */
    @Tool(name = "Search", value = {
        "Searches the indexed code and knowledge base (md) documents of the repository, by keyword and by meaning.",
        "Returns the ranked hits (id, fileId, path, fqn, headingPath, score) without their content.",
        "id is the matching portion of a file: sym:<path>#<symbol> for code, kb:<path>#<heading/subheading> for a",
        "section of an md file; fileId is file:<path>, the whole file of the hit.",
        "Use FetchSnippet with id to read the portion, or with fileId to read the first part of the file, up to the size cap;",
        "use Outline with path to list the symbols or sections of the file."
    })
    @ToolPolicy(READONLY)
    public String search(
        @P("the words, or a description, of what to look for") final String query,
        @P("the maximum number of hits to return") final int maxResults
    ) {
        if (query == null || query.isBlank()) {
            throw new ToolExecutionException("query can not be null or blank");
        }
        if (maxResults <= 0) {
            throw new ToolExecutionException("maxResults must be greater than 0");
        }

        final List<SearchHit> hits;
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                hits = new HybridSearcher(searcher, IndexAnalyzers.perField(), embeddings)
                    .search(query, maxResults);
            } finally {
                indexer.releaseSearcher(searcher);
            }
        } catch (IOException x) {
            throw new ToolExecutionException("search failed: " + x.getMessage());
        }

        if (hits.isEmpty()) {
            return "No document found for '" + query + "'";
        }

        final JSONArray result = new JSONArray();
        for (final SearchHit hit: hits) {
            result.put(new JSONObject()
                .put("id", hit.id())
                .put("fileId", hit.path() == null ? JSONObject.NULL : "file:" + hit.path())
                .put("path", orNull(hit.path()))
                .put("fqn", orNull(hit.fqn()))
                .put("headingPath", orNull(hit.headingPath()))
                .put("score", hit.score())
            );
        }
        return result.toString();
    }

    /**
     * Lists the shape of a file: the symbols of a code file, or the whole-file
     * entry followed by the sections of a markdown file. The extensions in the
     * description must match {@link ste.uzzo.kb.indexer.FileClassifier}.
     *
     * @param path the path of the file, relative to the base directory
     *
     * @return the entries in source order as a JSON array, never with their content
     */
    @Tool(name = "Outline", value = {
        "Returns the shape of a file, in source order and without content:",
        "- code files (java, kt, scala, groovy, py, js, ts, go, rb, c, cpp, h, cs): id, kind, signature",
        "and first javadoc line of each symbol;",
        "- md files: the whole file (kind 'file'), then id, kind 'section', heading path (signature),",
        "first line of text (firstJavadocLine) and line range (startLine, endLine) of each heading section;",
        "- any other file: only its 'file:<path>' entry, which fetches the whole file.",
        "Use the ids with FetchSnippet."
    })
    @ToolPolicy(READONLY)
    public String outline(@P("the path of the file, relative to the base directory") final String path) {
        if (path == null || path.isBlank()) {
            throw new ToolExecutionException("path can not be null or blank");
        }
        checkPath(path);
        final String relative = basepath.relativize(fullPath(path)).toString();

        final List<OutlineEntry> entries;
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                entries = new FileOutliner(searcher).outline(relative);
            } finally {
                indexer.releaseSearcher(searcher);
            }
        } catch (IOException x) {
            throw new ToolExecutionException("outline failed: " + x.getMessage());
        }

        if (entries.isEmpty()) {
            return "Nothing to outline in '" + relative + "': the file is not indexed";
        }

        final JSONArray result = new JSONArray();
        for (final OutlineEntry entry: entries) {
            result.put(new JSONObject()
                .put("id", entry.id())
                .put("kind", entry.kind())
                .put("signature", entry.signature())
                .put("firstJavadocLine", entry.firstJavadocLine())
            );
            if (entry.startLine() > 0) {
                result.getJSONObject(result.length() - 1)
                    .put("startLine", entry.startLine())
                    .put("endLine", entry.endLine());
            }
        }
        return result.toString();
    }

    /**
     * Follows the calls of a method, in either direction.
     *
     * @param id the id of a method, as returned by Search or Outline
     * @param direction "callees" or "callers"
     *
     * @return the names of the called methods, or the ids of the calling methods
     */
    @Tool(name = "Neighbors", value = {
        "Follows the calls of a method. With direction 'callees' returns the names of the methods it calls;",
        "with 'callers' returns the ids of the methods that call it (usable with FetchSnippet and Outline).",
        "Calls are resolved within the same file only."
    })
    @ToolPolicy(READONLY)
    public String neighbors(
        @P("the id of a method") final String id,
        @P("'callees' or 'callers'") final String direction
    ) {
        if (id == null || id.isBlank()) {
            throw new ToolExecutionException("id can not be null or blank");
        }
        final Direction dir;
        if ("callees".equals(direction)) {
            dir = Direction.CALLEES;
        } else if ("callers".equals(direction)) {
            dir = Direction.CALLERS;
        } else {
            throw new ToolExecutionException("direction must be 'callees' or 'callers'");
        }

        final List<String> found;
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                checkIsMethod(searcher, id);
                found = new NeighborFinder(searcher).neighbors(id, dir);
            } finally {
                indexer.releaseSearcher(searcher);
            }
        } catch (NoSuchElementException x) {
            throw new ToolExecutionException("no document with id " + id);
        } catch (IOException x) {
            throw new ToolExecutionException("neighbors failed: " + x.getMessage());
        }

        if (found.isEmpty()) {
            return "No " + direction + " found for " + id;
        }
        return new JSONArray(found).toString();
    }

    private static void checkIsMethod(final IndexSearcher searcher, final String id) throws IOException {
        final TopDocs top = searcher.search(new TermQuery(new Term("id", id)), 1);
        if (top.scoreDocs.length == 0) {
            throw new NoSuchElementException(id);
        }
        final String kind = searcher.storedFields().document(top.scoreDocs[0].doc).get("kind");
        if (!"method".equals(kind) && !"constructor".equals(kind)) {
            throw new ToolExecutionException(id + " is not a method");
        }
    }

    /**
     * Shows the file tree of the repository with a summary line for each file.
     *
     * @param directory the directory to map, relative to the base directory; empty or "." for all
     *
     * @return the tree as a JSON object
     */
    @Tool(name = "RepoMap", value = {
        "Shows the file tree of the repository, or of one directory, with the summary of each file.",
        "A file without a summary is marked 'summarized: false'; use AddSummary to record one."
    })
    @ToolPolicy(READONLY)
    public String repoMap(
        @P("the directory to map, relative to the base directory; empty or '.' for the whole repository")
        final String directory
    ) {
        String relative = "";
        if (directory != null && !directory.isBlank()) {
            checkPath(directory);
            relative = basepath.relativize(fullPath(directory)).toString();
        }

        final TreeNode root;
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                root = new RepoMapBuilder(searcher).build(relative);
            } finally {
                indexer.releaseSearcher(searcher);
            }
        } catch (IOException x) {
            throw new ToolExecutionException("repo map failed: " + x.getMessage());
        }

        if (root.children().isEmpty()) {
            return "No indexed file in '" + (relative.isEmpty() ? "." : relative) + "'";
        }
        return toJSON(root).toString();
    }

    private static JSONObject toJSON(final TreeNode node) {
        final JSONObject json = new JSONObject().put("name", node.name());
        if (node.isFile()) {
            json.put("type", "file").put("summarized", node.summarized());
            if (node.summarized()) {
                json.put("summary", node.summaryLine());
            }
        } else {
            final JSONArray children = new JSONArray();
            for (final TreeNode child: node.children()) {
                children.put(toJSON(child));
            }
            json.put("type", "directory").put("children", children);
        }
        return json;
    }

    /**
     * Records a summary, keywords and responsibilities on a document.
     *
     * @param id the id of a document, as returned by Search or RepoMap's files (file:&lt;path&gt;)
     * @param summary what the document is about
     * @param keywords words to find the document by, may be null
     * @param responsibilities what the document is responsible for, may be null
     *
     * @return a confirmation
     */
    @Tool(name = "AddSummary", value = {
        "Records a summary, keywords and responsibilities on a file, class or kb section,",
        "so that Search finds it by them and RepoMap shows the summary. Not allowed on methods or constructors."
    })
    @ToolPolicy(READWRITE)
    public String addSummary(
        @P("the id of the document") final String id,
        @P("what the document is about") final String summary,
        @P("words to find the document by") final List<String> keywords,
        @P("what the document is responsible for") final List<String> responsibilities
    ) {
        if (id == null || id.isBlank()) {
            throw new ToolExecutionException("id can not be null or blank");
        }
        if (summary == null || summary.isBlank()) {
            throw new ToolExecutionException("summary can not be null or blank");
        }
        try {
            final IndexSearcher searcher = indexer.acquireSearcher();
            try {
                new DocumentSummaryWriter(writer, searcher, embeddings).addSummary(
                    id, summary,
                    (keywords == null) ? List.of() : keywords,
                    (responsibilities == null) ? List.of() : responsibilities
                );
            } finally {
                indexer.releaseSearcher(searcher);
            }
            writer.commit();
        } catch (NoSuchElementException x) {
            throw new ToolExecutionException("no document with id " + id);
        } catch (IllegalArgumentException x) {
            throw new ToolExecutionException("can not add a summary to " + id + ": it is a method or a constructor");
        } catch (IOException x) {
            throw new ToolExecutionException("can not record the summary of " + id + ": " + x.getMessage());
        }
        return "Summary recorded on " + id;
    }

    /**
     * Brings the index in line with one added, edited or deleted file.
     *
     * @param path the path of the file, relative to the base directory
     *
     * @return INDEXED, UNCHANGED, REMOVED, IGNORED or "FAILED: reason"
     */
    @Tool(name = "IndexFile", value = {
        "Indexes one file that was added, edited or deleted, so that the other tools see it straight away.",
        "Answers INDEXED, UNCHANGED, REMOVED, IGNORED or 'FAILED: reason'."
    })
    @ToolPolicy(READWRITE)
    public String indexFile(@P("the path of the file, relative to the base directory") final String path) {
        if (path == null || path.isBlank()) {
            throw new ToolExecutionException("path can not be null or blank");
        }
        checkPath(path);
        final IndexFileResult result;
        try {
            result = new IndexFileService(indexer, List.of(basepath)).indexFile(fullPath(path).toString());
        } catch (IOException x) {
            return "FAILED: " + x.getMessage();
        }
        return (result.status() == IndexFileResult.Status.FAILED)
             ? "FAILED: " + result.reason()
             : result.status().name();
    }

    private static Object orNull(final String value) {
        return (value == null) ? JSONObject.NULL : value;
    }
}
