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

package ste.llm.tools.unix4j;

import dev.langchain4j.exception.ToolExecutionException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class ShellToolsTest {

    @Test
    void execute_cat_reads_file(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("hello.txt"), "hello world");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("cat hello.txt");

        then(result.stdout()).isEqualTo("hello world");
        then(result.exitCode()).isEqualTo(0);
        then(result.stderr()).isEmpty();
        then(result.truncated()).isFalse();
        then(result.totalStdoutSize()).isEqualTo(11);
    }

    @Test
    void execute_ls_lists_directory(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");
        Files.createDirectory(tempDir.resolve("subdir"));

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("ls");

        then(result.stdout()).contains("a.txt");
        then(result.stdout()).contains("b.txt");
        then(result.stdout()).contains("subdir/");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_ls_all_without_path_is_same_as_ls_dot(@TempDir Path tempDir) throws Exception {
        final Path base = Files.createDirectory(tempDir.resolve("base"));
        Files.writeString(base.resolve("a.txt"), "a");
        Files.createDirectory(base.resolve("subdir"));
        Files.setPosixFilePermissions(base, PosixFilePermissions.fromString("rwx------"));
        Files.setPosixFilePermissions(tempDir, PosixFilePermissions.fromString("rwxr-xr-x"));

        ShellTools tools = new ShellTools(base);

        for (String options : new String[] {" -a", " -la"}) {
            then(tools.execute("ls" + options).stdout())
                .as("ls%s", options)
                .isEqualTo(tools.execute("ls" + options + " .").stdout());
        }
        // ".." must not leak the parent of the base directory
        then(tools.execute("ls -la").stdout().split("\n")[2]).startsWith("drwx------").endsWith("..");
    }

    @Test
    void execute_grep_searches_file(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "apple\nbanana\ncherry");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("grep a data.txt");

        then(result.stdout()).contains("apple");
        then(result.stdout()).contains("banana");
        then(result.stdout()).doesNotContain("cherry");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_sed_transforms_content(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "hello world");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("sed 's/world/universe/' data.txt");

        then(result.stdout()).isEqualTo("hello universe");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_sort_sorts_lines(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "cherry\napple\nbanana");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("sort data.txt");

        then(result.stdout()).isEqualTo("apple\nbanana\ncherry");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_wc_counts_lines_words_chars(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "hello world\nfoo bar");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("wc data.txt");

        then(result.stdout()).contains("2");
        then(result.stdout()).contains("4");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_cut_extracts_fields(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "a:b:c\nd:e:f");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("cut -d: -f2 data.txt");

        then(result.stdout()).isEqualTo("b\ne");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_find_finds_files(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.createDirectory(tempDir.resolve("sub"));
        Files.writeString(tempDir.resolve("sub/b.txt"), "b");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("find . -name '*.txt'");

        then(result.stdout()).contains("a.txt");
        then(result.stdout()).contains("sub/b.txt");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_head_shows_first_lines(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "1\n2\n3\n4\n5");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("head -n 3 data.txt");

        then(result.stdout()).isEqualTo("1\n2\n3");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_tail_shows_last_lines(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "1\n2\n3\n4\n5");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("tail -n 2 data.txt");

        then(result.stdout()).isEqualTo("4\n5");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_echo_outputs_text(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("echo hello");

        then(result.stdout()).isEqualTo("hello");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_unsupported_syntax_semicolon_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("echo hello; echo world");

        then(result.stderr()).contains("unsupported syntax");
        then(result.exitCode()).isNotEqualTo(0);
        then(result.stdout()).isEmpty();
    }

    @Test
    void execute_unsupported_syntax_and_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("echo hello && echo world");

        then(result.stderr()).contains("unsupported syntax");
        then(result.exitCode()).isNotEqualTo(0);
    }

    @Test
    void execute_unsupported_syntax_redirection_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("echo hello > out.txt");

        then(result.stderr()).contains("unsupported syntax");
        then(result.exitCode()).isNotEqualTo(0);
    }

    @Test
    void execute_unsupported_syntax_command_substitution_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("echo $(date)");

        then(result.stderr()).contains("unsupported syntax");
        then(result.exitCode()).isNotEqualTo(0);
    }

    @Test
    void execute_unknown_command_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("nonexistentcmd");

        then(result.stderr()).contains("unsupported command");
        then(result.exitCode()).isNotEqualTo(0);
    }

    @Test
    void execute_cd_changes_directory_for_pipeline(@TempDir Path tempDir) throws Exception {
        Files.createDirectory(tempDir.resolve("sub"));
        Files.writeString(tempDir.resolve("sub/file.txt"), "content");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("cd sub | cat file.txt");

        then(result.stdout()).isEqualTo("content");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_quoted_arguments_work(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "hello world\nhello there");

        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("grep \"hello world\" data.txt");

        then(result.stdout()).isEqualTo("hello world");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_empty_command_returns_error(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("");

        then(result.stderr()).isEqualTo("empty command");
        then(result.exitCode()).isEqualTo(1);
    }

    @Test
    void execute_truncates_output_at_limit(@TempDir Path tempDir) throws Exception {
        StringBuilder largeContent = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            largeContent.append("line ").append(i).append("\n");
        }
        Files.writeString(tempDir.resolve("large.txt"), largeContent.toString());

        ShellTools tools = new ShellTools(tempDir, 50);
        ShellResult result = tools.execute("cat large.txt");

        then(result.stdout().length()).isLessThanOrEqualTo(50);
        then(result.truncated()).isTrue();
        then(result.totalStdoutSize()).isGreaterThan(50);
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_utf8_not_cut_in_half(@TempDir Path tempDir) throws Exception {
        // 🌍 is 4 bytes in UTF-8
        Files.writeString(tempDir.resolve("emoji.txt"), "hello 🌍 world");

        ShellTools tools = new ShellTools(tempDir, 10);
        ShellResult result = tools.execute("cat emoji.txt");

        // Should not contain partial multi-byte character
        then(result.stdout().getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .as("output should be valid UTF-8")
                .satisfies(bytes -> {
                    // Check no trailing continuation bytes
                    if (bytes.length > 0) {
                        then((bytes[bytes.length - 1] & 0xC0)).isNotEqualTo(0x80);
                    }
                });
        then(result.truncated()).isTrue();
    }

    @Test
    void basedir_is_absolute_real_path(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);

        then(tools.basedir()).isEqualTo(tempDir.toAbsolutePath().toString());
    }
}