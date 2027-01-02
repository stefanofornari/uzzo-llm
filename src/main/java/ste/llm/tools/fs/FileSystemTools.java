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

package ste.llm.tools.fs;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.exception.ToolExecutionException;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.*;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import ste.llm.tools.AbstractTool;
import ste.llm.tools.ToolPolicy;
import ste.lazyjava.safe.Safe;
import static ste.llm.tools.ToolPolicy.Policy.READONLY;
import static ste.llm.tools.ToolPolicy.Policy.READWRITE;

/**
 * Collection of tools that expose file system and editor operations inside
 * Apache NetBeans to an AI assistant.
 * <p>
 * These tools allow language models to read, modify, and manage project files
 * in a controlled and safe way.
 */
public class FileSystemTools extends AbstractTool implements Safe {

    /** Decides whether a tool may use a path; it receives the absolute, normalized path. */
    private final Predicate<Path> validPath;

    /**
     * Creates the tools for a project; a path may be used only if it is inside the
     * project folder.
     *
     * @param basedir the project folder, against which relative paths are resolved
     *
     * @throws IOException if the project folder cannot be resolved
     */
    public FileSystemTools(final Path basedir) throws IOException {
        super(basedir);
        this.validPath = path -> path.startsWith(basepath);
    }

    /**
     * Creates the tools for a project with the function that decides which paths may
     * be used (fs/US-000044), for an application that confines the tools by itself,
     * like the UzzoMCP sandbox.
     *
     * @param basedir the project folder, against which relative paths are resolved
     * @param validPath given the absolute, normalized path, tells whether it may be used
     *
     * @throws IOException if the project folder cannot be resolved
     */
    public FileSystemTools(final Path basedir, final Predicate<Path> validPath) throws IOException {
        super(basedir);
        requireNonNull(validPath, "validPath");
        this.validPath = validPath;
    }

    /**
     * Fails if the function given at construction does not allow the path.
     *
     * @param path a path relative to the project folder, or absolute
     *
     * @throws ToolExecutionException if the path may not be used
     */
    private void check(final String path) throws ToolExecutionException {
        final Path absolutePath = Path.of(path).isAbsolute()
                                ? Path.of(path).normalize()
                                : basepath.resolve(path).toAbsolutePath().normalize();
        if (!validPath.test(absolutePath)) {
            progress("❌ Trying to reach a path that may not be used: " + path);
            throw new ToolExecutionException("the path " + path + " may not be used");
        }
    }

    /**
     * Reads the whole content of a file on disk.
     *
     * @param path the file path relative to the project, or absolute
     * @return the file content
     *
     * @throws ToolExecutionException if the path may not be used or the file cannot be read
     */
    public String readFile(final String path) throws ToolExecutionException {
        return readFile(path, null, null, null);
    }

