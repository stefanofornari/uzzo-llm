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

package ste.llm.tools.jgit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.eclipse.jgit.util.FS;
import org.eclipse.jgit.util.SystemReader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

/**
 * Base class for git tests: isolates them from the user and system git
 * configuration and provides helpers to prepare repositories.
 */
abstract class GitTestSupport {

    static final PersonIdent AUTHOR = new PersonIdent("Test", "test@example.com");

    @TempDir
    Path tmp;

    private SystemReader original;

    @BeforeEach
    void isolate_git_configuration() throws IOException {
        original = SystemReader.getInstance();
        final Path home = Files.createDirectories(tmp.resolve("home"));
        SystemReader.setInstance(new SystemReader.Delegate(original) {
            @Override
            public FileBasedConfig openUserConfig(final Config parent, final FS fs) {
                return new FileBasedConfig(parent, home.resolve("user").toFile(), fs);
            }
            @Override
            public FileBasedConfig openSystemConfig(final Config parent, final FS fs) {
                return new FileBasedConfig(parent, home.resolve("system").toFile(), fs);
            }
            @Override
            public FileBasedConfig openJGitConfig(final Config parent, final FS fs) {
                return new FileBasedConfig(parent, home.resolve("jgit").toFile(), fs);
            }
        });
    }

    @AfterEach
    void restore_git_configuration() {
        SystemReader.setInstance(original);
    }

    Git newRepository(final String name) throws Exception {
        return Git.init().setDirectory(tmp.resolve(name).toFile()).setInitialBranch("main").call();
    }

    void write(final Git git, final String file, final String content) throws IOException {
        final Path path = workTree(git).resolve(file);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    String read(final Git git, final String file) throws IOException {
        return Files.readString(workTree(git).resolve(file));
    }

    Path workTree(final Git git) {
        return git.getRepository().getWorkTree().toPath();
    }

    RevCommit commit(final Git git, final String file, final String content) throws Exception {
        write(git, file, content);
        git.add().addFilepattern(file).call();
        return git.commit().setMessage("change " + file).setAuthor(AUTHOR)
            .setCommitter(AUTHOR).setSign(false).call();
    }

    void config(final Git git, final String section, final String subsection,
                final String name, final String value) throws IOException {
        git.getRepository().getConfig().setString(section, subsection, name, value);
        git.getRepository().getConfig().save();
    }
}
