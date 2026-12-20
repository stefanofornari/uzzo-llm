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
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;

import net.bytebuddy.ByteBuddy;
import net.bytebuddy.asm.AsmVisitorWrapper;
import net.bytebuddy.description.method.MethodDescription;
import net.bytebuddy.description.type.TypeDescription;
import net.bytebuddy.dynamic.ClassFileLocator;
import net.bytebuddy.implementation.Implementation;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import net.bytebuddy.matcher.ElementMatchers;
import net.bytebuddy.pool.TypePool;
import net.bytebuddy.utility.OpenedClassReader;

/**
 * Build step that makes the JGit classes of the shaded {@code -all} jar
 * sandbox friendly (see {@code uzz/stories/git/jgit-sandbox-friendliness.md}).
 * It removes two calls that a SecurityManager based sandbox denies:
 * <ul>
 * <li>{@code Thread.setContextClassLoader(null)} in the thread factory of
 * {@code WorkQueue}, which is reached by every Git tool;</li>
 * <li>{@code Runtime.addShutdownHook(Thread)} in
 * {@code CleanupService.register}.</li>
 * </ul>
 * Each call must be found exactly once, otherwise nothing is written and the
 * build fails, so that a JGit upgrade cannot skip the patch silently.
 * <p>
 * Usage: {@code JGitSandboxPatch <path of the shaded jar>}; the jar is
 * rewritten in place. It is run by {@code exec-maven-plugin} in the
 * {@code package} phase, after {@code maven-shade-plugin}.
 */
public final class JGitSandboxPatch {

    /**
     * A call to remove: the {@code INVOKEVIRTUAL} of {@code owner.name} with
     * {@code descriptor} inside {@code method} of {@code type}. All of them
     * return void and take one argument, so removing the call means popping
     * the receiver and the argument.
     */
    record Target(String type, String method, String owner, String name, String descriptor) {

        String entry() {
            return type.replace('.', '/') + ".class";
        }

        @Override
        public String toString() {
            return owner.replace('/', '.') + "." + name + " in " + type + "." + method;
        }
    }

    static final List<Target> TARGETS = List.of(
        new Target(
            "org.eclipse.jgit.lib.internal.WorkQueue$1", "newThread",
            "java/lang/Thread", "setContextClassLoader", "(Ljava/lang/ClassLoader;)V"
        ),
        new Target(
            "org.eclipse.jgit.internal.util.CleanupService", "register",
            "java/lang/Runtime", "addShutdownHook", "(Ljava/lang/Thread;)V"
        )
    );

    private JGitSandboxPatch() {
    }

    public static void main(final String... args) throws IOException {
        if (args.length != 1) {
            throw new IllegalArgumentException("usage: JGitSandboxPatch <jar>");
        }
        patch(Path.of(args[0]));
    }

    /**
     * Patches the JGit classes of the given jar in place.
     *
     * @throws IllegalStateException if a class is missing or a call is not
     * found exactly once; the jar is then left untouched
     */
    public static void patch(final Path jar) throws IOException {
        final Map<String, byte[]> patched = new LinkedHashMap<>();

        try (JarFile file = new JarFile(jar.toFile())) {
            //
            // The jar comes first, so that the classes found are the ones to
            // patch and not the ones of this build's own class path. The class
            // loader of this class resolves the types the patched classes
            // refer to (slf4j for example); exec-maven-plugin and surefire run
            // it with the project class path, not with the system class path.
            //
            final ClassFileLocator locator = new ClassFileLocator.Compound(
                new ClassFileLocator.ForJarFile(file),
                ClassFileLocator.ForClassLoader.of(JGitSandboxPatch.class.getClassLoader())
            );
            final TypePool pool = TypePool.Default.of(locator);

            for (final Target target : TARGETS) {
                if (file.getEntry(target.entry()) == null) {
                    throw new IllegalStateException(
                        "cannot patch " + jar + ": " + target.entry() + " not found"
                    );
                }
                patched.put(target.entry(), remove(target, pool, locator));
            }
        }

        write(jar, patched);
    }

    private static byte[] remove(final Target target, final TypePool pool, final ClassFileLocator locator) {
        final AtomicInteger found = new AtomicInteger();
        final TypeDescription type = pool.describe(target.type()).resolve();

        final byte[] bytes = new ByteBuddy()
            .redefine(type, locator)
            .visit(new AsmVisitorWrapper.ForDeclaredMethods().method(
                ElementMatchers.named(target.method()),
                new AsmVisitorWrapper.ForDeclaredMethods.MethodVisitorWrapper() {
                    @Override
                    public MethodVisitor wrap(
                        final TypeDescription instrumentedType,
                        final MethodDescription instrumentedMethod,
                        final MethodVisitor methodVisitor,
                        final Implementation.Context implementationContext,
                        final TypePool typePool,
                        final int writerFlags,
                        final int readerFlags
                    ) {
                        return new MethodVisitor(OpenedClassReader.ASM_API, methodVisitor) {
                            @Override
                            public void visitMethodInsn(
                                final int opcode, final String owner, final String name,
                                final String descriptor, final boolean isInterface
                            ) {
                                if (opcode == Opcodes.INVOKEVIRTUAL
                                    && owner.equals(target.owner())
                                    && name.equals(target.name())
                                    && descriptor.equals(target.descriptor())) {
                                    found.incrementAndGet();
                                    super.visitInsn(Opcodes.POP);
                                    super.visitInsn(Opcodes.POP);
                                } else {
                                    super.visitMethodInsn(opcode, owner, name, descriptor, isInterface);
                                }
                            }
                        };
                    }
                }
            ))
            .make()
            .getBytes();

        if (found.get() != 1) {
            throw new IllegalStateException(
                "expected exactly one call to " + target + " but found " + found.get()
                + ": was JGit upgraded? review the patch"
            );
        }
        return bytes;
    }

    private static void write(final Path jar, final Map<String, byte[]> patched) throws IOException {
        final Path temp = Files.createTempFile(jar.toAbsolutePath().getParent(), "patched", ".jar");
        try {
            try (JarFile in = new JarFile(jar.toFile());
                 JarOutputStream out = new JarOutputStream(Files.newOutputStream(temp))) {
                final List<JarEntry> entries = new ArrayList<>(Collections.list(in.entries()));
                for (final JarEntry entry : entries) {
                    final ZipEntry copy = new ZipEntry(entry.getName());
                    copy.setTime(entry.getTime());
                    out.putNextEntry(copy);
                    if (!entry.isDirectory()) {
                        final byte[] replacement = patched.get(entry.getName());
                        if (replacement != null) {
                            out.write(replacement);
                        } else {
                            try (InputStream content = in.getInputStream(entry)) {
                                content.transferTo(out);
                            }
                        }
                    }
                    out.closeEntry();
                }
            }
            Files.move(temp, jar, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
