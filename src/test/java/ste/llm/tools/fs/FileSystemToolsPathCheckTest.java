package ste.llm.tools.fs;

import dev.langchain4j.exception.ToolExecutionException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

/** The application decides which paths FileSystemTools may use (fs/US-000044). */
class FileSystemToolsPathCheckTest {

    @TempDir
    Path project;

    @TempDir
    Path outside;

    @Test
    void by_default_a_path_outside_the_project_is_refused() throws Exception {
        final Path file = Files.writeString(outside.resolve("out.txt"), "outside");

        thenThrownBy(() -> new FileSystemTools(project).readFile(file.toString()))
            .isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void a_function_that_accepts_everything_allows_a_path_outside_the_project() throws Exception {
        final Path file = Files.writeString(outside.resolve("out.txt"), "outside");

        then(new FileSystemTools(project, path -> true).readFile(file.toString())).isEqualTo("outside");
    }

    @Test
    void the_function_can_refuse_a_path_inside_the_project() throws Exception {
        Files.createDirectories(project.resolve("config"));
        Files.writeString(project.resolve("config/app.secret"), "secret");
        final FileSystemTools tools = new FileSystemTools(project, path -> !path.toString().endsWith(".secret"));

        thenThrownBy(() -> tools.readFile("config/app.secret")).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void the_function_gets_the_absolute_normalized_path() throws Exception {
        Files.createDirectories(project.resolve("src"));
        Files.writeString(project.resolve("src/Main.java"), "class Main {}");
        final List<Path> checked = new ArrayList<>();
        final FileSystemTools tools = new FileSystemTools(project, path -> checked.add(path));

        tools.readFile("src/../src/Main.java");

        then(checked).containsExactly(project.toRealPath().resolve("src/Main.java"));
    }

    @Test
    void every_tool_uses_the_function() throws Exception {
        Files.writeString(project.resolve("a.txt"), "a");
        Files.createDirectories(project.resolve("dir"));
        final Predicate<Path> nothing = path -> false;
        final FileSystemTools tools = new FileSystemTools(project, nothing);

        thenThrownBy(() -> tools.readFile("a.txt")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.findFiles("dir", "")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.searchInFile("a.txt", "a")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.createFile("b.txt", "b")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.deleteFile("a.txt")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.listFilesInDirectory("dir")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.createDirectory("new")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.deleteDirectory("dir")).isInstanceOf(ToolExecutionException.class);
        then(project.resolve("a.txt")).exists();
        then(project.resolve("dir")).exists();
        then(project.resolve("b.txt")).doesNotExist();
        then(project.resolve("new")).doesNotExist();
    }

    @Test
    void a_null_function_is_refused() {
        thenThrownBy(() -> new FileSystemTools(project, null))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("validPath");
    }
}
