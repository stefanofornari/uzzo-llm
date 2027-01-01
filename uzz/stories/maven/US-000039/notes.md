# maven/US-000039 — Notes

Names found empirically, as in indexer/US-000031: a throwaway test installed a recording `SecurityManager` (`-Djava.security.manager=allow`) and ran `MavenTools.mvn` twice, once with `mvnw` in the base directory and once with `mvn` found on the `PATH`. It logged each `PropertyPermission` read, `getenv.*`, `shutdownHooks`, `exitVM` and `FilePermission` execute check, with the first non-JDK class in the stack. The probe was removed afterwards; rerun it in a fresh JVM when `MavenTools` changes how it finds or starts Maven.

## Declared at class level

| Kind | Name | Source |
|---|---|---|
| jvm | `processes` | `ProcessBuilder.start`: `FilePermission` execute on `mvnw`/`mvn` |
| variable | `PATH` | `MavenTools.path()` (`System.getenv`), only when there is no `mvnw` |

## Seen and not declared

- JDK internals reached through `ProcessBuilder`, `CompletableFuture` (common pool), `java.util.logging` and locale/time-zone loading: `jdk.lang.Process.launchMechanism`, `jdk.lang.processReaperUseDefaultStackSize`, `java.util.concurrent.ForkJoinPool.common.*`, `java.util.logging.SimpleFormatter.format`, `jdk.system.logger.*`, `jdk.logger.packages`, `java.locale.providers`, `java.time.zone.DefaultZoneRulesProvider`, `sun.timezone.ids.oldmapping`, `locale.resources.debug`, `resource.bundle.debug`, `stackwalk.debug`, `jdk.debug`, `java.util.secureRandomSeed`, and a `PropertyPermission "*" read,write`. Same rule as the other tools: accesses made by JDK classes are not declared. Exception: `enableContextClassLoaderOverride` and `setContextClassLoader`, checked when the common pool creates a worker for `CompletableFuture.supplyAsync`, are declared under `JVM`, because the host sandbox denies them with the tool on the stack and the host application grants them explicitly (uzzo-mcp `config/tool-grants.json`).
- `JAVA_HOME`, `MAVEN_OPTS`, `HOME`, `user.dir`: read by the Maven child process, not by the tool, so not declared (what the child may do is decided by the host application's sandbox). The scope listed them as examples to check; the probe shows the tool does not read them.

## Deviation from the acceptance criteria

The scenario "Undeclared access is detected" is covered by the probe above, not by a permanent test, following indexer/US-000031: a recording `SecurityManager` needs a dedicated JVM and static initializers run once per JVM, so it would be flaky in the normal suite. `MavenToolsResourcesTest` checks the declarations by reflection.

## Future

maven/US-000038 sets `JAVA_HOME` in the child environment (`ProcessBuilder.environment()`); rerun the probe then, since writing the child environment may require further permissions.
