# js/US-000047 — Notes

## First implementation on Rhino (2027-01-02)
Measured with the recording SecurityManager probe (not committed): permissions checked while a frame of `org.mozilla.*` or `ste.llm.tools.rhino.*` is on the stack, attributed to the first Rhino frame.

### Bulk reads removed by workarounds
| Access | Origin | Workaround |
|---|---|---|
| `getenv.*` (all environment variables) and `PropertyPermission "*"` (all system properties), `rhino.config` file lookups | `RhinoProperties.loadDefaults()`, used when no `RhinoPropertiesLoader` service is registered | `NoRhinoProperties`, an empty loader registered in `META-INF/services` (kept by the shade `ServicesResourceTransformer`). Rhino only reads debug switches (`rhino.printTrees`, `rhino.printICode`, `rhino.debugRegexp`, `rhino.debugLinker`, `rhino.stack.style`, `rhino.useThreadSafeObjectsByDefault`) whose defaults are right for us |
| `PropertyPermission "*"`, `sun.timezone.ids.oldmapping` | `Context.getTimeZone()` → JDK `TimeZone.getDefault()` | Explicit `SimpleTimeZone(0, "UTC")` on each context; scripts run in UTC, which also keeps the host time zone out of the scripts |

### Declared (`@ToolResources`, class level)
| Kind | Name | Origin |
|---|---|---|
| property | `rhino.debugConfig` | `RhinoProperties.<init>` (`Boolean.getBoolean`) |
| property | `java.vm.name` | `ScriptRuntime.detectAndroidApi` |

No environment variables, no JVM operations.

### Not declared: one-time JDK initialization
Checked only the first time per JVM, inside JDK code reached from Rhino; a second round of the same scripts checks only `getClassLoader` (allowed by the uzzo-mcp sandbox unless asked through `Class`/`ClassLoader`/`Thread`):
- `ServiceLoader` lookup of `RhinoPropertiesLoader` (`RhinoProperties.init`): `NetPermission specifyStreamHandler`, `accessSystemModules`
- First error message (`ScriptRuntime$DefaultMessageProvider`): `java.util.PropertyResourceBundle.encoding`, `getClassLoader`
- `Kit.classOrNull`: `sun.io.serialization.extendedDebugInfo`; `JSDescriptor$Builder.build` and tool construction: `suppressAccessChecks`, `accessDeclaredMembers`, `jdk.proxy.*`
- Locale and date functions (`Date.prototype.toLocale*`, date formatting, `String.prototype.localeCompare`) and the `RegExp` constructor: locale provider loading (`java.locale.providers`, `java.time.zone.DefaultZoneRulesProvider`, `locale.resources.debug`, `resource.bundle.debug`, `jdk.system.module.finder.disableFastPath`, `localeServiceProvider`, `accessClassInPackage.sun.util.*`, `accessSystemModules`, `suppressAccessChecks`)

These are JDK lazy initializations, not accesses of the tool: under a sandbox that denies them to tool code they must be triggered by the host before the first call (as uzzo-mcp's `SandboxSecurityManager.preload()` does for its own classes), or trusted by the host. Open: verify under uzzo-mcp and decide where the warm-up lives.


## Method
Recording SecurityManager (probe, not committed) that logs every permission checked while a frame of `org.openjdk.nashorn.*` or `ste.llm.tools.nashorn.*` is on the stack — the same attribution uzzo-mcp's `SandboxSecurityManager` uses for tool code (it ignores `doPrivileged`). Scripts exercised: arithmetic, JSON, Date, Math.random, locale functions, regexps, syntax/runtime errors and the denied Java/exit calls. Class-path file reads are omitted (allowed by the sandbox).

## Earlier findings (Nashorn 15.7, JDK 21, superseded)
Construction (`new JavaScriptTools()`):
- Properties: ~75 `nashorn.*` names (options and tuning, read one by one), `PropertyPermission "*" read,write` (bulk `System.getProperties()`), `java.home`, `java.util.logging.*`, `jdk.logger.packages`, `jdk.system.logger.*`, `jdk.proxy.*`, `jdk.system.module.finder.disableFastPath`, `java.util.PropertyResourceBundle.encoding`, `resource.bundle.debug`, `sun.timezone.ids.oldmapping`, `sun.util.logging.disableCallerCheck`
- Runtime: `createClassLoader`, `accessDeclaredMembers`, `accessSystemModules`, `getClassLoader`, `dynalink.exportLinkersAutomatically`, `setContextClassLoader`, `shutdownHooks`
- Other: `ReflectPermission suppressAccessChecks`, `LoggingPermission control`, `NetPermission specifyStreamHandler`

Every `execute` (Nashorn generates classes per script):
- `createClassLoader`, `accessDeclaredMembers`, `accessSystemModules`, `getClassLoader`, `suppressAccessChecks`, `dynalink.exportLinkersAutomatically` (new instance)
- Locale/time functions: `java.locale.providers`, `java.time.zone.DefaultZoneRulesProvider`, `locale.resources.debug`, `jdk.trackAllThreads`, `accessClassInPackage.sun.misc`, `accessClassInPackage.sun.util.locale.provider`, `localeServiceProvider`

No environment variable is read.

## Problem
Most of these cannot be expressed with `@ToolResources`: `ResourceType.JVM` names in uzzo-llm are limited to `shutdownHooks`, `processes`, `enableContextClassLoaderOverride`, `setContextClassLoader`, uzzo-mcp's grantable JVM operations add only `accessDeclaredMembers` and `modifyThread`, and `createClassLoader`, `accessSystemModules`, `dynalink.*`, `suppressAccessChecks` (when asked by tool code) and `PropertyPermission "*"` are denied outright. Declarations alone cannot make JavaScriptTools work under the uzzo-mcp sandbox. Awaiting a decision (see story status).

## Decision and first Rhino measurement
On 2027-01-02 the engine was switched to Mozilla Rhino in interpreted mode (see `../scope.md`). The findings above apply to Nashorn; the resources of JavaScriptTools must be measured again on Rhino.
First Rhino probe (see `US-000046/notes.md`): everything beyond `getClassLoader` happens once per JVM, in `RhinoProperties.loadDefaults` (bulk `getenv.*` and `PropertyPermission "*"`) and in JDK locale/time-zone initialization.
