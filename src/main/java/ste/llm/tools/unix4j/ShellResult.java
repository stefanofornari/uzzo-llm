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

package ste.llm.tools.unix4j;

/**
 * Result of a shell command execution containing stdout, stderr, exit code,
 * and truncation metadata.
 */
public final class ShellResult {

    private final String stdout;
    private final String stderr;
    private final int exitCode;
    private final boolean truncated;
    private final long totalStdoutSize;
    private final long totalStderrSize;

    public ShellResult(
            final String stdout,
            final String stderr,
            final int exitCode,
            final boolean truncated,
            final long totalStdoutSize,
            final long totalStderrSize
    ) {
        this.stdout = stdout;
        this.stderr = stderr;
        this.exitCode = exitCode;
        this.truncated = truncated;
        this.totalStdoutSize = totalStdoutSize;
        this.totalStderrSize = totalStderrSize;
    }

    public String stdout() {
        return stdout;
    }

    public String stderr() {
        return stderr;
    }

    public int exitCode() {
        return exitCode;
    }

    public boolean truncated() {
        return truncated;
    }

    public long totalStdoutSize() {
        return totalStdoutSize;
    }

    public long totalStderrSize() {
        return totalStderrSize;
    }

    @Override
    public String toString() {
        return "ShellResult{"
                + "stdout=" + stdout
                + ", stderr=" + stderr
                + ", exitCode=" + exitCode
                + ", truncated=" + truncated
                + ", totalStdoutSize=" + totalStdoutSize
                + ", totalStderrSize=" + totalStderrSize
                + "}";
    }
}