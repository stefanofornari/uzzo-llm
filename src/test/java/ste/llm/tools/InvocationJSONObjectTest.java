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

package ste.llm.tools;

import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import org.junit.jupiter.api.Test;

/**
 * JSONObject extension to represent a tool invocation. It basically consists of
 * a name and a list of arguments. Each argument can be a string or an array
 * of strings (for now, more types may be supported in the future).
 *
 */
public class InvocationJSONObjectTest {
    @Test
    public void construction_with_name_only() {
        InvocationJSONObject o = new InvocationJSONObject("tool");

        then(o.name).isEqualTo("tool");
        then(o.arguments).isNotNull();
        then(o.values()).isEmpty();
    }

    @Test
    public void construction_with_name_and_arguments() {
        JSONObject inner = new JSONObject("""
        {
            "arg1": "string value",
            "arg2": null,
            "arg3": [
                "one", "two", "three"
            ]
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("anotherTool", inner);

        then(o.name).isEqualTo("anotherTool");
        then(o.arguments).isEqualTo(inner);
        then(o.values()).hasSize(3);
    }

    @Test
    public void values_returns_all_argument_values_raw() {
        JSONObject inner = new JSONObject("""
        {
            "stringArg": "hello",
            "nullArg": null,
            "arrayArg": ["a", "b", "c"],
            "numberArg": 42,
            "booleanArg": true,
            "objectArg": {"nested": "value"}
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);
        Object[] values = o.values();

        then(values).hasSize(6);
        // The no-arg values() returns raw JSON values (no conversion)
        // JSON doesn't guarantee order, so check contents without order
        then(values).contains("hello", 42, true);
        // Check array is still JSONArray (not converted)
        boolean hasJsonArray = false;
        for (Object v : values) {
            if (v instanceof JSONArray arr && arr.length() == 3) {
                hasJsonArray = true;
                break;
            }
        }
        then(hasJsonArray).isTrue();
        // Check null is JSONObject$Null (not converted to Java null)
        boolean hasJsonNull = false;
        for (Object v : values) {
            if (v == JSONObject.NULL) {
                hasJsonNull = true;
                break;
            }
        }
        then(hasJsonNull).isTrue();
        // Check object is JSONObject
        boolean hasJsonObject = false;
        for (Object v : values) {
            if (v instanceof JSONObject) {
                hasJsonObject = true;
                break;
            }
        }
        then(hasJsonObject).isTrue();
    }

    @Test
    public void values_with_specific_args_returns_in_order() {
        JSONObject inner = new JSONObject("""
        {
            "arg1": "first",
            "arg2": "second",
            "arg3": "third"
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values("arg2", "arg1", "arg3");

        then(result).containsExactly("second", "first", "third");
    }

    @Test
    public void values_with_single_arg() {
        JSONObject inner = new JSONObject("{\"key\": \"value\"}");
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values("key");

        then(result).containsExactly("value");
    }

    @Test
    public void values_with_empty_varargs_returns_empty_array() {
        JSONObject inner = new JSONObject("{\"key\": \"value\"}");
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values(new String[0]);

        then(result).isEmpty();
    }

    @Test
    public void values_converts_json_array_to_list() {
        JSONObject inner = new JSONObject("""
        {
            "strings": ["one", "two"],
            "numbers": [1, 2, 3],
            "mixed": ["a", 1, true]
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values("strings", "numbers", "mixed");

        then(result[0]).isEqualTo(List.of("one", "two"));
        then(result[1]).isEqualTo(List.of(1, 2, 3));
        then(result[2]).isEqualTo(List.of("a", 1, true));
    }

    @Test
    public void values_converts_json_null_to_java_null() {
        JSONObject inner = new JSONObject("""
        {
            "explicitNull": null,
            "missing": "value"
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values("explicitNull", "missing", "notPresent");

        then(result[0]).isNull();
        then(result[1]).isEqualTo("value");
        then(result[2]).isNull();
    }

    @Test
    public void values_handles_various_json_types() {
        JSONObject inner = new JSONObject("""
        {
            "stringVal": "text",
            "intVal": 123,
            "longVal": 9223372036854775807,
            "doubleVal": 3.14,
            "booleanVal": false,
            "objectVal": {"a": 1},
            "arrayVal": [1, 2],
            "nullVal": null
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("testTool", inner);

        Object[] result = o.values("stringVal", "intVal", "longVal", "doubleVal", "booleanVal", "objectVal", "arrayVal", "nullVal");

        then(result[0]).isEqualTo("text");
        then(result[1]).isEqualTo(123);
        then(result[2]).isEqualTo(9223372036854775807L);
        then(result[3]).isInstanceOf(Number.class); // JSON stores as BigDecimal
        then(((Number) result[3]).doubleValue()).isEqualTo(3.14);
        then(result[4]).isEqualTo(false);
        then(result[5]).isInstanceOf(JSONObject.class);
        then(result[6]).isEqualTo(List.of(1, 2));
        then(result[7]).isNull();
    }

    @Test
    public void arguments_returns_null_for_missing_parameters() {
        JSONObject inner = new JSONObject("""
        {
            "argOne": "valueOne"
        }
        """);
        InvocationJSONObject o = new InvocationJSONObject("anotherTool", inner);
        then(o.values("argOne", "argTwo")).containsExactly("valueOne", null);
    }

    @Test
    public void throws_when_arguments_null() {
        thenThrownBy(() -> {
            new InvocationJSONObject("aTool", (JSONObject) null);
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void throws_when_name_is_blank() {
        thenThrownBy(() -> {
            new InvocationJSONObject("", new JSONObject());
        }).isInstanceOf(IllegalArgumentException.class);

        thenThrownBy(() -> {
            new InvocationJSONObject("   ", new JSONObject());
        }).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    public void record_components_accessible() {
        JSONObject inner = new JSONObject("{\"key\": \"value\"}");
        InvocationJSONObject o = new InvocationJSONObject("toolName", inner);

        then(o.name).isEqualTo("toolName");
        then(o.arguments).isEqualTo(inner);
    }

    @Test
    public void equality_and_hashcode() {
        JSONObject inner = new JSONObject("{\"key\": \"value\"}");
        InvocationJSONObject o1 = new InvocationJSONObject("tool", inner);
        InvocationJSONObject o2 = new InvocationJSONObject("tool", inner);
        InvocationJSONObject o3 = new InvocationJSONObject("other", inner);

        then(o1).isEqualTo(o2);
        then(o1.hashCode()).isEqualTo(o2.hashCode());
        then(o1).isNotEqualTo(o3);
    }

    @Test
    public void toString_contains_name_and_arguments() {
        JSONObject inner = new JSONObject("{\"arg\": \"value\"}");
        InvocationJSONObject o = new InvocationJSONObject("myTool", inner);

        String toString = o.toString();

        then(toString).contains("myTool");
        then(toString).contains("arg");
        then(toString).contains("value");
    }
}