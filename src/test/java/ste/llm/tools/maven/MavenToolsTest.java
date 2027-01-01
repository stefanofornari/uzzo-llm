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

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ste.llm.tools.ToolPolicy;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.ToolPolicy.Policy.INTERACTIVE;

class MavenToolsTest {

    /** Fake Maven: prints working directory and one argument per line, then exits with $EXIT (default 0). */
    private static final String FAKE = """
        #!/bin/sh
        echo "%s in $(pwd)"
        for a in "$@"; do echo "arg:$a"; done
        echo "err:%s" >&2
        exit ${FAKE_EXIT:-%d}
        """;

    private static Path script(final Path dir, final String name, final int exit) throws IOException {
        Files.createDirectories(dir);
        final Path p = dir.resolve(name);
        Files.writeString(p, FAKE.formatted(name, name, exit));
        Files.setPosixFilePermissions(p, PosixFilePermissions.fromString("rwxr-xr-x"));
        return p;
    }

    private static MavenTools tools(final Path base, final String path) throws IOException {
        return new MavenTools(base) {
            @Override
            protected String path() {
                return path;
            }
        };
    }

    @Test
    void mvn_uses_maven_wrapper_with_exact_arguments(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));
        script(base, "mvnw", 0);

        final MavenResult result = tools(base, "").mvn(List.of("clean", "test"));

        then(result.exitCode()).isZero();
        then(result.stdout()).contains("mvnw in " + base.toRealPath())
            .contains("arg:clean\narg:test\n");
        then(result.stderr()).contains("err:mvnw");
    }

    @Test
    void mvn_falls_back_to_mvn_on_path(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));
        final Path bin = tmp.resolve("bin");
        script(bin, "mvn", 0);

        final MavenResult result = tools(base, tmp.resolve("none") + ":" + bin).mvn(List.of("package"));

        then(result.exitCode()).isZero();
        then(result.stdout()).contains("mvn in " + base.toRealPath()).contains("arg:package");
    }

    @Test
    void mvn_returns_exit_code_of_failed_build(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));
        script(base, "mvnw", 1);

        final MavenResult result = tools(base, "").mvn(List.of("test"));

        then(result.exitCode()).isEqualTo(1);
        then(result.stderr()).contains("err:mvnw");
    }

    @Test
    void arguments_are_not_interpreted_by_a_shell(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));
        script(base, "mvnw", 0);
        Files.writeString(base.resolve("x"), "keep");

        final MavenResult result = tools(base, "").mvn(List.of("test; rm -rf x", "$HOME"));

        then(result.stdout()).contains("arg:test; rm -rf x\n").contains("arg:$HOME\n");
        then(base.resolve("x")).exists();
    }

    @Test
    void maven_not_found(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));

        final MavenResult result = tools(base, tmp.resolve("bin").toString()).mvn(List.of("test"));

        then(result.exitCode()).isNotZero();
        then(result.stderr()).contains("Maven not found");
    }

    @Test
    void null_arguments_run_maven_without_arguments(@TempDir Path tmp) throws Exception {
        final Path base = Files.createDirectories(tmp.resolve("project"));
        script(base, "mvnw", 0);

        final MavenResult result = tools(base, "").mvn(null);

        then(result.exitCode()).isZero();
        then(result.stdout()).doesNotContain("arg:");
    }

    @Test
    void mvn_requires_a_grant() throws Exception {
        then(MavenTools.class.getMethod("mvn", List.class).getAnnotation(ToolPolicy.class).value())
            .isEqualTo(INTERACTIVE);
    }
}