    /**
     * Reads the content of a file on disk, whole or a range of it (fs/US-000045).
     * {@code from} and {@code to} are 1-based and inclusive, in lines or in bytes;
     * without them the whole file is read. Lines keep their terminators; a byte range
     * is read exactly as asked, never moved to the boundary of a character.
     *
     * @param path the file path relative to the project, or absolute
     * @param unit {@code lines} (the default when null) or {@code bytes}
     * @param from the first line or byte to read, from the start of the file when null
     * @param to the last line or byte to read, to the end of the file when null
     * @return the content of the range
     *
     * @throws ToolExecutionException if an argument is invalid ({@code from} past the end of
     *         the file included, with the number of lines or bytes of the file), the path may not be used
     *         or the file cannot be read
     */
    @Tool(name = "ReadFile", value = """
    Reads the full content of a file by path, or only a range of it.
    To read a range, give unit ("lines", the default, or "bytes") and from and/or to:
    they are 1-based and inclusive, so lines 1 to 20 are the first 20 lines and
    bytes 1 to 512 the first 512 bytes. Without from the range starts at the
    beginning of the file, without to it ends at the end; a to past the end is cut
    at the end, a from past the end is an error that gives the size of the file in
    lines or bytes. Lines keep their line terminators. Bytes are read exactly as
    asked, even if this cuts a character.
    """)
    @ToolPolicy(READONLY)
    public String readFile(
        @P("path of the file to read")
        final String path,
        @P(value = "unit of from and to: lines (default) or bytes", required = false)
        final String unit,
        @P(value = "first line or byte to read, 1-based, inclusive (default: start of the file)", required = false)
        final Integer from,
        @P(value = "last line or byte to read, 1-based, inclusive (default: end of the file)", required = false)
        final Integer to
    ) throws ToolExecutionException {
        progress("📖 Reading file " + path);

        check(path);
        final boolean bytes = bytes(unit);
        if (from != null && from < 1) {
            throw new ToolExecutionException("invalid argument 'from': " + from + " is lower than 1");
        }
        if (to != null && to < 1) {
            throw new ToolExecutionException("invalid argument 'to': " + to + " is lower than 1");
        }
        if (from != null && to != null && from > to) {
            throw new ToolExecutionException("invalid arguments 'from' and 'to': from " + from + " is greater than to " + to);
        }

        try {
            final Path fullPath = fullPath(path);
            if (from == null && to == null) {
                return Files.readString(fullPath, Charset.defaultCharset());
            }
            final long first = (from == null) ? 1 : from;
            final long last = (to == null) ? Long.MAX_VALUE : to;
            return bytes ? readBytes(fullPath, first, last) : readLines(fullPath, first, last);
        } catch (IOException e) {
            progress("❌ Failed to read file: " + e);
            throw new ToolExecutionException("failed to read file: " + e);
        }
    }

    /** Is the unit bytes? Lines when not given; anything else than lines or bytes is an error. */
    private boolean bytes(final String unit) throws ToolExecutionException {
        if (unit == null || unit.isBlank() || "lines".equals(unit)) {
            return false;
        }
        if ("bytes".equals(unit)) {
            return true;
        }
        throw new ToolExecutionException("invalid argument 'unit': " + unit + " (use lines or bytes)");
    }

    /**
     * Lines first to last, with their terminators; reading stops after the last one.
     * A first line past the end of the file is an error that gives the number of lines.
     */
    private String readLines(final Path file, final long first, final long last) throws IOException, ToolExecutionException {
        final StringBuilder result = new StringBuilder();
        long line = 1;
        int previous = '\n';
        try (java.io.Reader reader = Files.newBufferedReader(file, Charset.defaultCharset())) {
            int c;
            while (line <= last && (c = reader.read()) >= 0) {
                if (line >= first) {
                    result.append((char) c);
                }
                if (c == '\n') {
                    ++line;
                }
                previous = c;
            }
        }
        final long lines = (previous == '\n') ? line - 1 : line; // a last line without terminator counts too
        if (first > lines) {
            throw new ToolExecutionException("invalid argument 'from': " + first
                + " is past the end of the file, which has " + lines + " lines");
        }
        return result.toString();
    }

    /**
     * Exactly the bytes first to last, turned into text with the charset of the whole-file read.
     * A first byte past the end of the file is an error that gives the number of bytes.
     */
    private String readBytes(final Path file, final long first, final long last) throws IOException, ToolExecutionException {
        try (java.nio.channels.SeekableByteChannel channel = Files.newByteChannel(file)) {
            final long size = channel.size();
            if (first > size) {
                throw new ToolExecutionException("invalid argument 'from': " + first
                    + " is past the end of the file, which has " + size + " bytes");
            }
            final java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate((int) (Math.min(last, size) - first + 1));
            channel.position(first - 1);
            while (buffer.hasRemaining() && channel.read(buffer) >= 0) {
                // read until the range is full or the file ends
            }
            buffer.flip();
            return Charset.defaultCharset().decode(buffer).toString();
        }
    }

