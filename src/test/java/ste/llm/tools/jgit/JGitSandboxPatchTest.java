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
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.utility.OpenedClassReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

/**
 * Checks the build step that patches JGit for the sandbox, on the JGit classes
 * of the test class path.
 */
public class JGitSandboxPatchTest {

    private static final String WORK_QUEUE = "org/eclipse/jgit/lib/internal/WorkQueue";
    private static final String THREAD_FACTORY = WORK_QUEUE + "$1";
    private static final String CLEANUP_SERVICE = "org/eclipse/jgit/internal/util/CleanupService";

    @TempDir
    Path dir;

    @Test
    public void removes_the_context_class_loader_call_and_keeps_the_rest() throws Exception {
        final Path jar = jar();

        JGitSandboxPatch.patch(jar);

        final List<String> calls = calls(jar, THREAD_FACTORY, "newThread");
        then(calls).doesNotContain("java/lang/Thread.setContextClassLoader");
        then(calls).contains("java/lang/Thread.setName", "java/lang/Thread.setDaemon");
    }

    @Test
    public void removes_the_shutdown_hook_registration() throws Exception {
        final Path jar = jar();
        then(calls(jar, CLEANUP_SERVICE, "register")).contains("java/lang/Runtime.addShutdownHook");

        JGitSandboxPatch.patch(jar);

        then(calls(jar, CLEANUP_SERVICE, "register")).doesNotContain("java/lang/Runtime.addShutdownHook");
    }

    @Test
    public void copies_every_other_entry_unchanged() throws Exception {
        final Path jar = jar("META-INF/other.txt");

        JGitSandboxPatch.patch(jar);

        then(entry(jar, "META-INF/other.txt")).isEqualTo("other".getBytes());
        then(entry(jar, WORK_QUEUE + ".class")).isEqualTo(resource(WORK_QUEUE));
        then(entry(jar, THREAD_FACTORY + ".class")).isNotEqualTo(resource(THREAD_FACTORY));
    }

    @Test
    public void patched_thread_factory_creates_threads_that_inherit_the_context_class_loader() throws Exception {
        then(contextClassLoaderOfWorker(null)).as("unpatched JGit").isNull();

        final Path jar = jar();
        JGitSandboxPatch.patch(jar);

        then(contextClassLoaderOfWorker(jar)).as("patched JGit").isNotNull();
    }

    @Test
    public void patched_cleanup_service_registers_without_error() throws Exception {
        final Path jar = jar();
        JGitSandboxPatch.patch(jar);

        try (PatchedLoader loader = new PatchedLoader(jar)) {
            final Class<?> service = loader.loadClass(CLEANUP_SERVICE.replace('/', '.'));
            final Object instance = service.getMethod("getInstance").invoke(null);
            final var register = service.getDeclaredMethod("register", Runnable.class);
            register.setAccessible(true);
            register.invoke(instance, (Runnable) () -> { });
        }
    }

    @Test
    public void fails_and_leaves_the_jar_untouched_when_the_call_is_not_found() throws Exception {
        final Path jar = jar();
        JGitSandboxPatch.patch(jar);
        final byte[] before = Files.readAllBytes(jar);

        thenThrownBy(() -> JGitSandboxPatch.patch(jar))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("expected exactly one call")
            .hasMessageContaining("setContextClassLoader");

        then(Files.readAllBytes(jar)).isEqualTo(before);
    }

    @Test
    public void fails_when_a_class_is_missing() throws Exception {
        final Path jar = dir.resolve("empty.jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            out.putNextEntry(new ZipEntry("x.txt"));
            out.closeEntry();
        }

        thenThrownBy(() -> JGitSandboxPatch.patch(jar))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("WorkQueue$1.class not found");
    }

    // --------------------------------------------------------------- helpers

