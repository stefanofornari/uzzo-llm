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

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import org.unix4j.Unix4j;
import org.unix4j.context.DefaultExecutionContext;
import org.unix4j.context.ExecutionContextFactory;
import org.unix4j.unix.Unix4jCommandBuilder;
import ste.llm.tools.AbstractTool;
import ste.llm.tools.ResourceType;
import ste.llm.tools.ToolPolicy;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import static ste.llm.tools.ToolPolicy.Policy.READWRITE;

/**
 * Provides shell command execution tools for AI assistants.
 * <p>
 * Supports a subset of Unix commands via unix4j: cat, cd, cut, echo, find,
 * grep, head, ls, mv, sed, sort, tail, uniq, wc, xargs.
 * <p>
 * Each command executes in the context of the base directory provided at
 * construction time. The cd command changes the working directory for the
 * duration of the pipeline only.
 * <p>
 * Some commands modify files (e.g. {@code mv}), so {@link #execute(String)} is
 * declared {@code READWRITE}. Commands that modify files must check that every
 * path stays inside the base directory (see {@code addMvCommand}) and the
 * resources they need must be declared in {@code @ToolResources}.
 * <p>
 * <b>Adding a command.</b> unix4j providing a command is not enough: a command
 * is available only if it is wired in all of these places, otherwise it is
 * rejected with "unsupported command" (or "unknown command" in a pipeline).
 * <ol>
 *   <li>add its name to {@link #COMMANDS} (this updates both the whitelist
 *       and the tool descriptions shown to the LLM);</li>
 *   <li>add a {@code case} to {@code buildSourceCommand}, used when the
 *       command is first in the pipeline (no input);</li>
 *   <li>add a {@code case} to {@code buildProcessorCommand}, used when the
 *       command reads the output of the previous one (skip it for commands
 *       that do not process input);</li>
 *   <li>if the command needs special argument handling, add an
 *       {@code addXxxCommand} helper (see {@code addFindCommand});</li>
 *   <li>update the command lists in this Javadoc and in
 *       {@link #execute(String)}, and in {@code uzz/stories/shell/scope.md};
 *       the tool descriptions are generated from {@link #COMMANDS};</li>
 *   <li>add a test in {@code ShellToolsTest}; make sure the unix4j version in
 *       {@code pom.xml} contains the command.</li>
 * </ol>
 */
@ToolResources({
    @ToolResource(type = ResourceType.PROPERTIES, names = {"line.separator", "os.name", "user.home"}),
    @ToolResource(type = ResourceType.VARIABLES, names = {"SIMPLE_BACKUP_SUFFIX"})
})
public class ShellTools extends AbstractTool {

    private static final int DEFAULT_OUTPUT_LIMIT = 2048;

    private final int outputLimit;

    /**
     * Comma separated list of the available commands. It is a compile-time
     * constant so that it can be used in the tool descriptions, and it is the
     * single source of {@link #SUPPORTED_COMMANDS}; see the class Javadoc to
     * add a command.
     */
    static final String COMMANDS =
            "cat, cd, cut, echo, find, grep, head, ls, mv, sed, sort, tail, uniq, wc, xargs";

    /** Whitelist checked before execution, derived from {@link #COMMANDS}. */
    private static final List<String> SUPPORTED_COMMANDS = List.of(COMMANDS.split(",\\s*"));

    private static final Pattern UNSUPPORTED_SYNTAX_PATTERN = Pattern.compile(
            ";|&&|\\|\\||>|>>|<|\\$\\s*\\(|`|\\$\\{"
    );

    /**
     * Creates a new ShellTools instance with the given base directory and default output limit (2 KB).
     *
     * @param baseDir the base directory for command execution
     * @throws IOException if the base directory is invalid
     */
    public ShellTools(final Path baseDir) throws IOException {
        this(baseDir, DEFAULT_OUTPUT_LIMIT);
    }

