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

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class InputTool implements ste.llm.tools.Tool {

    @Tool("Prompts the user for input and returns the entered value")
    public String input(@P("The prompt to display to the user") String prompt) {
        System.out.println(prompt);
        System.out.flush();
        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
            String line = reader.readLine();
            return line != null ? line : "(no name provided)";
        } catch (IOException e) {
            return "(no name provided)";
        }
    }
}
