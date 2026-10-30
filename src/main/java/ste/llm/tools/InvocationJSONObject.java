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

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import ste.lazyjava.annotation.NonBlank;
import ste.lazyjava.annotation.NonNull;
import static ste.lloop.Loop.on;

/**
 * Object to represent a tool invocation. It basically consists of
 * a name and a list of arguments. Each argument can be a string or an array
 * of strings (for now, more types may be supported in the future).
 * If an error arises while converting the arguments to JSON, it falls back
 * to an execution of the tool "echo" with a proper error message.
 */
public class InvocationJSONObject {

    public final String name;
    public final JSONObject arguments;

    public InvocationJSONObject(final String name) {
        this(name, new JSONObject());
    }

    public InvocationJSONObject(@NonBlank final String name, @NonNull final JSONObject arguments) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name must not be blank");
        }
        if (arguments == null) {
            throw new IllegalArgumentException("arguments must not be null");
        }
        this.name = name;
        this.arguments = arguments;
    }

    public Object[] values() {
        final List values = new ArrayList();
        on(arguments.keys()).loop((key) -> {
            values.add(arguments.get(key));
        });
        return values.toArray();
    }

    public Object[] values(String... args) {
        final Object[] values = new Object[args.length];
        on(args).loop((i, arg) -> {
            values[i] = arguments.opt(arg);
            if (values[i] instanceof JSONArray jarray) {
                values[i] = jarray.toList();
            } else if (values[i] == JSONObject.NULL) {
                values[i] = null;
            }
        });
        return values;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        InvocationJSONObject that = (InvocationJSONObject) obj;
        return name.equals(that.name) && arguments.similar(that.arguments);
    }

    @Override
    public int hashCode() {
        int result = name.hashCode();
        result = 31 * result + arguments.toString().hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "InvocationJSONObject[name=" + name + ", arguments=" + arguments + "]";
    }
}