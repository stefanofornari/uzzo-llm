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

package ste.llm.tools.maven;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import ste.llm.tools.AbstractTool;
import ste.llm.tools.ResourceType;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import ste.llm.tools.ToolPolicy;
import static ste.llm.tools.ToolPolicy.Policy.INTERACTIVE;

/**
 * Runs Maven in the base directory with the arguments given by the AI.
 * <p>
 * <b>Broad access.</b> Running Maven means running arbitrary code (plugins,
 * extensions, tests and anything they start), which a sandbox is unlikely to
 * restrict usefully. For this reason {@link #mvn(List)} is
 * {@code INTERACTIVE}: the host application is expected to ask the user for
 * a grant, decide how to sandbox the call and log it.
 * <p>
 * Maven runs as a child process with the base directory as working
 * directory: {@code mvnw} in the base directory if present, otherwise
 * {@code mvn} from the {@code PATH}. Arguments are passed as is, without a
 * shell. The call waits until Maven ends.
 * <p>
 * Declared resources: the {@code JVM} operation {@code processes} (starting
 * the Maven child process) and the variable {@code PATH} (to find
 * {@code mvn}). What the build does is not declared.
 */
@ToolResources({
    // the error output is read with CompletableFuture.supplyAsync: the JDK common ForkJoinPool then creates a
    // worker that overrides and sets its context class loader
    @ToolResource(type = ResourceType.JVM, names = {
        "processes", "enableContextClassLoaderOverride", "setContextClassLoader"
    }),
    @ToolResource(type = ResourceType.VARIABLES, names = {"PATH"})
})
public class MavenTools extends AbstractTool {

    /** Exit code returned when Maven cannot be found, as a shell does. */
    static final int NOT_FOUND = 127;

    /**
     * Creates a new MavenTools running Maven in the given base directory.
     *
     * @param baseDir the project base directory
     * @throws IOException if the base directory is invalid
     */
    public MavenTools(final Path baseDir) throws IOException {
        super(baseDir);
    }

    /**
     * Runs Maven with the given arguments.
     *
     * @param arguments the Maven arguments, each passed as is; may be null or empty
     * @return stdout, stderr and exit code of the build
     */
    @Tool(name = "Maven", value = {
        "Run Maven in the project directory with the given arguments, e.g. [\"clean\", \"test\", \"-Dtest=FooTest\"].",
        "Uses the project Maven wrapper (mvnw) if present, otherwise mvn.",
        "Each argument is passed as is, without a shell: no expansion, ';', '&&', pipes or redirection.",
        "Returns stdout, stderr and the exit code (non-zero if the build fails). Waits until the build ends."
    })
    @ToolPolicy(INTERACTIVE)
    public MavenResult mvn(
        @P(value = "Maven arguments: goals, phases, options and properties", required = false)
        final List<String> arguments
    ) {
        final List<String> args = (arguments == null) ? List.of() : List.copyOf(arguments);
        progress("🛠 Running Maven " + String.join(" ", args));

        final Optional<Path> maven = maven();
        if (maven.isEmpty()) {
            return new MavenResult("",
                "Maven not found: no executable mvnw in the project directory and no mvn on the PATH",
                NOT_FOUND);
        }

        final List<String> command = new ArrayList<>();
        command.add(maven.get().toString());
        command.addAll(args);

        final Process process;
        try {
            process = new ProcessBuilder(command).directory(basepath.toFile()).start();
        } catch (IOException x) {
            return new MavenResult("", "unable to start Maven: " + x.getMessage(), NOT_FOUND);
        }
        try {
            process.getOutputStream().close();
            final CompletableFuture<String> stderr = CompletableFuture.supplyAsync(() -> read(process.getErrorStream()));
            final String stdout = read(process.getInputStream());
            final int exitCode = process.waitFor();
            return new MavenResult(stdout, stderr.join(), exitCode);
        } catch (InterruptedException x) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            return new MavenResult("", "Maven interrupted", 130);
        } catch (IOException | UncheckedIOException x) {
            process.destroyForcibly();
            return new MavenResult("", "error reading Maven output: " + x.getMessage(), 1);
        }
    }

    private static String read(final InputStream in) {
        try (in) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException x) {
            throw new UncheckedIOException(x);
        }
    }

    /**
     * The value of the {@code PATH} used to find {@code mvn}.
     *
     * @return the PATH, never null
     */
    protected String path() {
        final String path = System.getenv("PATH");
        return (path == null) ? "" : path;
    }

    private Optional<Path> maven() {
        final Path wrapper = basepath.resolve("mvnw");
        if (Files.isRegularFile(wrapper) && Files.isExecutable(wrapper)) {
            return Optional.of(wrapper);
        }
        for (final String dir : path().split(File.pathSeparator)) {
            if (dir.isBlank()) {
                continue;
            }
            final Path mvn = Path.of(dir).resolve("mvn");
            if (Files.isRegularFile(mvn) && Files.isExecutable(mvn)) {
                return Optional.of(mvn);
            }
        }
        return Optional.empty();
    }
}