    /**
     * Creates a new ShellTools instance with the given base directory and output limit.
     *
     * @param baseDir the base directory for command execution
     * @param outputLimit the maximum number of bytes to return for stdout/stderr (default 2048)
     * @throws IOException if the base directory is invalid
     */
    public ShellTools(final Path baseDir, final int outputLimit) throws IOException {
        super(baseDir);
        this.outputLimit = Math.max(1, outputLimit);
    }

    /**
     * Executes a Unix command or pipeline and returns a structured result.
     * <p>
     * Supports pipes (|) to chain commands. Supported commands: cat, cd, cut,
     * echo, find, grep, head, ls, mv, sed, sort, tail, uniq, wc, xargs.
     * <p>
     * {@code mv} moves or renames files inside the base directory; it
     * supports the unix4j options and wildcards in the sources, and cannot be
     * used in a pipeline.
     * <p>
     * The command string is parsed and validated. Unsupported shell syntax
     * (e.g., ;, &&, ||, >, >>, <, $(), backticks, variables) is rejected.
     *
     * @param command the command string to execute
     * @return a ShellResult containing stdout, stderr, exit code, and truncation metadata
     */
    @Tool(name = "ExecuteShell", value = {
        "Execute a Unix-like command or pipeline in the project folder and return stdout, stderr and exit code.",
        "This is NOT a full shell: only these commands are available: " + COMMANDS + ".",
        "Any other command (e.g. rm, cp, mkdir, touch, awk, tee, java, mvn, git) is rejected.",
        "Only pipes (|) are supported to chain commands; ;, &&, ||, >, >>, <, $(), backticks and variables are rejected.",
        "mv supports -b, -f, -n, -T, -u, -v, --suffix SUFFIX and --targetDirectory DIR (named operands need --paths before the files, e.g. 'mv -b --suffix .bak --paths a.txt b.txt'); * and ? are expanded in sources; mv cannot be used in a pipeline.",
        "cd only applies to the current call."
    })
    @ToolPolicy(READWRITE)
    public ShellResult execute(
            @P("Command or pipeline, e.g. 'cat file.txt | grep pattern'")
            final String command
    ) {
        progress("🐚 Executing: " + command);

        if (command == null || command.isBlank()) {
            return new ShellResult("", "empty command", 1, false, 0, 0);
        }

        // Check for unsupported syntax
        if (UNSUPPORTED_SYNTAX_PATTERN.matcher(command).find()) {
            final String msg = "unsupported syntax in command: " + command;
            progress("❌ " + msg);
            return new ShellResult("", msg, 1, false, 0, 0);
        }

        String stderr = "";
        int exitCode = 0;
        try {
            // Split by pipe and execute pipeline
            final String[] pipeParts = splitPipeline(command);
            Path currentBasePath = basepath;

            // Execute each command in the pipeline sequentially
            String currentInput = null;
            
            for (int i = 0; i < pipeParts.length; i++) {
                final String part = pipeParts[i].trim();
                if (part.isEmpty()) {
                    return new ShellResult("", "empty command in pipeline", 1, false, 0, 0);
                }

                // Parse command and arguments
                final String[] tokens = parseCommand(part);
                if (tokens.length == 0) {
                    return new ShellResult("", "empty command in pipeline", 1, false, 0, 0);
                }

                final String cmdName = tokens[0];
                if (!SUPPORTED_COMMANDS.contains(cmdName)) {
                    final String msg = "unsupported command: " + cmdName + " (available commands: " + COMMANDS + ")";
                    progress("❌ " + msg);
                    return new ShellResult("", msg, 1, false, 0, 0);
                }

                // Execute the command
                CommandResult result;
                
                // Handle cd specially - it changes directory but produces no output
                if ("cd".equals(cmdName)) {
                    if (tokens.length > 1) {
                        Path newBasePath = currentBasePath.resolve(tokens[1]).normalize();
                        if (Files.exists(newBasePath) && Files.isDirectory(newBasePath)) {
                            currentBasePath = newBasePath;
                        } else {
                            return new ShellResult("", "cd: " + tokens[1] + ": No such file or directory", 1, false, 0, 0);
                        }
                    }
                    result = new CommandResult("", "", 0);
                } else {
                    result = executeCommand(cmdName, Arrays.copyOfRange(tokens, 1, tokens.length), 
                            currentInput, currentBasePath);
                }
                
                currentInput = result.stdout();
                stderr = result.stderr();
                exitCode = result.exitCode();
                
                // Stop pipeline on error
                if (exitCode != 0) {
                    break;
                }
            }

            // Apply truncation
            final long totalStdoutSize = currentInput != null ? currentInput.getBytes(StandardCharsets.UTF_8).length : 0;
            final long totalStderrSize = stderr.getBytes(StandardCharsets.UTF_8).length;
            final String truncatedStdout = truncateUtf8(currentInput != null ? currentInput : "", outputLimit);
            final String truncatedStderr = truncateUtf8(stderr, outputLimit);
            final boolean truncated = totalStdoutSize > outputLimit || totalStderrSize > outputLimit;

            if (truncated) {
                progress("⚠️ Output truncated at " + outputLimit + " bytes");
            }

            return new ShellResult(
                    truncatedStdout,
                    truncatedStderr,
                    exitCode,
                    truncated,
                    totalStdoutSize,
                    totalStderrSize
            );

        } catch (Exception e) {
            progress("❌ Execution failed: " + e.getMessage());
            return new ShellResult("", e.getMessage(), 1, false, 0, 0);
        }
    }

