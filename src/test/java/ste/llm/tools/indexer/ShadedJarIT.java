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
package ste.llm.tools.indexer;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.BDDAssertions.then;

/**
 * Runs against the shaded jar built by the package phase (integration test).
 */
class ShadedJarIT {

    private static final Path JAR = Path.of("target").resolve(
        System.getProperty("shaded.jar", "uzzo-llm-0.0.1-SNAPSHOT-all.jar")
    );

    @Test
    void indexer_and_other_tools_work_from_the_shaded_jar_alone() throws Exception {
        final String out = run();

        then(out).contains("SEARCH [").contains("src/Billing.java");
        then(out).contains("READ true").contains("SHELL hello").contains("GIT true");
    }

    @Test
    void lucene_services_are_merged() throws Exception {
        final Set<String> expected = new HashSet<>();
        for (final String entry: System.getProperty("java.class.path").split(File.pathSeparator)) {
            if (!entry.contains("lucene-") || !entry.endsWith(".jar")) {
                continue;
            }
            try (JarFile lucene = new JarFile(entry)) {
                for (final JarEntry e: java.util.Collections.list(lucene.entries())) {
                    if (e.getName().startsWith("META-INF/services/") && !e.isDirectory()) {
                        for (final String provider: providers(lucene.getInputStream(e).readAllBytes())) {
                            expected.add(e.getName() + " " + provider);
                        }
                    }
                }
            }
        }
        then(expected).isNotEmpty();

        final Set<String> merged = new HashSet<>();
        try (JarFile shaded = new JarFile(JAR.toFile())) {
            for (final JarEntry e: java.util.Collections.list(shaded.entries())) {
                if (e.getName().startsWith("META-INF/services/") && !e.isDirectory()) {
                    for (final String provider: providers(shaded.getInputStream(e).readAllBytes())) {
                        merged.add(e.getName() + " " + provider);
                    }
                }
            }
        }
        then(merged).containsAll(expected);
    }

    private static List<String> providers(final byte[] content) {
        return new String(content, java.nio.charset.StandardCharsets.UTF_8).lines()
            .map(l -> l.contains("#") ? l.substring(0, l.indexOf('#')) : l)
            .map(String::strip).filter(l -> !l.isEmpty()).toList();
    }

    private String run() throws Exception {
        final Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        final String classpath = JAR.toAbsolutePath() + File.pathSeparator
                               + Path.of("target", "test-classes").toAbsolutePath();
        final Process p = new ProcessBuilder(
            java.toString(), "-cp", classpath, ShadedJarCheck.class.getName()
        ).redirectErrorStream(true).start();
        final String out = new String(p.getInputStream().readAllBytes());
        then(p.waitFor()).as(out).isZero();
        return out;
    }
}
