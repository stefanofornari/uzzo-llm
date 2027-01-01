/*
 * Copyright 2026 Uzzo LLM project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package ste.llm.tools.jgit;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import static org.assertj.core.api.BDDAssertions.then;
import static ste.llm.tools.DeclaredResourcesTest.declared;
import static ste.llm.tools.DeclaredResourcesTest.declaredOnClass;
import static ste.llm.tools.ResourceType.JVM;
import static ste.llm.tools.ResourceType.PROPERTIES;
import static ste.llm.tools.ResourceType.VARIABLES;

/**
 * Checks the resources declared by GitTools (see notes.md of US-000020).
 */
public class GitToolsResourcesTest {

    @Test
    public void declares_variables() {
        then(declared(GitTools.class, VARIABLES)).containsExactlyInAnyOrder(
            "GIT_TRACE_PERFORMANCE", "GIT_CONFIG_NOSYSTEM", "XDG_CONFIG_HOME", "PATH",
            "HOME", "HOMEDRIVE", "HOMEPATH", "HOMESHARE", "GIT_HTTP_USER_AGENT",
            "GIT_DIR", "GIT_COMMON_DIR", "GIT_OBJECT_DIRECTORY", "GIT_ALTERNATE_OBJECT_DIRECTORIES",
            "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_CEILING_DIRECTORIES",
            "GIT_AUTHOR_NAME", "GIT_AUTHOR_EMAIL", "GIT_COMMITTER_NAME", "GIT_COMMITTER_EMAIL"
        );
    }

    @Test
    public void declares_properties() {
        then(declared(GitTools.class, PROPERTIES)).containsExactlyInAnyOrder(
            "user.home", "os.name", "java.vendor", "java.version", "native.encoding",
            "REVWALK_USE_PRIORITY_QUEUE", "org.eclipse.jgit.util.sha1.implementation",
            "org.eclipse.jgit.util.sha1.detectCollision", "jgit.fs.debug",
            "java.library.path", "jgit.usecygpath", "http.maxRedirects", "https.protocols"
        );
    }

    @Test
    public void declares_shutdown_hooks_at_class_level() {
        then(declaredOnClass(GitTools.class, JVM))
            .containsExactlyInAnyOrder("shutdownHooks", "enableContextClassLoaderOverride", "setContextClassLoader");
        for (final Method m : GitTools.class.getDeclaredMethods()) {
            final ToolResources r = m.getAnnotation(ToolResources.class);
            if (r != null) {
                then(Arrays.stream(r.value()).map(ToolResource::type)).as(m.getName()).doesNotContain(JVM);
            }
        }
    }

    @Test
    public void declares_http_resources_on_network_operations_only() {
        for (final String name : new String[] {"fetch", "pull", "push"}) {
            final Method m = Arrays.stream(GitTools.class.getDeclaredMethods())
                .filter(x -> x.getName().equals(name) && x.isAnnotationPresent(dev.langchain4j.agent.tool.Tool.class))
                .findFirst().orElseThrow();
            then(m.getAnnotation(ToolResources.class)).as(name).isNotNull();
        }
        then(declaredOnClass(GitTools.class, VARIABLES)).doesNotContain("GIT_HTTP_USER_AGENT");
        then(declaredOnClass(GitTools.class, PROPERTIES)).doesNotContain("http.maxRedirects", "https.protocols");
    }

    @Test
    public void declares_repository_location_variables_on_init_only() throws Exception {
        final Method init = GitTools.class.getDeclaredMethod("init", String.class);
        then(init.getAnnotation(ToolResources.class)).isNotNull();
        then(declaredOnClass(GitTools.class, VARIABLES))
            .doesNotContain("GIT_DIR", "GIT_COMMON_DIR", "GIT_OBJECT_DIRECTORY", "GIT_WORK_TREE");
    }

    @Test
    public void declares_identity_variables_on_commit_only() throws Exception {
        final Method commit = GitTools.class.getDeclaredMethod("commit", String.class);
        then(commit.getAnnotation(ToolResources.class)).isNotNull();
        then(declaredOnClass(GitTools.class, VARIABLES))
            .doesNotContain("GIT_AUTHOR_NAME", "GIT_AUTHOR_EMAIL", "GIT_COMMITTER_NAME", "GIT_COMMITTER_EMAIL");
    }

    @Test
    public void does_not_replace_the_system_reader() throws Exception {
        then(Files.readString(Path.of("src/main/java/ste/llm/tools/jgit/GitTools.java")))
            .doesNotContain("SystemReader");
    }
}
