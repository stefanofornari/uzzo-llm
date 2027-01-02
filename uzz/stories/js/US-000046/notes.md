# js/US-000046 — Notes

## Design (Rhino, reworked 2027-01-02)
- Engine: Mozilla Rhino 1.9.1 in interpreted mode (`Context.setInterpretedMode(true)`): no classes are generated. See the engine decision in `../scope.md`.
- `JavaScriptTools` (`ste.llm.tools.rhino`) implements the marker interface `ste.llm.tools.Tool` directly instead of extending `AbstractTool`: it has no base directory, and `AbstractTool` requires one.
- Each call enters a fresh `Context` (try-with-resources) with a deny-all `ClassShutter` and a fresh scope from `initSafeStandardObjects()`, so `Packages`, `java`, `JavaImporter` are not defined and no state or prototype change survives a call. A class shutter can only be set once per context, which fits the context-per-call model.
- Result: `Context.toString(value)`, which is JavaScript's `ToString`, so `undefined` and `null` stay distinct (Nashorn needed a `String(eval(...))` runner for this).
- Errors: `EvaluatorException` (syntax) gives `syntax error at line L, column C: <details>`; `EcmaError` and `JavaScriptException` (thrown values) give `runtime error at line L: <details>`, e.g. `ReferenceError: "undefinedFunction" is not defined.`. Only Rhino's `details()` is used, so the message contains no Java class names or stack traces. Rhino wording and column convention differ from Nashorn (`var = 1`: column 6, `missing variable name`); the two tests pinning the exact messages were updated, the other 12 passed unchanged.
- Blank/null script throws `ToolExecutionException` (not `Safe.requireNonBlank`, which throws `IllegalArgumentException`), consistent with the other tools' argument errors reported to the model.

## Findings
- With Nashorn and no sandbox options, `java.lang.System.exit(0)` from a script terminated the Surefire fork; `execute_denies_java_packages` guards this (a regression shows as a crashed fork).
- Permissions under a recording SecurityManager (input for js/US-000047): the first `execute` in the JVM triggers one-time initialization — `RhinoProperties.loadDefaults` reads all environment variables (`getenv.*`) and all system properties (`PropertyPermission "*"`), plus JDK locale/time-zone loading on the first locale or date function. Once warmed up, a full round of scripts checks only `getClassLoader`, and a second instance checks nothing.
