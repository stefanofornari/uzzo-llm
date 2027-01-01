# maven/US-000040 — Notes

- README section `### MavenTools` added before `### UtilTools`: note for integrators phrased as suggestions (sandboxing, user grant, logging are host decisions; `INTERACTIVE`), arguments without shell, `mvnw`/`mvn` selection, `MavenResult`, declared resources, example. The Tools Reference intro now lists `INTERACTIVE` among the policies.
- Kept `WIP`: the README documents only what is implemented. To complete when the dependencies are done:
  - maven/US-000037: output limit, tail kept, full output file in `target/uzzo`, extra `MavenResult` fields.
  - maven/US-000038: JVM label mapping (constructor and `jvm` argument), dynamic description, registration with `ToolSpecification`/`ToolExecutor` (second acceptance scenario).