    private record CommandResult(String stdout, String stderr, int exitCode) {}

    private CommandResult executeCommand(String cmdName, String[] args, String input, Path basePath) {
        try {
            // Create execution context factory with the working directory
            ExecutionContextFactory contextFactory = () -> {
                DefaultExecutionContext context = new DefaultExecutionContext();
                context.setCurrentDirectory(basePath.toFile());
                return context;
            };

            Unix4jCommandBuilder builder;
            if (input == null) {
                builder = buildSourceCommand(cmdName, args, contextFactory, basePath);
            } else {
                builder = Unix4j.use(contextFactory).fromString(input);
                builder = buildProcessorCommand(builder, cmdName, args);
            }

            if (builder == null) {
                return new CommandResult("", "unknown command: " + cmdName, 1);
            }

            List<String> lines = builder.toStringList();
            String stdout = String.join("\n", lines);
            if ("ls".equals(cmdName) && input == null) {
                stdout = addTrailingSlashesToDirectories(stdout, basePath);
            }

            return new CommandResult(stdout.stripTrailing(), "", 0);
        } catch (Exception e) {
            return new CommandResult("", e.getMessage(), 1);
        }
    }

    private String addTrailingSlashesToDirectories(String lsOutput, Path basePath) {
        if (lsOutput == null || lsOutput.isEmpty()) {
            return lsOutput;
        }
        
        String[] entries = lsOutput.split("\\n");
        StringBuilder result = new StringBuilder();
        
        for (int i = 0; i < entries.length; i++) {
            String entry = entries[i].trim();
            if (entry.isEmpty()) continue;
            
            Path entryPath = basePath.resolve(entry).normalize();
            if (Files.isDirectory(entryPath)) {
                entry = entry + "/";
            }
            
            if (result.length() > 0) {
                result.append("\n");
            }
            result.append(entry);
        }
        
        return result.toString();
    }

    private Unix4jCommandBuilder buildSourceCommand(String cmdName, String[] args, ExecutionContextFactory contextFactory, Path basePath) {
        Unix4jCommandBuilder builder = Unix4j.use(contextFactory);
        return switch (cmdName) {
            case "cat" -> args.length == 0 ? builder.cat() : builder.cat(args);
            case "echo" -> args.length == 0 ? builder.echo("") : builder.echo(args);
            case "ls" -> builder.ls(args);
            case "mv" -> addMvCommand(builder, args, basePath);
            case "head" -> addHeadCommand(builder, args);
            case "tail" -> addTailCommand(builder, args);
            case "grep" -> builder.grep(args);
            case "sort" -> builder.sort(args);
            case "uniq" -> builder.uniq(args);
            case "xargs" -> builder.xargs();
            case "sed" -> addSedCommand(builder, args);
            case "find" -> addFindCommand(builder, args);
            case "wc" -> addWcCommand(builder, args);
            case "cut" -> addCutCommandAsSource(builder, args);
            default -> null;
        };
    }

