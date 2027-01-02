# Sandboxed OpenJDK Nashorn Guide (for LLMs)

Use this guide when implementing embedded JavaScript execution on a modern JVM (JDK 15+) using standalone **OpenJDK Nashorn**, with strict isolation preventing Java class access, I/O, and network access.

## 1. Dependency Setup

Modern JDKs do not bundle a JavaScript engine. Add standalone OpenJDK Nashorn (`org.openjdk.nashorn:nashorn-core`).

### Maven (`pom.xml`)
```xml
<dependency>
    <groupId>org.openjdk.nashorn</groupId>
    <artifactId>nashorn-core</artifactId>
    <version>15.7</version> <!-- Check Maven Central for newer patch releases -->
</dependency>
```

### Gradle (`build.gradle`)
```groovy
dependencies {
    implementation 'org.openjdk.nashorn:nashorn-core:15.7'
}
```

## 2. Core Security Requirements

When generating code for Nashorn sandboxing, **do not** rely on `SecurityManager` (deprecated for removal in JDK 17 and disabled in JDK 24+). Instead, enforce isolation directly at the Nashorn engine level:

1. **Deny all Java class access** using `ClassFilter` returning `false`.
2. **Disable Nashorn extensions** (`--no-java`, `--no-syntax-extensions`) so `Java.type(...)`, `Packages`, `load(...)`, `loadWithNewGlobal(...)`, and shell/scripting extensions are unavailable.
3. **Use a fresh `ScriptContext` / `Bindings`** per untrusted execution so scripts cannot leak or pollute globals across runs.
4. **Never pass live Java service objects** into the script bindings—pass only plain strings, numbers, booleans, or immutable copies/JSON strings.
5. **Enforce execution timeouts** on a separate worker thread so infinite loops (`while (true) {}`) cannot stall the caller.

## 3. Minimal Reference Implementation

```java
import javax.script.Bindings;
import javax.script.ScriptContext;
import javax.script.ScriptEngine;
import javax.script.ScriptException;
import javax.script.SimpleScriptContext;
import org.openjdk.nashorn.api.scripting.ClassFilter;
import org.openjdk.nashorn.api.scripting.NashornScriptEngineFactory;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class SandboxedNashornRunner {

    private static final ClassFilter DENY_ALL_CLASSES = className -> false;

    private final ScriptEngine engine;
    private final ExecutorService executor;

    public SandboxedNashornRunner() {
        NashornScriptEngineFactory factory = new NashornScriptEngineFactory();
        // --no-java: disables Java interop globals (Java, Packages, etc.)
        // --no-syntax-extensions: disables non-standard scripting extensions
        this.engine = factory.getScriptEngine(
            new String[] { "--no-java", "--no-syntax-extensions" },
            SandboxedNashornRunner.class.getClassLoader(),
            DENY_ALL_CLASSES
        );
        this.executor = Executors.newCachedThreadPool();
    }

    public Object eval(String script, String inputJson, long timeoutMillis)
            throws ScriptException, TimeoutException {

        SimpleScriptContext context = new SimpleScriptContext();
        Bindings bindings = engine.createBindings();
        // Pass only simple data types (e.g., String / JSON)
        bindings.put("inputJson", inputJson);
        context.setBindings(bindings, ScriptContext.ENGINE_SCOPE);

        // Remove potentially dangerous global functions if present
        bindings.remove("load");
        bindings.remove("loadWithNewGlobal");
        bindings.remove("exit");
        bindings.remove("quit");
        bindings.remove("print");

        Future<Object> future = executor.submit((Callable<Object>) () ->
            engine.eval(script, context)
        );

        try {
            return future.get(timeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            throw new RuntimeException("Script execution interrupted", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ScriptException se) {
                throw se;
            }
            throw new RuntimeException("Script execution failed", e.getCause());
        }
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
```

## 4. Operational Caveats to Keep in Mind

- **Thread interruption:** `Future.cancel(true)` interrupts the thread, but pure CPU-bound JS loops in Nashorn may not stop immediately. For hostile or multi-tenant code, isolate execution in a separate OS process/container with hard CPU and memory limits.
- **Memory & ReDoS:** Nashorn does not natively cap JS heap allocations or regex backtracking time. Bound input sizes and script lengths before calling `eval`.
- **ECMAScript version:** Nashorn targets ES5.1 with partial ES6 support (`--language=es6` exists, though it is incomplete compared to modern engines). Instruct script authors to stick to ES5.1 syntax for reliability.