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

package ste.llm.tools.rhino;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.exception.ToolExecutionException;
import java.util.SimpleTimeZone;
import java.util.TimeZone;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.EcmaError;
import org.mozilla.javascript.EvaluatorException;
import org.mozilla.javascript.JavaScriptException;
import org.mozilla.javascript.RhinoException;
import org.mozilla.javascript.Scriptable;
import ste.llm.tools.Tool;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import ste.llm.tools.ToolPolicy;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ToolPolicy.Policy.READONLY;

/**
 * Runs JavaScript in a sandboxed Mozilla Rhino engine, in interpreted mode,
 * and returns the value of the last expression as a string.
 * <p>
 * The interpreter generates no classes. Scripts can reach nothing but the
 * JavaScript language: only the safe standard objects are defined (no
 * {@code Packages}, {@code java} or {@code JavaImporter}), a class shutter
 * denies every Java class, dates are in UTC, and each call runs in a fresh context and scope so
 * nothing is shared between calls. There is no timeout: an endless script
 * blocks the call.
 * <p>
 * Resources: Rhino reads {@code rhino.debugConfig} (its configuration) and
 * {@code java.vm.name} (Android detection). It would also read all environment
 * variables and system properties to configure itself, which
 * {@link NoRhinoProperties} avoids, and all system properties through the
 * default time zone, which the explicit UTC time zone avoids.
 */
@ToolResources(@ToolResource(type = PROPERTIES, names = { "rhino.debugConfig", "java.vm.name" }))
public class JavaScriptTools implements Tool {

    private static final String SOURCE_NAME = "script";

    /**
     * Time zone of the scripts. Without an explicit one Rhino asks the JDK for
     * the default time zone, which reads all system properties; UTC also keeps
     * the time zone of the host out of the scripts.
     */
    private static final TimeZone UTC = new SimpleTimeZone(0, "UTC");

    /**
     * Runs the given script and returns the value of its last expression,
     * converted to string as JavaScript's {@code String(value)} does.
     *
     * @param script the JavaScript to run
     * @return the value of the last expression of the script as a string
     * @throws ToolExecutionException if the script is blank, has a syntax
     *         error or fails at run time; the message is meant for the model
     */
    @dev.langchain4j.agent.tool.Tool(
        "Run a JavaScript (ES6) script in a sandbox and return the value of its last expression "
        + "as a string, converted as String(value) does (objects give [object Object]: end the script "
        + "with JSON.stringify(value) to get JSON). No Java, files, network or environment are "
        + "available, dates are in UTC and nothing is kept between calls. Syntax and runtime errors are reported with "
        + "their line and column."
    )
    @ToolPolicy(READONLY)
    public String execute(
        @P("the JavaScript script to run")
        final String script
    ) throws ToolExecutionException {
        if (script == null || script.isBlank()) {
            throw new ToolExecutionException("script can not be null or blank");
        }
        try (Context context = Context.enter()) {
            context.setInterpretedMode(true);
            context.setClassShutter((className) -> false);
            context.setTimeZone(UTC);
            final Scriptable scope = context.initSafeStandardObjects();
            return Context.toString(context.evaluateString(scope, script, SOURCE_NAME, 1, null));
        } catch (EvaluatorException x) {
            throw new ToolExecutionException(
                "syntax error at line " + x.lineNumber() + ", column " + x.columnNumber() + ": " + x.details()
            );
        } catch (EcmaError | JavaScriptException x) {
            throw new ToolExecutionException("runtime error" + position(x) + ": " + x.details());
        }
    }

    /**
     * Returns the position of the error in the script, when known.
     */
    private String position(final RhinoException x) {
        return (x.lineNumber() > 0) ? " at line " + x.lineNumber() : "";
    }
}
