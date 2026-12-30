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

import dev.langchain4j.agent.tool.Tool;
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

    private static final String[] COMMANDS = {
        "cat", "cd", "cut", "echo", "find", "grep", "head", "ls", "mv",
        "sed", "sort", "tail", "uniq", "wc", "xargs"
    };

    @Test
    void tool_description_lists_available_commands_and_syntax_limits() throws Exception {
        final String description = String.join(" ",
            ShellTools.class.getMethod("execute", String.class).getAnnotation(Tool.class).value()
        );

        then(description).contains(COMMANDS).contains("only").contains("|").contains(";", "&&", ">")
            .contains("mv supports", "--paths", "cannot be used in a pipeline");
    }

    @Test
    void unsupported_command_error_lists_available_commands(@TempDir Path tempDir) throws Exception {
        final ShellResult result = new ShellTools(tempDir).execute("rm a.txt");

        then(result.exitCode()).isNotZero();
        then(result.stderr()).startsWith("unsupported command: rm").contains(COMMANDS);
    }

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
    void execute_mv_renames_a_file(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "hello");

        ShellResult result = new ShellTools(tempDir).execute("mv a.txt b.txt");

        then(result.exitCode()).isEqualTo(0);
        then(tempDir.resolve("a.txt")).doesNotExist();
        then(tempDir.resolve("b.txt")).hasContent("hello");
    }

    @Test
    void execute_mv_moves_several_files_into_a_directory(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");
        Files.createDirectory(tempDir.resolve("sub"));

        ShellResult result = new ShellTools(tempDir).execute("mv a.txt b.txt sub");

        then(result.exitCode()).isEqualTo(0);
        then(tempDir.resolve("sub/a.txt")).hasContent("a");
        then(tempDir.resolve("sub/b.txt")).hasContent("b");
    }

    @Test
    void execute_mv_moves_a_directory_and_overwrites_a_file(@TempDir Path tempDir) throws Exception {
        Files.createDirectory(tempDir.resolve("d"));
        Files.writeString(tempDir.resolve("d/f.txt"), "f");
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");

        ShellTools tools = new ShellTools(tempDir);

        then(tools.execute("mv d e").exitCode()).isEqualTo(0);
        then(tempDir.resolve("e/f.txt")).hasContent("f");
        then(tools.execute("mv a.txt b.txt").exitCode()).isEqualTo(0);
        then(tempDir.resolve("b.txt")).hasContent("a");
    }

    @Test
    void execute_mv_expands_wildcards_in_sources(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");
        Files.writeString(tempDir.resolve("c.md"), "c");
        Files.createDirectory(tempDir.resolve("sub"));

        final ShellResult result = new ShellTools(tempDir).execute("mv *.txt sub");

        then(result.exitCode()).isEqualTo(0);
        then(tempDir.resolve("sub/a.txt")).hasContent("a");
        then(tempDir.resolve("sub/b.txt")).hasContent("b");
        then(tempDir.resolve("c.md")).exists();
    }

    @Test
    void execute_mv_supports_options(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");
        Files.writeString(tempDir.resolve("c.txt"), "c");
        Files.createDirectory(tempDir.resolve("sub"));
        final ShellTools tools = new ShellTools(tempDir);

        then(tools.execute("mv -n a.txt b.txt").exitCode()).isEqualTo(0);
        then(tempDir.resolve("a.txt")).hasContent("a");
        then(tempDir.resolve("b.txt")).hasContent("b");

        final ShellResult verbose = tools.execute("mv -bv --suffix .bak --paths a.txt b.txt");
        then(verbose.exitCode()).isEqualTo(0);
        then(verbose.stdout()).contains("renamed 'a.txt' -> 'b.txt'");
        then(tempDir.resolve("b.txt")).hasContent("a");
        then(tempDir.resolve("b.txt.bak")).hasContent("b");

        then(tools.execute("mv --targetDirectory sub --paths b.txt c.txt").exitCode()).isEqualTo(0);
        then(tempDir.resolve("sub/b.txt")).hasContent("a");
        then(tempDir.resolve("sub/c.txt")).hasContent("c");
    }

    @Test
    void execute_mv_in_a_pipeline_fails(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");

        final ShellResult result = new ShellTools(tempDir).execute("echo a.txt | mv x.txt");

        then(result.exitCode()).isNotZero();
        then(tempDir.resolve("a.txt")).exists();
        then(tempDir.resolve("x.txt")).doesNotExist();
    }

    @Test
    void execute_mv_errors_leave_files_untouched(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");
        Files.writeString(tempDir.resolve("c.txt"), "c");
        ShellTools tools = new ShellTools(tempDir);

        then(tools.execute("mv missing.txt x.txt").exitCode()).isNotEqualTo(0);
        then(tools.execute("mv a.txt b.txt c.txt").exitCode()).isNotEqualTo(0);
        then(tools.execute("mv a.txt nodir/x.txt").exitCode()).isNotEqualTo(0);
        then(tools.execute("mv a.txt").exitCode()).isNotEqualTo(0);
        then(tools.execute("mv -x a.txt x.txt").exitCode()).isNotEqualTo(0);
        then(tools.execute("mv -bn a.txt b.txt").exitCode()).isNotEqualTo(0);

        then(tempDir.resolve("a.txt")).hasContent("a");
        then(tempDir.resolve("b.txt")).hasContent("b");
        then(tempDir.resolve("c.txt")).hasContent("c");
    }

    @Test
    void execute_mv_rejects_paths_outside_the_base_directory(@TempDir Path tempDir) throws Exception {
        Path base = Files.createDirectory(tempDir.resolve("base"));
        Files.writeString(base.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("x.txt"), "x");
        ShellTools tools = new ShellTools(base);

        then(tools.execute("mv a.txt ../a.txt").stderr()).contains("outside the project folder");
        then(tools.execute("mv ../x.txt x2.txt").stderr()).contains("outside the project folder");
        then(tools.execute("mv ../*.txt .").stderr()).contains("outside the project folder");
        then(tools.execute("mv --targetDirectory .. --paths a.txt").stderr()).contains("outside the project folder");
        then(tools.execute("mv -b --suffix /../../x a.txt a2.txt").stderr()).contains("outside the project folder");

        then(base.resolve("a.txt")).exists();
        then(tempDir.resolve("a.txt")).doesNotExist();
        then(tempDir.resolve("x.txt")).exists();
    }

    @Test
    void execute_unknown_command_rejected(@TempDir Path tempDir) throws Exception {
        ShellTools tools = new ShellTools(tempDir);
        ShellResult result = tools.execute("nonexistentcmd");

        then(result.stderr()).contains("unsupported command");
        then(result.exitCode()).isNotEqualTo(0);
    }

    @Test
    void execute_two_command_pipeline(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "apple\nbanana\ncherry\ndate");

        final ShellResult result = new ShellTools(tempDir).execute("cat data.txt | grep a");

        then(result.stdout()).isEqualTo("apple\nbanana\ndate");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_three_command_pipeline(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "date\ncherry\nbanana\napple");

        final ShellResult result = new ShellTools(tempDir).execute("cat data.txt | grep a | sort");

        then(result.stdout()).isEqualTo("apple\nbanana\ndate");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_pipeline_with_sort_and_uniq(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "apple\napple\nbanana\napple\ncherry");

        final ShellResult result = new ShellTools(tempDir).execute("cat data.txt | sort | uniq");

        then(result.stdout()).isEqualTo("apple\nbanana\ncherry");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_quoted_pipe_is_a_literal_argument(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("data.txt"), "a|b\nab");

        final ShellTools tools = new ShellTools(tempDir);

        for (final String command : new String[] {"cat data.txt | grep -F 'a|b'", "cat data.txt | grep -F \"a|b\""}) {
            final ShellResult result = tools.execute(command);
            then(result.stdout()).as(command).isEqualTo("a|b");
            then(result.exitCode()).as(command).isEqualTo(0);
        }
    }

    @Test
    void execute_pipeline_with_xargs(@TempDir Path tempDir) throws Exception {
        Files.writeString(tempDir.resolve("a.txt"), "a");
        Files.writeString(tempDir.resolve("b.txt"), "b");

        final ShellResult result = new ShellTools(tempDir).execute("ls *.txt | xargs cat");

        then(result.stdout()).contains("a").contains("b");
        then(result.exitCode()).isEqualTo(0);
    }

    @Test
    void execute_unsupported_syntax_is_rejected(@TempDir Path tempDir) throws Exception {
        final ShellTools tools = new ShellTools(tempDir);

        for (final String command : new String[] {
            "echo hello; echo world", "echo hello && echo world", "echo hello > out.txt", "echo $(date)"
        }) {
            final ShellResult result = tools.execute(command);
            then(result.stderr()).as(command).contains("unsupported syntax");
            then(result.exitCode()).as(command).isNotZero();
            then(result.stdout()).as(command).isEmpty();
        }
        then(tools.execute("cat out.txt").exitCode()).isNotZero();
        Files.writeString(tempDir.resolve("data.txt"), "hello\nworld");
        then(tools.execute("cat data.txt | grep hello").stdout()).isEqualTo("hello");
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