    private Unix4jCommandBuilder buildProcessorCommand(Unix4jCommandBuilder builder, String cmdName, String[] args) {
        return switch (cmdName) {
            case "cat" -> args.length == 0 ? builder.cat() : builder.cat(args);
            case "grep" -> builder.grep(args);
            case "sed" -> addSedCommand(builder, args);
            case "cut" -> addCutCommand(builder, args);
            case "wc" -> addWcCommand(builder, args);
            case "head" -> addHeadCommand(builder, args);
            case "tail" -> addTailCommand(builder, args);
            case "sort" -> builder.sort(args);
            case "uniq" -> builder.uniq(args);
            case "xargs" -> builder.xargs();
            case "find" -> addFindCommand(builder, args);
            default -> null;
        };
    }

    /**
     * Adds a {@code mv} to the builder, passing the arguments as they are to
     * unix4j, which parses the options and expands wildcards in the sources.
     * Before that, every path operand (including the {@code --targetDirectory}
     * value) must stay inside the base directory, and the {@code --suffix}
     * value must not contain a path separator, as it is appended to the
     * destination path to name the backup file.
     */
    private Unix4jCommandBuilder addMvCommand(Unix4jCommandBuilder builder, String[] args, Path basePath) {
        for (int i = 0; i < args.length; i++) {
            final String arg = args[i];
            if ("--suffix".equals(arg) && i + 1 < args.length) {
                final String suffix = args[++i];
                if (suffix.contains("/") || suffix.contains(File.separator)) {
                    throw new IllegalArgumentException("mv: trying to reach a file outside the project folder");
                }
            } else if (!arg.startsWith("-") || "--targetDirectory".equals(arg)) {
                final String operand = arg.startsWith("-") ? (i + 1 < args.length ? args[++i] : ".") : arg;
                if (!basePath.resolve(operand).normalize().startsWith(basepath)) {
                    throw new IllegalArgumentException("mv: trying to reach a file outside the project folder");
                }
            }
        }
        return builder.mv(args);
    }

    private Unix4jCommandBuilder addCatCommand(Unix4jCommandBuilder builder, String[] args) {
        if (args.length == 0) {
            return builder.cat();
        }
        return builder.cat(args);
    }

    private Unix4jCommandBuilder addEchoCommand(Unix4jCommandBuilder builder, String[] args) {
        if (args.length == 0) {
            return builder.echo("");
        }
        return builder.echo(args);
    }

    private Unix4jCommandBuilder addFindCommand(Unix4jCommandBuilder builder, String[] args) {
        // Parse find options: find [PATH...] [-name PATTERN] ...
        List<String> paths = new java.util.ArrayList<>();
        String namePattern = null;

        for (int i = 0; i < args.length; i++) {
            if ("-name".equals(args[i]) && i + 1 < args.length) {
                namePattern = args[i + 1];
                i++;
            } else {
                paths.add(args[i]);
            }
        }

        if (paths.isEmpty()) {
            paths.add(".");
        }

        if (namePattern != null) {
            // unix4j find(String path, String name) works correctly
            // find(String... args) with array doesn't work for name pattern
            if (paths.size() == 1) {
                return builder.find(paths.get(0), namePattern);
            } else {
                // Multiple paths: chain finds
                Unix4jCommandBuilder result = null;
                for (String path : paths) {
                    Unix4jCommandBuilder findBuilder = builder.find(path, namePattern);
                    if (result == null) {
                        result = findBuilder;
                    } else {
                        // This is tricky - we'd need to join the outputs
                        // For now, just use the first path
                        break;
                    }
                }
                return result != null ? result : builder.find(paths.get(0), namePattern);
            }
        }

        return builder.find(paths.toArray(new String[0]));
    }