    /**
     * Searches for files in the file system given a directory and a regex pattern.
     * The tool scans all folders and subfolders of the given directory.
     *
     * @param path the directory path relative to the project to start the search from
     * @param regexPattern the regex pattern to match against the absolute path of the files
     * @return a list of matching file paths, or an empty string if none were found
     */
    @Tool(
        name= "FindFile",
        value = """
    Recursively find files in a given root folder whose file name matches a regex
    pattern. The pattern is matched against the full pathname. It returns a
    newline-separated list of relative pathnames, or an empty string if no matches
    are found. It returns an error message starting with "ERR:" if the starting
    path does not exist. If the pattern is empty, it matches all files.
    """)
    @ToolPolicy(READONLY)
    public String findFiles(
        @P("root folder path")
        final String path,
        @P("regex pattern matched against the path of each file found.")
        final String regexPattern
    ) throws Exception {
        progress("🔎 Searching for files matching '" + regexPattern + "' in directory '" + path + "'");
        check(path);
        Path startDir = fullPath(path);

        if (!Files.exists(startDir) || !Files.isDirectory(startDir)) {
             progress("❌ invalid directory: " + path);
             return "ERR: invalid directory " + path;
        }

        final Pattern pattern = ((regexPattern == null) || regexPattern.isBlank())
                              ? null : Pattern.compile(regexPattern);

        try (Stream<Path> stream = Files.walk(startDir)) {
            Stream<Path> fileStream = stream.filter(p -> !Files.isDirectory(p));

            if (pattern != null) {
                fileStream = fileStream.filter(p -> pattern.matcher(p.toAbsolutePath().toString()).find());
            }

            List<String> matches = fileStream
                    .map(p -> basepath.relativize(p).toString())
                    .sorted()
                    .collect(Collectors.toList());

            if (matches.isEmpty()) {
                progress("⚠️ No matches found for '" + regexPattern + "' in: " + path);
                //
                // TODO: back to return "" once https://github.com/langchain4j/langchain4j/issues/4300
                //       will be fixed
                //
                return "No matches found for " + regexPattern;
            }

            String result = String.join("\n", matches);
            progress("✅ Found " + matches.size() + " matching files.");
            return result;
        } catch (IOException e) {
            progress("❌ Error searching files: " + e.getMessage());
            throw e;
        }
    }

    /**
     * Searches for a regular expression inside a file.
     *
     * @param path the file path relative to the project
     * @param pattern the regex pattern to search for
     * @return all matches with their offsets, or a message if none were found
     */
    @Tool(
        name="RegexInFile", value = "Search for a regex pattern in a file by path"
    )
    @ToolPolicy(READONLY)
    public String searchInFile(
            @P("the file pathname")
            final String path,
            @P("the pattern to match")
            final String pattern
    ) throws ToolExecutionException {
        progress("🔎 Looking for '" + pattern + "' inside '" + path + "'");

        check(path);

        try {
        String content = Files.readString(fullPath(path), Charset.defaultCharset());
        Matcher m = Pattern.compile(pattern).matcher(content);
        StringBuilder result = new StringBuilder();
        while (m.find()) {
            result.append("Match at ").append(m.start())
                  .append(": ").append(m.group()).append("\n");
        }
        return result.length() > 0 ? result.toString() : "No matches found";
        } catch (IOException x) {
            throw new ToolExecutionException(x);
        }
    }

    /**
     * Creates a new file at the given path.
     *
     * @param path the file path relative to the project
     * @param content optional content to write into the file
     * @return a status message
     */
    @Tool(
        name = "CreateFile",
        value = "Create a new file at the given path with optional content with no user interaction"
    )
    @ToolPolicy(READWRITE)
    public String createFile(
        @P("the pathname of the file to create")
        final String path,
        @P("the file content")
        final String content
    ) throws ToolExecutionException {
        progress("📄 Creating file " + path);

        check(path);

        try {
            final Path filePath = fullPath(path);

            if (Files.exists(filePath)) {
                progress("❌ " + path + " already exists");
                throw new ToolExecutionException("❌ " + path + " already exists");
            }

            Files.createDirectories(filePath.getParent());
            Files.writeString(filePath, content != null ? content : "");

            progress("✅ File created: " + path);
            return "File created";
        } catch (IOException e) {
            progress("❌ File creation failed: " + e.getMessage() + " in " + path);
            throw new ToolExecutionException(e);
        }
    }

