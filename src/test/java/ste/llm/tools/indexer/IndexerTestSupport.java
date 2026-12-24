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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.store.ByteBuffersDirectory;
import org.apache.lucene.store.Directory;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.embedding.EmbeddingGenerator;
import ste.uzzo.kb.indexer.pipeline.RepositoryIndexer;
import ste.uzzo.kb.indexer.similarity.IndexSimilarities;
import ste.uzzo.kb.indexer.spec.SpecSectionSplitter;
import ste.uzzo.kb.indexer.summary.DocumentSummaryWriter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;

/**
 * An in-memory index of a temporary repository, the way an application sets
 * it up, with a stub embedding model so that no network or model is needed.
 */
class IndexerTestSupport implements AutoCloseable {

    private final Path repo;
    private final Directory directory = new ByteBuffersDirectory();
    private final IndexWriter writer;
    private final RepositoryIndexer indexer;

    IndexerTestSupport(final Path repo) throws IOException {
        this.repo = repo;
        final IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        this.writer = new IndexWriter(directory, config);
        this.indexer = new RepositoryIndexer(writer, new SymbolExtractor(), new SpecSectionSplitter());
    }

    RepositoryIndexer indexer() {
        return indexer;
    }

    Directory directory() {
        return directory;
    }

    IndexWriter writer() {
        return writer;
    }

    /** a stub model where anything about "refund" or "money back" points in the same direction */
    EmbeddingGenerator embeddings() {
        return text -> (text.contains("refund") || text.contains("money back"))
                     ? new float[] {1f, 0f}
                     : new float[] {0f, 1f};
    }

    void summarize(final String id, final String summary) throws IOException {
        final IndexSearcher searcher = indexer.acquireSearcher();
        try {
            new DocumentSummaryWriter(writer, searcher, embeddings())
                .addSummary(id, summary, List.of(), List.of());
        } finally {
            indexer.releaseSearcher(searcher);
        }
    }

    void write(final String path, final String content) throws IOException {
        final Path file = repo.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    void reindex() throws IOException {
        indexer.reindex(repo);
    }

    @Override
    public void close() throws IOException {
        indexer.close();
        writer.close();
        directory.close();
    }
}
