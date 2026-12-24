# US-000031 Notes

## Method

Names were found empirically rather than by reading library sources: a throwaway test installed a recording `SecurityManager` (`-Djava.security.manager=allow`, fresh JVM) and ran every operation (Search, FetchSnippet, Outline, Neighbors, RepoMap, AddSummary, IndexFile) over an in-memory index, logging each `PropertyPermission`, `getenv.*`, `shutdownHooks` and `exitVM` check together with the first non-JDK class in the stack. The probe was removed afterwards; static initializers run once per JVM, so it must be rerun in a fresh JVM when Lucene or JavaParser is upgraded.

## Declared at class level (properties)

| Reader | Names |
|---|---|
| Lucene `Constants` | `java.vendor`, `java.vm.info`, `java.vm.name`, `java.vm.vendor`, `os.arch`, `os.name`, `os.version`, `sun.arch.data.model`, `lucene.useScalarFMA`, `lucene.useVectorFMA`, `org.apache.lucene.store.defaultReadAdvice` |
| Lucene other | `lucene.cms.override_core_count`, `...Lucene90CompressingStoredFieldsWriter.enableBulkMerge`, `org.apache.lucene.vectorization.upperJavaFeatureVersion`, `tests.seed`, `tests.forceintegervectors`, `tests.vectorsize` |
| JavaParser `LineSeparator` | `line.separator` |

Everything is class-level: all the tools go through a Lucene searcher, and the write tools use the same properties. No method-level declaration was needed.

## Analysed and not declared

- Reads triggered by the JDK itself while Lucene initializes (`java.locale.providers`, `java.time.zone.DefaultZoneRulesProvider`, `java.util.logging.SimpleFormatter.format`, `jdk.logger.packages`, `jdk.system.logger.*`, `locale.resources.debug`, `resource.bundle.debug`, `stackwalk.debug`, `sun.timezone.ids.oldmapping`).
- The bulk `System.getProperties()` (`*` read/write) done under Lucene's `VectorizationProvider`.
- No environment variable, `shutdownHooks` or `exitVM` was requested.
- Opening the directory (`FSDirectory`, `MMapDirectory`), watching the repository and the real embedding model belong to the application's own setup (note 4), not to the tools.

## Not covered

- Scenarios "Restricted view" and "No JVM operation undeclared" need the sandbox, which lives in another project; the probe above is the check done here (no undeclared access, no hook).
- Re-verify the embedding model's accesses in the application, since the tests use a stub.