    private Unix4jCommandBuilder addCutCommand(Unix4jCommandBuilder builder, String[] args) {
        // pass through as string args
        return builder.cut(args);
    }

    private Unix4jCommandBuilder addCutCommandAsSource(Unix4jCommandBuilder builder, String[] args) {
        // cut is a processor in unix4j, not a source command
        // Convert "cut [options] file..." to "cat file... | cut [options]"
        // Use typed API for reliability
        
        String delimiter = "\t"; // default delimiter
        String fields = null;
        String chars = null;
        List<String> files = new java.util.ArrayList<>();
        
        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            if ("-d".equals(arg) || "--delimiter".equals(arg)) {
                if (i + 1 < args.length) {
                    delimiter = args[++i];
                }
            } else if ("-f".equals(arg) || "--fields".equals(arg)) {
                if (i + 1 < args.length) {
                    fields = args[++i];
                }
            } else if ("-c".equals(arg) || "--chars".equals(arg)) {
                if (i + 1 < args.length) {
                    chars = args[++i];
                }
            } else if (!arg.startsWith("-")) {
                files.add(arg);
            }
        }
        
        if (files.isEmpty()) {
            // No files specified, read from stdin (shouldn't happen in source context)
            return builder.cut(args);
        }
        
        // Use cat to read files then pipe to cut with typed API
        Unix4jCommandBuilder catBuilder = builder.cat(files.toArray(new String[0]));
        
