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

package ste.llm.tools.fs;

import dev.langchain4j.exception.ToolExecutionException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.llm.tools.DeclaredResourcesTest;
import ste.llm.tools.ResourceType;
import ste.llm.tools.fs.FileSystemTools;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class FileSystemToolsTest {

    @Test
    void readFile_description_says_the_whole_content_is_returned() throws Exception {
        then(String.join("\n", FileSystemTools.class.getMethod("readFile", String.class, String.class, Integer.class, Integer.class)
            .getAnnotation(dev.langchain4j.agent.tool.Tool.class).value())).contains("full content");
    }

    @Test
    void readFile_returns_content(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("test.txt");
        Files.writeString(file, "hello world");

        FileSystemTools tools = new FileSystemTools(tempDir);
        String content = tools.readFile("test.txt");

        then(content).isEqualTo("hello world");
    }

    @Test
    void readFile_rejects_path_outside_basedir(@TempDir Path tempDir) throws Exception {
        FileSystemTools tools = new FileSystemTools(tempDir);

        thenThrownBy(() -> tools.readFile("/etc/passwd"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void createFile_creates_file_in_basedir(@TempDir Path tempDir) throws Exception {
        FileSystemTools tools = new FileSystemTools(tempDir);
        String result = tools.createFile("newfile.txt", "content");

        then(result).isEqualTo("File created");
        then(Files.readString(tempDir.resolve("newfile.txt"))).isEqualTo("content");
    }

    @Test
    void createFile_rejects_existing_path(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("existing.txt");
        Files.writeString(file, "exists");

        FileSystemTools tools = new FileSystemTools(tempDir);

        thenThrownBy(() -> tools.createFile("existing.txt", "content"))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void deleteFile_removes_file(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("todelete.txt");
        Files.writeString(file, "delete me");

        FileSystemTools tools = new FileSystemTools(tempDir);
        String result = tools.deleteFile("todelete.txt");

        then(result).isEqualTo("File deleted");
        then(Files.exists(file)).isFalse();
    }

    @Test
    void listFilesInDirectory_lists_contents(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.createDirectory(tempDir.resolve("subdir"));

        FileSystemTools tools = new FileSystemTools(tempDir);
        String listing = tools.listFilesInDirectory(".");

        then(listing).contains("a.txt");
        then(listing).contains("subdir/");
    }

    @Test
    void basedir_is_absolute_real_path(@TempDir Path tempDir) throws Exception {
        FileSystemTools tools = new FileSystemTools(tempDir);

        then(tools.basedir()).isEqualTo(tempDir.toAbsolutePath().toString());
    }

    @Test
    public void declares_no_resources() {
        then(DeclaredResourcesTest.declared(FileSystemTools.class, ResourceType.VARIABLES)).isEmpty();
        then(DeclaredResourcesTest.declared(FileSystemTools.class, ResourceType.PROPERTIES)).isEmpty();
        then(DeclaredResourcesTest.declared(FileSystemTools.class, ResourceType.JVM)).isEmpty();
    }
}
