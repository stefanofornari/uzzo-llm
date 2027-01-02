package ste.llm.tools.fs;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.exception.ToolExecutionException;
import java.lang.reflect.Method;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

/** ReadFile reads a range of lines or of bytes (fs/US-000045). */
class ReadFileRangeTest {

    private static final String FIVE_LINES = "one\ntwo\r\nthree\nfour\nfive\n";

    @TempDir
    Path project;

    private FileSystemTools tools;

    @BeforeEach
    void setUp() throws Exception {
        Files.writeString(project.resolve("five.txt"), FIVE_LINES);
        Files.writeString(project.resolve("letters.txt"), "abcdefghij");
        tools = new FileSystemTools(project);
    }

    @Test
    void the_whole_file_when_no_range_is_given() throws Exception {
        then(tools.readFile("five.txt", null, null, null)).isEqualTo(FIVE_LINES);
    }

    @Test
    void a_range_of_lines_keeps_the_line_terminators() throws Exception {
        then(tools.readFile("five.txt", "lines", 2, 3)).isEqualTo("two\r\nthree\n");
    }

    @Test
    void lines_are_the_default_unit() throws Exception {
        then(tools.readFile("five.txt", null, 4, null)).isEqualTo("four\nfive\n");
    }

    @Test
    void a_range_without_from_starts_at_the_beginning() throws Exception {
        then(tools.readFile("five.txt", "lines", null, 1)).isEqualTo("one\n");
    }

    @Test
    void the_last_line_without_terminator_is_read() throws Exception {
        Files.writeString(project.resolve("open.txt"), "a\nb");

        then(tools.readFile("open.txt", "lines", 2, 2)).isEqualTo("b");
    }

    @Test
    void a_range_of_bytes() throws Exception {
        then(tools.readFile("letters.txt", "bytes", 3, 5)).isEqualTo("cde");
    }

    @Test
    void a_byte_range_is_never_moved_to_a_character_boundary() throws Exception {
        final byte[] content = "aèb".getBytes(Charset.defaultCharset());
        Files.write(project.resolve("accent.txt"), content);

        then(tools.readFile("accent.txt", "bytes", 1, 2))
            .isEqualTo(new String(Arrays.copyOfRange(content, 0, 2), Charset.defaultCharset()));
    }

    @Test
    void a_range_past_the_end_is_cut() throws Exception {
        then(tools.readFile("five.txt", "lines", 4, 100)).isEqualTo("four\nfive\n");
        then(tools.readFile("letters.txt", "bytes", 9, 100)).isEqualTo("ij");
    }

    @Test
    void a_start_past_the_end_is_an_error_that_gives_the_size() {
        thenThrownBy(() -> tools.readFile("five.txt", "lines", 6, null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("from").hasMessageContaining("5 lines");
        thenThrownBy(() -> tools.readFile("letters.txt", "bytes", 11, null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("from").hasMessageContaining("10 bytes");
    }

    @Test
    void the_last_line_and_byte_can_be_the_start() throws Exception {
        then(tools.readFile("five.txt", "lines", 5, null)).isEqualTo("five\n");
        then(tools.readFile("letters.txt", "bytes", 10, null)).isEqualTo("j");
    }

    @Test
    void a_last_line_without_terminator_is_counted() {
        thenThrownBy(() -> {
            Files.writeString(project.resolve("open.txt"), "a\nb");
            tools.readFile("open.txt", "lines", 3, null);
        }).isInstanceOf(ToolExecutionException.class).hasMessageContaining("2 lines");
    }

    @Test
    void an_invalid_range_is_an_error() {
        thenThrownBy(() -> tools.readFile("five.txt", "lines", 5, 2))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("from").hasMessageContaining("to");
    }

    @Test
    void a_value_lower_than_1_is_an_error() {
        thenThrownBy(() -> tools.readFile("five.txt", null, 0, null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("from");
        thenThrownBy(() -> tools.readFile("five.txt", null, null, 0))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("to");
    }

    @Test
    void an_unknown_unit_is_an_error() {
        thenThrownBy(() -> tools.readFile("five.txt", "words", 1, 2))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("unit");
    }

    @Test
    void the_path_check_still_applies() {
        thenThrownBy(() -> tools.readFile("/etc/passwd", "lines", 1, 1)).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void the_range_parameters_are_optional_and_described() throws Exception {
        final Method method = FileSystemTools.class.getMethod("readFile", String.class, String.class, Integer.class, Integer.class);

        then(String.join("\n", method.getAnnotation(Tool.class).value())).contains("1-based").contains("inclusive");
        then(Arrays.stream(method.getParameters()).skip(1).map(p -> p.getAnnotation(P.class).required()))
            .containsOnly(false);
    }
}
