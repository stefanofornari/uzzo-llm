# US-000032 Notes

- `ServicesResourceTransformer` added to the shade configuration; the merged files are checked against every `META-INF/services` file of the Lucene jars on the test classpath, so a new Lucene module is covered automatically.
- Versions: `dependency:tree` shows `langchain4j` / `langchain4j-core` at 1.21.0; the indexer brings `langchain4j-embeddings-all-minilm-l6-v2-q` at 1.20.2-beta30 (the in-process model). The IT uses the real `LangChain4jEmbeddingGenerator` from the shaded jar, which shows the two work together.
- Integration test: `ShadedJarIT` (maven-failsafe-plugin, runs in `verify`, after the shade and JGit patch steps) starts `java -cp <-all.jar>:target/test-classes ste.llm.tools.indexer.ShadedJarCheck` in a separate JVM; it indexes a temporary repository, searches, and also uses FileSystemTools, ShellTools and GitTools. `mvnd test` does not run it; use `mvnd verify`.
- No network: nothing is enforced; the model is bundled and runs in process, so the check passes without a connection but would not fail if a call were added.
- Not covered: the model is loaded from the jar, so the first run takes a few seconds (the IT takes ~6s).