    /**
     * Deletes a file.
     *
     * @param path the file path relative to the project
     * @return a status message
     */
    @Tool(
        name = "DeleteFile", value = "Delete a file at the given path"
    )
    @ToolPolicy(READWRITE)
    public String deleteFile(
        @P("the pathname of the file to delete")
        final String path
    ) throws ToolExecutionException {
        progress("🗑️ Deleting file " + path);

        check(path);

        try {
            final Path filePath = fullPath(path);
            if (!Files.exists(filePath)) {
                progress("❌ " + path + " does not exist");
                throw new ToolExecutionException(path + " does not exist");
            }

            Files.delete(filePath);
            progress("✅ " + path + " deleted");
            return "File deleted";
        } catch (IOException e) {
            progress("❌ File deletion failed: " + e.getMessage() + " in " + path);
            throw new ToolExecutionException(e);
        }
    }

    /**
     * Lists all files and directories in a directory.
     *
     * @param path the directory path relative to the project
     * @return a list of files and directories, or an error message
     */
    @Tool(
        name = "ListFilesInDirectory",
        value =
        """
        List all files and directories inside a given path one on each line.
        If an element of the list is a directory, the pathname will end with
        a slash ('/')
        If the path does not exist or is not a directory, it returns
        "<directory> does not exist".
        If the directory is empty (empty) is returned.
        """
    )
    @ToolPolicy(READONLY)
    public String listFilesInDirectory(
        @P("the directory to list")
        final String path) throws ToolExecutionException {
        progress("📂 Listing content of directory " + path);

        check(path);

        final Path dirPath = fullPath(path);

        if (!Files.isDirectory(dirPath)) {
            progress("❌ " + path + " does not exist");
            throw new ToolExecutionException(path + " does not exist");
        }

        //
        // currently langchain4j does not allow a tool to return an empty or null ù
        // result. See https://github.com/langchain4j/langchain4j/issues/4300
        // Until the fix it, let's return (empty)
        //
        try {
            return StringUtils.defaultIfBlank(Files.list(dirPath)
                .map(p -> " - " + p.getFileName() + (Files.isDirectory(p) ? "/" : ""))
                .collect(Collectors.joining("\n")), "(empty)");
        } catch (IOException e) {
            progress("❌ error listing " + path);
            throw new ToolExecutionException(e);
        }
    }

    /**
     * Creates a new directory.
     *
     * @param path the directory path relative to the project
     *
     * @return a status message
     */
    @Tool(
        name = "CreateDirectory", value="Create a new directory at the given path"
    )
    @ToolPolicy(READWRITE)
    public String createDirectory(
        @P("the pathname of the directory to create")
        final String path
    ) throws ToolExecutionException {
        progress("📂 Creating new directory " + path);

        check(path);

        try {
            final Path dirPath = fullPath(path);
            if (Files.exists(dirPath)) {
                progress("❌ " + path + " already exists");
                throw new ToolExecutionException("❌ " + path + " already exists");
            }

            Files.createDirectories(dirPath);

            progress("✅ Directory created");
            return "Directory created";
        } catch (IOException e) {
            progress("❌ Directory creation failed: " + e.getMessage() + " in " + path);
            throw new ToolExecutionException(e);
        }
    }

    /**
     * Deletes a directory (must be empty).
     *
     * @param path the directory path relative to the project
     * @return a status message
     */
    @Tool(
        name = "DeleteDirectory",
        value = "Delete a directory at the given path (must be empty)"
    )
    @ToolPolicy(READWRITE)
    public String deleteDirectory(
        @P("the pathname of the directory to delete")
        final String path) throws ToolExecutionException {
        progress("🗑️ Deleting directory " + path);

        check(path);

        try {
            final Path dirPath = fullPath(path);
            if (!Files.exists(dirPath)) {
                progress("❌ " + path + " not found");
                throw new ToolExecutionException("❌ " + path + " not found");
            }
            if (!Files.isDirectory(dirPath)) {
                progress("❌ " + path + " not a directory");
                throw new ToolExecutionException("❌ " + path + " not a directory");
            }

            Files.delete(dirPath);
            progress("✅ " + path + " deleted");

            return "Directory deleted";
        } catch (IOException e) {
            progress("❌ Directory deletion failed: " + e.getMessage() + " in " + path);
            throw new ToolExecutionException(e);
        }
    }
}