        if (chars != null) {
            // Cut by characters
            int[] indexes = parseIndexSpec(chars);
            return catBuilder.cut(org.unix4j.unix.Cut.Options.chars, indexes);
        } else {
            // Cut by fields (default)
            int[] indexes = fields != null ? parseIndexSpec(fields) : new int[]{1};
            return catBuilder.cut(org.unix4j.unix.Cut.Options.fields, delimiter, indexes);
        }
    }
    
    private int[] parseIndexSpec(String spec) {
        List<Integer> indexes = new java.util.ArrayList<>();
        for (String part : spec.split(",")) {
            if (part.contains("-")) {
                String[] range = part.split("-");
                int start = Integer.parseInt(range[0]);
                int end = Integer.parseInt(range[1]);
                for (int i = start; i <= end; i++) indexes.add(i);
            } else {
                indexes.add(Integer.parseInt(part));
            }
        }
        return indexes.stream().mapToInt(i -> i).toArray();
    }

    private Unix4jCommandBuilder addSedCommand(Unix4jCommandBuilder builder, String[] args) {
        if (args.length == 0) {
            return builder;
        }
        // sed script [file] - unix4j sed takes script; if file provided, use fromFile style via builder
        if (args.length == 1) {
            return builder.sed(args[0]);
        }
        // script + file(s): read file then sed
        String script = args[0];
        String[] files = Arrays.copyOfRange(args, 1, args.length);
        // Use cat to load file then sed to transform (pipeline)
        return builder.cat(files).sed(script);
    }

    private Unix4jCommandBuilder addGrepCommand(Unix4jCommandBuilder builder, String[] args) {
        if (args.length == 0) {
            return builder.grep("");
        }
        return builder.grep(args);
    }

    private Unix4jCommandBuilder addHeadCommand(Unix4jCommandBuilder builder, String[] args) {
        long lines = 10;
        List<String> files = new java.util.ArrayList<>();
        
        for (int i = 0; i < args.length; i++) {
            if ("-n".equals(args[i]) && i + 1 < args.length) {
                try {
                    lines = Long.parseLong(args[i + 1]);
                    i++;
                } catch (NumberFormatException e) {
                    files.add(args[i]);
                }
            } else {
                files.add(args[i]);
            }
        }
        
        if (files.isEmpty()) {
            return builder.head(lines);
        } else {
            return builder.head(lines, files.toArray(new String[0]));
        }
    }

    private Unix4jCommandBuilder addTailCommand(Unix4jCommandBuilder builder, String[] args) {
        long lines = 10;
        List<String> files = new java.util.ArrayList<>();
        
        for (int i = 0; i < args.length; i++) {
            if ("-n".equals(args[i]) && i + 1 < args.length) {
                try {
                    lines = Long.parseLong(args[i + 1]);
                    i++;
                } catch (NumberFormatException e) {
                    files.add(args[i]);
                }
            } else {
                files.add(args[i]);
            }
        }
        
        if (files.isEmpty()) {
            return builder.tail(lines);
        } else {
            return builder.tail(lines, files.toArray(new String[0]));
        }
    }

    private Unix4jCommandBuilder addWcCommand(Unix4jCommandBuilder builder, String[] args) {
        if (args.length == 0) {
            return builder.wc();
        }
        return builder.wc(args);
    }

    /**
     * Splits a pipeline into its commands, cutting only on {@code |} characters
     * outside single or double quotes (e.g. {@code grep 'a|b'} stays one command).
     * Empty commands are kept so that the caller can report them.
     *
     * @param command the pipeline to split
     * @return the commands of the pipeline, untrimmed
     */
    private String[] splitPipeline(final String command) {
        final List<String> parts = new ArrayList<>();
        final StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for (final char c : command.toCharArray()) {
            if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            } else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            } else if (c == '|' && !inSingleQuote && !inDoubleQuote) {
                parts.add(current.toString());
                current.setLength(0);
                continue;
            }
            current.append(c);
        }
        parts.add(current.toString());

        return parts.toArray(String[]::new);
    }

    private String[] parseCommand(final String command) {
        // Simple parsing: split by whitespace but respect quoted strings
        final List<String> tokens = new java.util.ArrayList<>();
        final StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;

        for (int i = 0; i < command.length(); i++) {
            final char c = command.charAt(i);

            if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
            } else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
            } else if (Character.isWhitespace(c) && !inSingleQuote && !inDoubleQuote) {
                if (!current.isEmpty()) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }

        if (!current.isEmpty()) {
            tokens.add(current.toString());
        }

        // Post-process: split attached option arguments (e.g., -d: -> -d :, -f2 -> -f 2, -n3 -> -n 3)
        // Known short options that take arguments: d, f (cut), n (head, tail)
        // Only split if the argument part starts with a non-letter (digit or punctuation)
        // to avoid splitting long options like -name, -type, etc.
        final List<String> processedTokens = new java.util.ArrayList<>();
        for (String token : tokens) {
            if (token.length() >= 3 && token.charAt(0) == '-' && 
                "dfn".indexOf(token.charAt(1)) >= 0 && token.charAt(2) != '-' &&
                !Character.isLetter(token.charAt(2))) {
                // Split option and argument: -d: -> -d :, -f2 -> -f 2, -n3 -> -n 3
                processedTokens.add(token.substring(0, 2));
                processedTokens.add(token.substring(2));
            } else {
                processedTokens.add(token);
            }
        }

        return processedTokens.toArray(new String[0]);
    }

    private String truncateUtf8(final String input, final int limit) {
        if (input == null || input.isEmpty()) {
            return input;
        }

        final byte[] bytes = input.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= limit) {
            return input;
        }

        // Find valid UTF-8 boundary - stop at last complete character
        int validLength = limit;
        while (validLength > 0 && (bytes[validLength - 1] & 0xC0) == 0x80) {
            validLength--;
        }

        // If the last kept byte is a start byte (incomplete character), step back to previous character
        if (validLength > 0 && (bytes[validLength - 1] & 0xC0) >= 0xC0) {
            // Find the start of this character and step back before it
            int charStart = validLength - 1;
            while (charStart > 0 && (bytes[charStart - 1] & 0xC0) == 0x80) {
                charStart--;
            }
            validLength = charStart;
        }

        if (validLength == 0) {
            return "";
        }

        return new String(bytes, 0, validLength, StandardCharsets.UTF_8);
    }
}