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

import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.agent.tool.ToolSpecifications;
import dev.langchain4j.exception.ToolExecutionException;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import static org.assertj.core.api.BDDAssertions.then;

/**
 * Specifies JavaScriptTools: running a script and returning its result.
 */
public class JavaScriptToolsTest {

    private final JavaScriptTools js = new JavaScriptTools();

    @Test
    public void execute_returns_the_result_of_a_calculation() {
        then(js.execute("2 * (3 + 4)")).isEqualTo("14");
    }

    @Test
    public void execute_returns_the_value_of_the_last_expression() {
        then(js.execute("var a = 'ab'; a.toUpperCase() + a.length")).isEqualTo("AB2");
    }

    @Test
    public void execute_returns_json_built_by_the_script() {
        then(js.execute("JSON.stringify([1, 2].map(function (x) { return x * 10; }))")).isEqualTo("[10,20]");
    }

    @Test
    public void execute_returns_undefined_for_a_script_with_no_value() {
        then(js.execute("var a = 1;")).isEqualTo("undefined");
    }

    @Test
    public void execute_returns_null_for_a_null_value() {
        then(js.execute("null")).isEqualTo("null");
    }

    @Test
    public void execute_reports_a_syntax_error_with_line_and_column() {
        thenThrownBy(() -> js.execute("var = 1"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessage("syntax error at line 1, column 6: missing variable name");
    }

    @Test
    public void execute_reports_a_runtime_error() {
        thenThrownBy(() -> js.execute("undefinedFunction()"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageStartingWith("runtime error")
            .hasMessage("runtime error at line 1: ReferenceError: \"undefinedFunction\" is not defined.");
    }

    @Test
    public void execute_reports_an_error_thrown_by_the_script_without_java_details() {
        thenThrownBy(() -> js.execute("throw new Error('bad input')"))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageStartingWith("runtime error")
            .hasMessageContaining("bad input")
            .hasMessageNotContaining("java.")
            .hasMessageNotContaining("jdk.")
            .hasMessageNotContaining("\tat ");
    }

    @Test
    public void execute_rejects_a_blank_script() {
        thenThrownBy(() -> js.execute("  "))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("script");
        thenThrownBy(() -> js.execute(null))
            .isInstanceOf(ToolExecutionException.class)
            .hasMessageContaining("script");
    }

    @Test
    public void execute_denies_java_types() {
        thenThrownBy(() -> js.execute("Java.type('java.lang.System')"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    public void execute_denies_java_packages() {
        thenThrownBy(() -> js.execute("java.lang.System.exit(0)"))
            .isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> js.execute("Packages.java.lang.System.getProperty('user.home')"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    public void execute_denies_loading_other_scripts() {
        thenThrownBy(() -> js.execute("load('https://example.com/x.js')"))
            .isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> js.execute("loadWithNewGlobal('https://example.com/x.js')"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    public void execute_denies_exit_and_quit() {
        thenThrownBy(() -> js.execute("exit(1)"))
            .isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> js.execute("quit(1)"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    public void execute_shares_nothing_between_calls() {
        js.execute("var secret = 42;");
        then(js.execute("typeof secret")).isEqualTo("undefined");
        js.execute("Object.prototype.leak = 1;");
        then(js.execute("typeof ({}).leak")).isEqualTo("undefined");
    }

    @Test
    public void execute_runs_dates_in_utc() {
        then(js.execute("new Date(0).getTimezoneOffset()")).isEqualTo("0");
        then(js.execute("new Date(0).getHours()")).isEqualTo("0");
    }

    @Test
    public void is_exposed_as_the_javascript_tool() {
        then(ToolSpecifications.toolSpecificationsFrom(JavaScriptTools.class))
            .extracting(ToolSpecification::name)
            .containsExactly("JavaScript");
    }
}