    private Path jar(final String... extra) throws IOException {
        final Path jar = Files.createTempFile(dir, "jgit", ".jar");
        try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(jar))) {
            for (final String name : new String[] {
                WORK_QUEUE, THREAD_FACTORY, WORK_QUEUE + "$2", CLEANUP_SERVICE
            }) {
                out.putNextEntry(new ZipEntry(name + ".class"));
                out.write(resource(name));
                out.closeEntry();
            }
            for (final String name : extra) {
                out.putNextEntry(new ZipEntry(name));
                out.write("other".getBytes());
                out.closeEntry();
            }
        }
        return jar;
    }

    private static byte[] resource(final String name) throws IOException {
        try (InputStream in = JGitSandboxPatchTest.class.getResourceAsStream("/" + name + ".class")) {
            return in.readAllBytes();
        }
    }

    private static byte[] entry(final Path jar, final String name) throws IOException {
        try (JarFile file = new JarFile(jar.toFile())) {
            final JarEntry entry = file.getJarEntry(name);
            try (InputStream in = file.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    /** The methods called ("owner.name") by the given method of the given class in the jar. */
    private static List<String> calls(final Path jar, final String type, final String method) throws IOException {
        final List<String> calls = new ArrayList<>();
        new ClassReader(entry(jar, type + ".class")).accept(new ClassVisitor(OpenedClassReader.ASM_API) {
            @Override
            public MethodVisitor visitMethod(
                final int access, final String name, final String descriptor,
                final String signature, final String[] exceptions
            ) {
                if (!name.equals(method)) {
                    return null;
                }
                return new MethodVisitor(OpenedClassReader.ASM_API) {
                    @Override
                    public void visitMethodInsn(
                        final int opcode, final String owner, final String called,
                        final String descriptor, final boolean isInterface
                    ) {
                        calls.add(owner + "." + called);
                    }
                };
            }
        }, 0);
        return calls;
    }

    /**
     * The context class loader of the JGit work queue thread, with WorkQueue
     * loaded from the given jar, or from the class path if null.
     */
    private static ClassLoader contextClassLoaderOfWorker(final Path jar) throws Exception {
        try (PatchedLoader loader = new PatchedLoader(jar)) {
            final Class<?> queue = loader.loadClass(WORK_QUEUE.replace('/', '.'));
            final ScheduledThreadPoolExecutor executor =
                (ScheduledThreadPoolExecutor) queue.getMethod("getExecutor").invoke(null);
            try {
                return executor.submit(() -> Thread.currentThread().getContextClassLoader()).get();
            } finally {
                executor.shutdownNow();
            }
        }
    }

    /**
     * Loads the JGit work queue and cleanup service classes from a jar, child
     * first, so that each call gets fresh static state. Without a jar it loads
     * the same classes unpatched, from the class path.
     */
    private static class PatchedLoader extends ClassLoader implements AutoCloseable {

        private final JarFile jar;

        PatchedLoader(final Path path) throws IOException {
            super(JGitSandboxPatchTest.class.getClassLoader());
            jar = (path == null) ? null : new JarFile(path.toFile());
        }

        @Override
        protected Class<?> loadClass(final String name, final boolean resolve) throws ClassNotFoundException {
            final String entry = name.replace('.', '/') + ".class";
            if (name.startsWith("org.eclipse.jgit.lib.internal.WorkQueue")
                || name.equals("org.eclipse.jgit.internal.util.CleanupService")) {
                synchronized (getClassLoadingLock(name)) {
                    Class<?> c = findLoadedClass(name);
                    if (c == null) {
                        try {
                            final byte[] bytes = (jar != null && jar.getEntry(entry) != null)
                                ? jar.getInputStream(jar.getEntry(entry)).readAllBytes()
                                : JGitSandboxPatchTest.class.getResourceAsStream("/" + entry).readAllBytes();
                            c = defineClass(name, bytes, 0, bytes.length);
                        } catch (IOException x) {
                            throw new ClassNotFoundException(name, x);
                        }
                    }
                    return c;
                }
            }
            return super.loadClass(name, resolve);
        }

        @Override
        public void close() throws IOException {
            if (jar != null) {
                jar.close();
            }
        }
    }
}
