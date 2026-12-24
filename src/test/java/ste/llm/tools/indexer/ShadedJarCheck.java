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

import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.lucene.index.IndexWriter;
import org.apache.lucene.index.IndexWriterConfig;
import ste.llm.tools.fs.FileSystemTools;
import ste.llm.tools.jgit.GitTools;
import ste.llm.tools.unix4j.ShellTools;
import ste.uzzo.kb.indexer.analysis.IndexAnalyzers;
import ste.uzzo.kb.indexer.embedding.LangChain4jEmbeddingGenerator;
import ste.uzzo.kb.indexer.pipeline.IndexDirectories;
import ste.uzzo.kb.indexer.pipeline.RepositoryIndexer;
import ste.uzzo.kb.indexer.similarity.IndexSimilarities;
import ste.uzzo.kb.indexer.spec.SpecSectionSplitter;
import ste.uzzo.kb.indexer.symbol.SymbolExtractor;

/**
 * Program run by ShadedJarIT with the shaded jar alone on the classpath: indexes a
 * temporary repository with the real in-process embedding model, searches it and
 * uses the other tools. Prints one line per check.
 */
public class ShadedJarCheck {

    public static void main(final String[] args) throws Exception {
        final Path repo = Files.createTempDirectory("shaded-check").toRealPath();
        Files.createDirectories(repo.resolve("src"));
        Files.writeString(repo.resolve("src/Billing.java"),
            "package shop;\npublic class Billing {\n    public int total() { return 1; }\n}\n");

        final IndexWriterConfig config = new IndexWriterConfig(IndexAnalyzers.perField());
        config.setSimilarity(IndexSimilarities.perField());
        try (IndexWriter writer = new IndexWriter(IndexDirectories.open(repo.resolve(".uzz-index")), config)) {
            final RepositoryIndexer indexer =
                new RepositoryIndexer(writer, new SymbolExtractor(), new SpecSectionSplitter());
            final IndexerTools tools =
                new IndexerTools(repo, indexer, writer, new LangChain4jEmbeddingGenerator());
            indexer.reindex(repo);
            System.out.println("SEARCH " + tools.search("Billing", 3));
        }

        System.out.println("READ " + new FileSystemTools(repo).readFile("src/Billing.java").contains("Billing"));
        System.out.println("SHELL " + new ShellTools(repo).execute("echo hello").stdout().strip());
        final GitTools git = new GitTools(repo);
        git.init(null);
        System.out.println("GIT " + git.status().contains("Billing.java"));
    }
}
