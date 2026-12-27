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

import dev.langchain4j.exception.ToolExecutionException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.apache.lucene.index.DirectoryReader;
import org.apache.lucene.index.Term;
import org.apache.lucene.search.IndexSearcher;
import org.apache.lucene.search.TermQuery;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class IndexerToolsTest {

    @TempDir
    Path repo;

    IndexerTestSupport index;
    IndexerTools tools;

    @BeforeEach
    void setUp() throws Exception {
        index = new IndexerTestSupport(repo);
        tools = new IndexerTools(repo, index.indexer(), index.writer(), index.embeddings());
    }

    @AfterEach
    void tearDown() throws Exception {
        index.close();
    }

    @Test
    void search_finds_a_class_by_keyword() throws Exception {
        index.write("src/OrderService.java",
            "package shop;\npublic class OrderService {\n    public int total() { return 1; }\n}\n");
        index.write("src/Other.java", "package shop;\npublic class Other {\n}\n");
        index.reindex();

        final JSONArray hits = new JSONArray(tools.search("OrderService", 5));

        final JSONObject first = hits.getJSONObject(0);
        then(first.getString("path")).isEqualTo("src/OrderService.java");
        then(first.getString("fqn")).contains("OrderService");
        then(first.keySet()).contains("id", "fileId", "path", "fqn", "headingPath", "score");
        then(first.getString("fileId")).isEqualTo("file:src/OrderService.java");
    }

    @Test
    void search_hits_give_the_id_of_their_whole_file() throws Exception {
        index.write("docs/guide.md", "# Guide\n\n" + "guide text. ".repeat(20) + "\n\n## Usage\n\n" + "usage text. ".repeat(20) + "\n");
        index.reindex();

        final JSONArray hits = new JSONArray(tools.search("usage", 5));

        then(hits.getJSONObject(0).getString("id")).startsWith("kb:docs/guide.md#");
        then(hits.getJSONObject(0).getString("fileId")).isEqualTo("file:docs/guide.md");
        then(tools.fetchSnippet(hits.getJSONObject(0).getString("fileId"))).contains("guide text.").contains("usage text.");
    }

    @Test
    void fetchSnippet_returns_the_first_part_of_a_whole_file_up_to_the_cap() throws Exception {
        index.write("docs/big.md", "# Big\n\n" + "start text. ".repeat(10) + "\n\n" + "end text. ".repeat(200) + "\n");
        index.reindex();
        final IndexerTools small = new IndexerTools(repo, index.indexer(), index.writer(), index.embeddings(), 300);

        final String text = small.fetchSnippet("file:docs/big.md");

        then(text).startsWith("# Big").contains("start text.").endsWith("[truncated]");
        then(text.length()).isLessThan(400);
    }

    @Test
    void search_and_fetchSnippet_descriptions_explain_the_ids() throws Exception {
        final String search = description("search", String.class, int.class);
        final String fetch = description("fetchSnippet", String.class);

        then(search).contains("sym:<path>#", "kb:<path>#", "file:<path>", "fileId", "first part of the file, up to the size cap", "Outline");
        then(fetch).contains("portion", "section", "not its subsections", "file:<path>", "first", "[truncated]");
    }

    private static String description(final String method, final Class<?>... types) throws Exception {
        return String.join(" ", IndexerTools.class.getMethod(method, types)
            .getAnnotation(dev.langchain4j.agent.tool.Tool.class).value());
    }

    @Test
    void search_finds_a_document_by_meaning() throws Exception {
        index.write("docs/refunds.md", "# Refunds\n\nHow a payment is returned.\n");
        for (int i = 0; i < 5; i++) {
            index.write("docs/other" + i + ".md", "# Topic" + i + "\n\nSomething about topic" + i + ".\n");
        }
        index.reindex();
        final String id = new JSONArray(tools.search("Refunds", 1)).getJSONObject(0).getString("id");
        index.summarize(id, "refund of a payment");

        final JSONArray hits = new JSONArray(tools.search("give money back to the customer", 1));

        then(hits.getJSONObject(0).getString("path")).isEqualTo("docs/refunds.md");
    }

    @Test
    void search_covers_code_and_kb_documents() throws Exception {
        index.write("src/Invoice.java", "package shop;\npublic class Invoice {\n}\n");
        index.write("docs/invoice.md", "# Invoice\n\nThe invoice is a document.\n");
        index.reindex();

        final JSONArray hits = new JSONArray(tools.search("Invoice", 10));

        final Set<String> paths = new HashSet<>();
        for (int i = 0; i < hits.length(); i++) {
            paths.add(hits.getJSONObject(i).getString("path"));
        }
        then(paths).contains("src/Invoice.java", "docs/invoice.md");
    }

    @Test
    void search_never_returns_the_content() throws Exception {
        index.write("src/Secret.java",
            "package shop;\npublic class Secret {\n    int hidden = 424242;\n}\n");
        index.reindex();

        then(tools.search("Secret", 5)).doesNotContain("424242");
    }

    @Test
    void search_honours_max_results() throws Exception {
        for (int i = 0; i < 6; i++) {
            index.write("src/Item" + i + ".java", "package shop;\npublic class Item" + i + " {\n}\n");
        }
        index.reindex();

        then(new JSONArray(tools.search("Item0 Item1 Item2 Item3 Item4 Item5", 3)).length()).isEqualTo(3);
    }

    @Test
    void search_reports_when_nothing_matches() {
        final String result = tools.search("nothingislikethis", 5);

        then(result).contains("nothingislikethis");
        thenThrownBy(() -> new JSONArray(result)).isInstanceOf(JSONException.class);
    }

    @Test
    void search_rejects_invalid_arguments() {
        thenThrownBy(() -> tools.search("  ", 5)).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.search(null, 5)).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.search("x", 0)).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void search_sees_files_indexed_after_the_tools_were_created() throws Exception {
        thenThrownBy(() -> new JSONArray(tools.search("LateComer", 5))).isInstanceOf(JSONException.class);

        index.write("src/LateComer.java", "package shop;\npublic class LateComer {\n}\n");
        index.reindex();

        then(new JSONArray(tools.search("LateComer", 5)).getJSONObject(0).getString("path"))
            .isEqualTo("src/LateComer.java");
    }

    @Test
    void fetchSnippet_returns_the_source_of_a_method() throws Exception {
        index.write("src/OrderService.java",
            "package shop;\npublic class OrderService {\n    public int total() {\n        return 42;\n    }\n}\n");
        index.reindex();
        final String id = idOf("total");

        then(tools.fetchSnippet(id)).isEqualTo("    public int total() {\n        return 42;\n    }");
    }

    @Test
    void fetchSnippet_marks_a_truncated_result() throws Exception {
        final IndexerTools small = new IndexerTools(repo, index.indexer(), index.writer(), index.embeddings(), 40);
        index.write("src/Big.java",
            "package shop;\npublic class Big {\n    int a;\n    int b;\n    int c;\n    int d;\n    int e;\n}\n");
        index.reindex();

        then(small.fetchSnippet(idOf("Big"))).endsWith("[truncated]");
        then(tools.fetchSnippet(idOf("Big"))).doesNotContain("truncated").contains("int e;");
    }

    @Test
    void fetchSnippet_rejects_an_unknown_id() {
        thenThrownBy(() -> tools.fetchSnippet("sym:nothing"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("sym:nothing");
        thenThrownBy(() -> tools.fetchSnippet(" "))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void outline_lists_symbols_in_source_order_without_bodies() throws Exception {
        index.write("src/Shop.java", String.join("\n",
            "package shop;",
            "public class Shop {",
            "    /**",
            "     * Creates a shop.",
            "     * More details.",
            "     */",
            "    public Shop() { }",
            "    /** Total of the order. */",
            "    public int total() { return 42; }",
            "    public void close() { System.out.println(\"secret body\"); }",
            "}", ""));
        index.reindex();

        final JSONArray outline = new JSONArray(tools.outline("src/Shop.java"));

        then(outline.length()).isGreaterThanOrEqualTo(3);
        final JSONObject total = find(outline, "total");
        then(total.getString("id")).startsWith("sym:");
        then(total.getString("kind")).isNotBlank();
        then(total.getString("firstJavadocLine")).isEqualTo("Total of the order.");
        then(find(outline, "Shop(").getString("firstJavadocLine")).isEqualTo("Creates a shop.");
        then(find(outline, "close").getString("firstJavadocLine")).isEmpty();
        then(outline.toString()).doesNotContain("secret body");
        then(outline.toString().indexOf("Shop(")).isLessThan(outline.toString().indexOf("total"))
            .isLessThan(outline.toString().indexOf("close"));
    }

    @Test
    void outline_lists_the_whole_file_and_the_sections_of_a_markdown_file() throws Exception {
        final String intro = "intro text. ".repeat(20);
        final String usage = "usage text. ".repeat(20);
        index.write("docs/readme.md", "# Title\n\n" + intro + "\n\n## Usage\n\n" + usage + "\n");
        index.reindex();

        final JSONArray outline = new JSONArray(tools.outline("docs/readme.md"));

        then(outline.length()).isEqualTo(3);
        then(outline.getJSONObject(0).getString("id")).isEqualTo("file:docs/readme.md");
        then(outline.getJSONObject(0).getString("kind")).isEqualTo("file");
        final JSONObject section = outline.getJSONObject(2);
        then(section.getString("id")).isEqualTo("kb:docs/readme.md#title/usage");
        then(section.getString("kind")).isEqualTo("section");
        then(section.getString("signature")).isEqualTo("Title / Usage");
        then(section.getString("firstJavadocLine")).startsWith("usage text.").endsWith("…").hasSizeLessThanOrEqualTo(121);
        then(section.getInt("startLine")).isEqualTo(5);
        then(section.getInt("endLine")).isEqualTo(7);
        for (int i = 0; i < outline.length(); i++) {
            then(tools.fetchSnippet(outline.getJSONObject(i).getString("id"))).isNotBlank();
        }
        then(tools.fetchSnippet(section.getString("id"))).contains("usage text.").doesNotContain("intro text.");
    }

    @Test
    void outline_lists_only_the_whole_file_of_any_other_file() throws Exception {
        index.write("docs/login.feature", "Feature: Login\n\n  Scenario: ok\n");
        index.reindex();

        final JSONArray outline = new JSONArray(tools.outline("docs/login.feature"));

        then(outline.length()).isEqualTo(1);
        then(outline.getJSONObject(0).getString("id")).isEqualTo("file:docs/login.feature");
        then(outline.getJSONObject(0).has("startLine")).isFalse();
        then(tools.fetchSnippet("file:docs/login.feature")).contains("Scenario: ok");
    }

    @Test
    void outline_reports_a_file_that_is_not_indexed() throws Exception {
        then(tools.outline("src/Missing.java")).contains("Nothing to outline").contains("src/Missing.java");
    }

    @Test
    void outline_description_lists_the_extensions_of_each_kind_of_file() throws Exception {
        final String description = String.join(" ", IndexerTools.class
            .getMethod("outline", String.class).getAnnotation(dev.langchain4j.agent.tool.Tool.class).value());

        for (final String extension: ste.uzzo.kb.indexer.FileClassifier.codeExtensions()) {
            then(description).containsPattern("[ (]" + extension + "[,)]");
        }
        for (final String extension: ste.uzzo.kb.indexer.FileClassifier.kbExtensions()) {
            then(description).contains(extension + " files");
        }
    }

    @Test
    void fetchSnippet_returns_the_whole_file_for_a_kb_id_without_section() throws Exception {
        index.write("docs/guide.md", "# First\n\n" + "first text. ".repeat(20) + "\n\n# Second\n\n" + "second text. ".repeat(20) + "\n");
        index.reindex();

        then(tools.fetchSnippet("kb:docs/guide.md")).contains("first text.").contains("second text.");
    }

    @Test
    void outline_rejects_paths_outside_the_base_directory() {
        thenThrownBy(() -> tools.outline("../secret.java")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.outline(" ")).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void neighbors_returns_callees_and_callers() throws Exception {
        index.write("src/Calls.java", String.join("\n",
            "package shop;",
            "public class Calls {",
            "    public void alpha() { beta(); gamma(); }",
            "    public void beta() { }",
            "    public void gamma() { }",
            "    public void delta() { beta(); }",
            "}", ""));
        index.write("src/Other.java", String.join("\n",
            "package shop;",
            "public class Other {",
            "    public void outside() { new Calls().beta(); }",
            "}", ""));
        index.reindex();

        final String callees = tools.neighbors(symbolId("alpha"), "callees");
        then(callees).contains("beta").contains("gamma").doesNotContain("delta");

        final String callers = tools.neighbors(symbolId("beta"), "callers");
        then(callers).contains(symbolId("alpha")).contains(symbolId("delta"))
            .doesNotContain(symbolId("outside"));
    }

    @Test
    void neighbors_reports_when_there_are_none() throws Exception {
        index.write("src/Lone.java", "package shop;\npublic class Lone {\n    public void quiet() { }\n}\n");
        index.reindex();

        then(tools.neighbors(symbolId("quiet"), "callees")).contains("No callees");
        then(tools.neighbors(symbolId("quiet"), "callers")).contains("No callers");
    }

    @Test
    void neighbors_rejects_bad_arguments() throws Exception {
        index.write("src/Lone.java", "package shop;\npublic class Lone {\n    public void quiet() { }\n}\n");
        index.reindex();
        final String quiet = symbolId("quiet");

        thenThrownBy(() -> tools.neighbors(quiet, "siblings"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("callees").hasMessageContaining("callers");
        thenThrownBy(() -> tools.neighbors("sym:nothing", "callees"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("sym:nothing");
        thenThrownBy(() -> tools.neighbors(idOf("Lone"), "callers"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("not a method");
        thenThrownBy(() -> tools.neighbors(" ", "callers")).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void repoMap_shows_the_tree_with_summaries() throws Exception {
        index.write("src/main/A.java", "package a;\npublic class A {\n}\n");
        index.write("src/test/B.java", "package a;\npublic class B {\n}\n");
        index.write("README.md", "# Hello\n\nText.\n");
        index.reindex();
        index.summarize("file:src/main/A.java", "the A class");

        final String whole = tools.repoMap("");
        final JSONObject root = new JSONObject(whole);
        then(root.getString("type")).isEqualTo("directory");
        then(whole).contains("src").contains("main").contains("test").contains("README.md");
        then(tools.repoMap(".")).isEqualTo(whole);

        final JSONObject a = fileNode(root, "A.java");
        then(a.getString("summary")).isEqualTo("the A class");
        final JSONObject b = fileNode(root, "B.java");
        then(b.has("summary")).isFalse();
        then(b.getBoolean("summarized")).isFalse();
    }

    @Test
    void repoMap_scopes_to_a_directory_and_sees_new_summaries() throws Exception {
        index.write("src/main/A.java", "package a;\npublic class A {\n}\n");
        index.write("src/test/B.java", "package a;\npublic class B {\n}\n");
        index.reindex();

        then(tools.repoMap("src/main")).contains("A.java").doesNotContain("B.java");
        then(tools.repoMap("src/main")).doesNotContain("late summary");
        index.summarize("file:src/main/A.java", "late summary");
        then(tools.repoMap("src/main")).contains("late summary");
    }

    @Test
    void repoMap_rejects_or_reports_bad_directories() throws Exception {
        index.write("src/A.java", "package a;\npublic class A {\n}\n");
        index.reindex();

        then(tools.repoMap("nothing/here")).contains("No indexed file").contains("nothing/here");
        thenThrownBy(() -> tools.repoMap("..")).isInstanceOf(ToolExecutionException.class);
    }

    private JSONObject fileNode(final JSONObject node, final String name) {
        if (name.equals(node.optString("name")) && "file".equals(node.getString("type"))) {
            return node;
        }
        final JSONArray children = node.optJSONArray("children");
        if (children != null) {
            for (int i = 0; i < children.length(); i++) {
                try {
                    return fileNode(children.getJSONObject(i), name);
                } catch (AssertionError e) {
                    // keep looking
                }
            }
        }
        throw new AssertionError("no file " + name);
    }

    @Test
    void addSummary_makes_a_class_searchable_and_shows_in_the_map() throws Exception {
        index.write("src/Plain.java", "package shop;\npublic class Plain {\n}\n");
        for (int i = 0; i < 4; i++) {
            index.write("src/Plain" + i + ".java", "package shop;\npublic class Plain" + i + " {\n}\n");
        }
        index.reindex();
        then(tools.search("invoice", 5)).contains("No document found");

        then(tools.addSummary("file:src/Plain.java", "Handles customer billing",
            List.of("invoice"), List.of("billing"))).contains("file:src/Plain.java");

        then(tools.search("invoice", 5)).contains("src/Plain.java");
        then(tools.repoMap("")).contains("Handles customer billing");
    }

    @Test
    void addSummary_is_committed() throws Exception {
        index.write("src/Plain.java", "package shop;\npublic class Plain {\n}\n");
        index.reindex();

        tools.addSummary("file:src/Plain.java", "Handles customer billing", List.of(), List.of());

        try (DirectoryReader reader = DirectoryReader.open(index.directory())) {
            final IndexSearcher searcher = new IndexSearcher(reader);
            final int doc = searcher.search(new TermQuery(new Term("id", "file:src/Plain.java")), 1).scoreDocs[0].doc;
            then(searcher.storedFields().document(doc).get("summary")).isEqualTo("Handles customer billing");
        }
    }

    @Test
    void addSummary_rejects_bad_requests_and_records_nothing() throws Exception {
        index.write("src/Plain.java", "package shop;\npublic class Plain {\n    public void run() { }\n}\n");
        index.reindex();
        final String method = symbolId("run");

        thenThrownBy(() -> tools.addSummary(method, "x", List.of(), List.of()))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("method");
        thenThrownBy(() -> tools.addSummary("sym:nothing", "x", List.of(), List.of()))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("sym:nothing");
        thenThrownBy(() -> tools.addSummary("file:src/Plain.java", " ", List.of(), List.of()))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("summary");
        thenThrownBy(() -> tools.addSummary(" ", "x", List.of(), List.of()))
            .isInstanceOf(ToolExecutionException.class);
        then(tools.repoMap("")).doesNotContain("\"summary\"");
    }

    @Test
    void indexFile_makes_new_edited_and_deleted_files_visible() throws Exception {
        index.write("src/Old.java", "package shop;\npublic class Old {\n}\n");
        index.reindex();

        index.write("src/Fresh.java", "package shop;\npublic class Fresh {\n}\n");
        then(tools.search("Fresh", 5)).contains("No document found");
        then(tools.indexFile("src/Fresh.java")).isEqualTo("INDEXED");
        then(tools.search("Fresh", 5)).contains("src/Fresh.java");

        then(tools.indexFile("src/Fresh.java")).isEqualTo("UNCHANGED");

        index.write("src/Fresh.java", "package shop;\npublic class Renamed {\n}\n");
        then(tools.indexFile("src/Fresh.java")).isEqualTo("INDEXED");
        then(tools.search("Renamed", 5)).contains("src/Fresh.java");

        java.nio.file.Files.delete(repo.resolve("src/Old.java"));
        then(tools.indexFile("src/Old.java")).isEqualTo("REMOVED");
        then(tools.search("Old", 5)).doesNotContain("src/Old.java");
    }

    @Test
    void indexFile_reports_ignored_and_failing_files() throws Exception {
        index.write("image.png", "not really an image");
        then(tools.indexFile("image.png")).isEqualTo("IGNORED");

        java.nio.file.Files.write(repo.resolve("src.bin.java"), new byte[] {(byte) 0xff, (byte) 0xfe, (byte) 0xfd});
        then(tools.indexFile("src.bin.java")).startsWith("FAILED: ");
    }

    @Test
    void indexFile_rejects_paths_outside_the_base_directory() {
        thenThrownBy(() -> tools.indexFile("../outside.java")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.indexFile(" ")).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void fetchSnippet_returns_only_the_requested_kb_section() throws Exception {
        final String first = "first section text. ".repeat(15);
        final String second = "second section text. ".repeat(15);
        index.write("docs/guide.md", "# First\n\n" + first + "\n\n# Second\n\n" + second + "\n");
        index.reindex();

        final String text = tools.fetchSnippet(kbId("Second"));

        then(text).contains("second section text.").doesNotContain("first section text.");
    }

    @Test
    void fetchSnippet_caps_a_large_kb_section() throws Exception {
        index.write("docs/guide.md", "# First\n\n" + "first text. ".repeat(30)
            + "\n\n# Big\n\n" + "big text. ".repeat(200) + "\n");
        index.reindex();
        final IndexerTools small = new IndexerTools(repo, index.indexer(), index.writer(), index.embeddings(), 300);

        final String text = small.fetchSnippet(kbId("Big"));

        then(text).endsWith("[truncated]").doesNotContain("first text.");
        then(text.length()).isLessThan(400);
    }

    private String kbId(final String heading) {
        final JSONArray hits = new JSONArray(tools.search(heading, 10));
        for (int i = 0; i < hits.length(); i++) {
            final String id = hits.getJSONObject(i).getString("id");
            if (id.startsWith("kb:") && id.toLowerCase().endsWith("#" + heading.toLowerCase())) {
                return id;
            }
        }
        throw new AssertionError("no kb section " + heading + " in " + hits);
    }

    private String symbolId(final String method) {
        final JSONArray hits = new JSONArray(tools.search(method, 10));
        for (int i = 0; i < hits.length(); i++) {
            final String id = hits.getJSONObject(i).getString("id");
            if (id.startsWith("sym:") && id.contains(method)) {
                return id;
            }
        }
        throw new AssertionError("no symbol for " + method);
    }

    private JSONObject find(final JSONArray outline, final String signaturePart) {
        for (int i = 0; i < outline.length(); i++) {
            if (outline.getJSONObject(i).getString("signature").contains(signaturePart)) {
                return outline.getJSONObject(i);
            }
        }
        throw new AssertionError("no symbol with signature containing " + signaturePart);
    }

    private String idOf(final String query) {
        return new JSONArray(tools.search(query, 1)).getJSONObject(0).getString("id");
    }
}
