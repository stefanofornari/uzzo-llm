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

package ste.llm.tools;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import org.eclipse.jgit.api.errors.InvalidRefNameException;
import org.eclipse.jgit.errors.ConfigInvalidException;
import org.eclipse.jgit.internal.storage.file.FileRepository;
import org.eclipse.jgit.lib.Config;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.storage.file.FileBasedConfig;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.transport.HttpConfig.HttpRedirectMode;
import org.eclipse.jgit.util.FS;
import org.eclipse.jgit.util.FS_POSIX;
import org.eclipse.jgit.util.FS_Win32;
import org.eclipse.jgit.util.ProcessResult;

/**
 * A JGit repository that never runs commands on behalf of the repository or of
 * the git configuration, never follows HTTP redirects and always verifies TLS
 * certificates:
 * <ul>
 * <li>external filters are not visible in the configuration;</li>
 * <li>hooks are never found nor run;</li>
 * <li>as a safety net, the file system refuses to run anything in a shell;</li>
 * <li>{@code http.followRedirects} is always false;</li>
 * <li>{@code http.sslVerify} is always true.</li>
 * </ul>
 */
class SandboxedRepository extends FileRepository {

    private FileBasedConfig config; // not initialised here: see getConfig()

    private SandboxedRepository(final FileRepositoryBuilder builder) throws IOException {
        super(builder);
    }

    /**
     * Opens the non bare repository rooted in the given directory. Parent
     * directories are not searched.
     *
     * @param root the root of the working tree
     */
    static class Opener {

        Repository open(final Path root) throws IOException {
            final Path gitDir = root.resolve(".git");

            if (Files.isDirectory(gitDir, LinkOption.NOFOLLOW_LINKS)) {
                final Repository repository = new SandboxedRepository(
                    new FileRepositoryBuilder()
                        .setGitDir(gitDir.toFile())
                        .setWorkTree(root.toFile())
                        .setFS(new Shells().none(FS.DETECTED))
                        .setup()
                );
                if (repository.getObjectDatabase().exists()
                    && !repository.getConfig().getBoolean("core", null, "bare", false)) {
                    return repository;
                }
                repository.close();
            }

            throw new IllegalArgumentException(root + " is not the root of a git repository");
        }

        /**
         * Creates a new non bare repository rooted in the given directory.
         * Unlike JGit's InitCommand, neither the environment (GIT_DIR,
         * GIT_WORK_TREE...) nor the user configuration (init.defaultBranch) are
         * consulted.
         *
         * @param root the directory of the working tree
         * @param initialBranch the name of the initial branch
         */
        Repository create(final Path root, final String initialBranch)
                throws IOException, InvalidRefNameException {
            final SandboxedRepository repository = new SandboxedRepository(
                new FileRepositoryBuilder()
                    .setGitDir(root.resolve(".git").toFile())
                    .setWorkTree(root.toFile())
                    .setInitialBranch(initialBranch)
                    .setFS(new Shells().none(FS.DETECTED))
                    .setup()
            );
            repository.create(false);
            return repository;
        }
    }

    @Override
    public FileBasedConfig getConfig() {
        final FileBasedConfig original = super.getConfig();
        try {
            if (config == null) {
                config = new SandboxedConfig(original.getBaseConfig(), original.getFile(), getFS());
                config.load();
            } else if (config.isOutdated()) {
                config.load();
            }
        } catch (IOException | ConfigInvalidException x) {
            throw new IllegalStateException("invalid git configuration: " + x.getMessage(), x);
        }

        return config;
    }

    private static class SandboxedConfig extends FileBasedConfig {

        SandboxedConfig(final Config base, final File file, final FS fs) {
            super(base, file, fs);
        }

        @Override
        public String getString(final String section, final String subsection, final String name) {
            return "filter".equalsIgnoreCase(section) ? null : super.getString(section, subsection, name);
        }

        @Override
        public boolean getBoolean(final String section, final String name, final boolean defaultValue) {
            return isSslVerify(section, name) || super.getBoolean(section, name, defaultValue);
        }

        @Override
        public boolean getBoolean(final String section, final String subsection,
                                  final String name, final boolean defaultValue) {
            return isSslVerify(section, name) || super.getBoolean(section, subsection, name, defaultValue);
        }

        private boolean isSslVerify(final String section, final String name) {
            return "http".equalsIgnoreCase(section) && "sslVerify".equalsIgnoreCase(name);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends Enum<?>> T getEnum(final String section, final String subsection,
                                             final String name, final T defaultValue) {
            if ("http".equalsIgnoreCase(section) && "followRedirects".equalsIgnoreCase(name)) {
                return (T) HttpRedirectMode.FALSE;
            }
            return super.getEnum(section, subsection, name, defaultValue);
        }
    }

    /* Variants of the platform file system that do not run anything */
    private static class Shells {

        FS none(final FS detected) {
            return (detected instanceof FS_Win32) ? new Win32(detected) : new Posix(detected);
        }
    }

    private static class Posix extends FS_POSIX {

        Posix(final FS source) {
            super(source);
        }

        @Override
        public FS newInstance() {
            return new Posix(this);
        }

        @Override
        public File findHook(final Repository repository, final String hookName) {
            return null;
        }

        @Override
        public ProcessResult runHookIfPresent(final Repository repository, final String hookName,
                final String[] args, final OutputStream out, final OutputStream err, final String stdin) {
            return new ProcessResult(ProcessResult.Status.NOT_PRESENT);
        }

        @Override
        public ProcessBuilder runInShell(final String command, final String[] args) {
            throw new UnsupportedOperationException("running external commands is disabled");
        }
    }

    private static class Win32 extends FS_Win32 {

        Win32(final FS source) {
            super(source);
        }

        @Override
        public FS newInstance() {
            return new Win32(this);
        }

        @Override
        public File findHook(final Repository repository, final String hookName) {
            return null;
        }

        @Override
        public ProcessResult runHookIfPresent(final Repository repository, final String hookName,
                final String[] args, final OutputStream out, final OutputStream err, final String stdin) {
            return new ProcessResult(ProcessResult.Status.NOT_PRESENT);
        }

        @Override
        public ProcessBuilder runInShell(final String command, final String[] args) {
            throw new UnsupportedOperationException("running external commands is disabled");
        }
    }
}
