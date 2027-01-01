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

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.exception.ToolExecutionException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import org.eclipse.jgit.api.AddCommand;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.ListBranchCommand;
import org.eclipse.jgit.api.LogCommand;
import org.eclipse.jgit.api.MergeCommand;
import org.eclipse.jgit.api.MergeResult;
import org.eclipse.jgit.api.Status;
import org.eclipse.jgit.api.TransportConfigCallback;
import org.eclipse.jgit.api.errors.CheckoutConflictException;
import org.eclipse.jgit.diff.DiffEntry;
import org.eclipse.jgit.diff.DiffFormatter;
import org.eclipse.jgit.dircache.DirCache;
import org.eclipse.jgit.dircache.DirCacheIterator;
import org.eclipse.jgit.lib.BranchConfig;
import org.eclipse.jgit.lib.Constants;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.ObjectReader;
import org.eclipse.jgit.lib.PersonIdent;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;
import org.eclipse.jgit.lib.RepositoryCache;
import org.eclipse.jgit.lib.SubmoduleConfig.FetchRecurseSubmodulesMode;
import org.eclipse.jgit.revwalk.RevCommit;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.submodule.SubmoduleWalk.IgnoreSubmoduleMode;
import org.eclipse.jgit.transport.FetchResult;
import org.eclipse.jgit.transport.PushResult;
import org.eclipse.jgit.transport.RefSpec;
import org.eclipse.jgit.transport.RemoteConfig;
import org.eclipse.jgit.transport.RemoteRefUpdate;
import org.eclipse.jgit.transport.TrackingRefUpdate;
import org.eclipse.jgit.transport.URIish;
import org.eclipse.jgit.transport.UsernamePasswordCredentialsProvider;
import org.eclipse.jgit.treewalk.AbstractTreeIterator;
import org.eclipse.jgit.treewalk.CanonicalTreeParser;
import org.eclipse.jgit.treewalk.EmptyTreeIterator;
import org.eclipse.jgit.treewalk.FileTreeIterator;
import org.eclipse.jgit.treewalk.filter.PathFilter;
import org.eclipse.jgit.util.FS;
import ste.llm.tools.AbstractTool;
import ste.llm.tools.ResourceType;
import ste.llm.tools.ToolPolicy;
import ste.llm.tools.ToolResource;
import ste.llm.tools.ToolResources;
import static ste.llm.tools.ToolPolicy.Policy.READONLY;
import static ste.llm.tools.ToolPolicy.Policy.READWRITE;

/**
 * Git tools for an AI assistant, implemented in pure Java with Eclipse JGit.
 * <p>
 * The base directory is the root of the repository. External filters and hooks
 * are never run and submodules are ignored. Remote operations talk only to the
 * repository URL given by the application, with the credentials given by the
 * application.
 */
@ToolResources({
    @ToolResource(type = ResourceType.VARIABLES, names = {
        "GIT_TRACE_PERFORMANCE", "GIT_CONFIG_NOSYSTEM", "XDG_CONFIG_HOME", "PATH",
        "HOME", "HOMEDRIVE", "HOMEPATH", "HOMESHARE"
    }),
    @ToolResource(type = ResourceType.PROPERTIES, names = {
        "user.home", "os.name", "java.vendor", "java.version", "native.encoding",
        "REVWALK_USE_PRIORITY_QUEUE", "org.eclipse.jgit.util.sha1.implementation",
        "org.eclipse.jgit.util.sha1.detectCollision", "jgit.fs.debug",
        "java.library.path", "jgit.usecygpath"
    }),
    // JGit registers a JVM exit hook on first use (lock file and timestamp cleanup). It also measures the
    // timestamp resolution of the file system (FS.FileStoreAttributes) with CompletableFuture.supplyAsync: the
    // JDK common ForkJoinPool then creates a worker that overrides and sets its context class loader
    @ToolResource(type = ResourceType.JVM, names = {
        "shutdownHooks", "enableContextClassLoaderOverride", "setContextClassLoader"
    })
})
public class GitTools extends AbstractTool {

    /** default maximum size of a tool result, in bytes */
    public static final int DEFAULT_OUTPUT_LIMIT = 2048;

    private static final String DEFAULT_REMOTE = "origin";
    private static final int DEFAULT_LOG_COUNT = 20;
    private static final String DEFAULT_INITIAL_BRANCH = "main";

    private final int outputLimit;
    private final AllowedRepository allowed;
    private final String username;
    private final String token;

    /**
     * Local operations only, with the default output limit.
     *
     * @param basedir the root of the git repository, which does not need to
     *        exist yet if it is going to be created by {@link #init(String)}
     *
     * @throws IOException if the directory can not be accessed
     */
    public GitTools(final Path basedir) throws IOException {
        this(basedir, DEFAULT_OUTPUT_LIMIT);
    }

    /**
     * Local operations only.
     *
     * @param basedir the root of the git repository
     * @param outputLimit maximum size of a tool result, in bytes
     *
     * @throws IOException if the directory can not be accessed
     */
    public GitTools(final Path basedir, final int outputLimit) throws IOException {
        this(basedir, null, null, null, outputLimit);
    }

    /**
     * Local and remote operations.
     *
     * @param basedir the root of the git repository
     * @param allowedUrl the https URL of the only repository remote operations
     *        may use; null to refuse remote operations
     * @param username the user name for the remote; null for anonymous access
     * @param token the password or token for the remote; null for anonymous access
     * @param outputLimit maximum size of a tool result, in bytes
     *
     * @throws IOException if the directory can not be accessed
     */
    public GitTools(final Path basedir, final String allowedUrl,
                    final String username, final String token,
                    final int outputLimit) throws IOException {
        super(basedir);
        if (outputLimit <= 0) {
            throw new IllegalArgumentException("outputLimit must be positive");
        }
        if ((username == null) != (token == null)) {
            throw new IllegalArgumentException("username and token must be given together");
        }
        this.outputLimit = outputLimit;
        this.allowed = (allowedUrl == null) ? null : new AllowedRepository(allowedUrl);
        this.username = username;
        this.token = token;

        // NOTE: the repository is not required to exist: GitInit creates it
        if (!Files.isDirectory(basepath)) {
            throw new IllegalArgumentException(basepath + " is not a directory");
        }
    }

    @Tool(name = "GitStatus", value = "Show the current branch and the staged, unstaged, untracked and conflicting files")
    @ToolPolicy(READONLY)
    public String status() {
        return execute("📋 Reading git status", repository -> {
            final Status status = new Git(repository).status()
                .setIgnoreSubmodules(IgnoreSubmoduleMode.ALL).call();
            final StringBuilder result = new StringBuilder("branch: ").append(repository.getBranch());

            final List<String> staged = new ArrayList<>();
            prefix(staged, "new: ", status.getAdded());
            prefix(staged, "modified: ", status.getChanged());
            prefix(staged, "deleted: ", status.getRemoved());
            final List<String> unstaged = new ArrayList<>();
            prefix(unstaged, "modified: ", status.getModified());
            prefix(unstaged, "deleted: ", status.getMissing());

            section(result, "staged", staged);
            section(result, "unstaged", unstaged);
            section(result, "untracked", new TreeSet<>(status.getUntracked()));
            section(result, "conflicts", new TreeSet<>(status.getConflicting()));
            if (result.indexOf("\n") < 0) {
                result.append("\nworking tree clean");
            }
            return result.toString();
        });
    }

    @Tool(name = "GitInit", value = "Initialize a new Git repository at the base directory")
    @ToolResources({
        // read by InitCommand through readEnvironment()
        @ToolResource(type = ResourceType.VARIABLES, names = {
            "GIT_DIR", "GIT_COMMON_DIR", "GIT_OBJECT_DIRECTORY", "GIT_ALTERNATE_OBJECT_DIRECTORIES",
            "GIT_WORK_TREE", "GIT_INDEX_FILE", "GIT_CEILING_DIRECTORIES"
        })
    })
    @ToolPolicy(READWRITE)
    public String init(
        @P(value = "initial branch name, default main", required = false)
        final String initialBranch
    ) {
        return run("🆕 Initializing git repository", () -> {
            final String branch = (initialBranch == null || initialBranch.isBlank())
                ? DEFAULT_INITIAL_BRANCH : initialBranch.strip();
            if (Files.exists(basepath.resolve(Constants.DOT_GIT), LinkOption.NOFOLLOW_LINKS)
                || RepositoryCache.FileKey.isGitRepository(basepath.toFile(), FS.DETECTED)) {
                throw new ToolExecutionException("a git repository already exists at " + basepath);
            }
            // the directories and the branch are set explicitly, so that neither the
            // environment (GIT_DIR, GIT_WORK_TREE) nor the user configuration
            // (init.defaultBranch), which InitCommand also reads, decide them
            Git.init()
                .setDirectory(basepath.toFile())
                .setGitDir(basepath.resolve(Constants.DOT_GIT).toFile())
                .setInitialBranch(branch)
                .call()
                .close();

            return "initialized an empty git repository at " + basepath + " on branch " + branch;
        });
    }

    @Tool(name = "GitDiff", value = "Show the unified diff of unstaged or staged changes. Untracked files are not included.")
    @ToolPolicy(READONLY)
    public String diff(
        @P(value = "true for staged changes, false (default) for unstaged ones", required = false)
        final Boolean staged,
        @P(value = "limit the diff to this file or directory", required = false)
        final String path
    ) {
        return execute("🔎 Reading git diff", repository -> {
            final String filter = pathFilter(path);
            final ByteArrayOutputStream out = new ByteArrayOutputStream();

            try (ObjectReader reader = repository.newObjectReader();
                 DiffFormatter formatter = new DiffFormatter(out)) {
                formatter.setRepository(repository);
                if (filter != null) {
                    formatter.setPathFilter(PathFilter.create(filter));
                }
                final DirCache index = repository.readDirCache();
                final boolean cached = Boolean.TRUE.equals(staged);
                final List<DiffEntry> entries = cached
                    ? formatter.scan(tree(reader, repository.resolve("HEAD^{tree}")), new DirCacheIterator(index))
                    : formatter.scan(new DirCacheIterator(index), new FileTreeIterator(repository));
                for (DiffEntry entry : entries) {
                    // in the working tree, additions are untracked files
                    if (cached || entry.getChangeType() != DiffEntry.ChangeType.ADD) {
                        formatter.format(entry);
                    }
                }
            }

            return (out.size() == 0) ? "no changes" : out.toString(StandardCharsets.UTF_8);
        });
    }

    @Tool(name = "GitLog", value = "List the latest commits, newest first")
    @ToolPolicy(READONLY)
    public String log(
        @P(value = "number of commits, default 20", required = false)
        final Integer count,
        @P(value = "only commits changing this file or directory", required = false)
        final String path
    ) {
        return execute("📜 Reading git log", repository -> {
            final int max = (count == null) ? DEFAULT_LOG_COUNT : count;
            if (max <= 0) {
                throw new ToolExecutionException("count must be positive");
            }
            if (repository.resolve(Constants.HEAD) == null) {
                return "no commits";
            }
            final LogCommand log = new Git(repository).log().setMaxCount(max);
            final String filter = pathFilter(path);
            if (filter != null) {
                log.addPath(filter);
            }
            final StringBuilder result = new StringBuilder();
            for (RevCommit commit : log.call()) {
                final PersonIdent author = commit.getAuthorIdent();
                result.append(commit.name()).append(' ')
                    .append(author.getWhenAsInstant()).append(' ')
                    .append(author.getName()).append(": ")
                    .append(commit.getShortMessage()).append('\n');
            }
            return result.isEmpty() ? "no commits" : result.toString();
        });
    }

    @Tool(name = "GitShow", value = "Show author, date, message and diff of a commit. Merge commits are compared with their first parent.")
    @ToolPolicy(READONLY)
    public String show(
        @P("commit id, branch or other revision")
        final String revision
    ) {
        return execute("🔎 Showing commit " + revision, repository -> {
            final ObjectId id = repository.resolve(revision + "^{commit}");
            if (id == null) {
                throw new ToolExecutionException("commit " + revision + " not found");
            }
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (RevWalk walk = new RevWalk(repository);
                 ObjectReader reader = repository.newObjectReader();
                 DiffFormatter formatter = new DiffFormatter(out)) {
                final RevCommit commit = walk.parseCommit(id);
                final PersonIdent author = commit.getAuthorIdent();
                out.write("commit %s\nauthor: %s <%s>\ndate: %s\n\n%s\n\n".formatted(
                    commit.name(), author.getName(), author.getEmailAddress(),
                    author.getWhenAsInstant(), commit.getFullMessage().strip()
                ).getBytes(StandardCharsets.UTF_8));

                formatter.setRepository(repository);
                final ObjectId parent = (commit.getParentCount() == 0)
                    ? null : walk.parseCommit(commit.getParent(0)).getTree();
                for (DiffEntry entry : formatter.scan(tree(reader, parent), tree(reader, commit.getTree()))) {
                    formatter.format(entry);
                }
            }
            return out.toString(StandardCharsets.UTF_8);
        });
    }

    @Tool(name = "GitBranchList", value = "List local and remote-tracking branches; the current one is marked with *")
    @ToolPolicy(READONLY)
    public String branchList() {
        return execute("🌿 Listing branches", repository -> {
            final String current = repository.getFullBranch();
            final StringBuilder result = new StringBuilder();
            for (Ref ref : new Git(repository).branchList()
                    .setListMode(ListBranchCommand.ListMode.ALL).call()) {
                result.append(ref.getName().equals(current) ? "* " : "  ")
                    .append(Repository.shortenRefName(ref.getName())).append('\n');
            }
            return result.isEmpty() ? "no branches" : result.toString();
        });
    }

    @Tool(name = "GitAdd", value = "Stage new, modified and deleted files")
    @ToolPolicy(READWRITE)
    public String add(
        @P("files or directories to stage; \".\" for everything")
        final List<String> paths
    ) {
        return execute("➕ Staging " + paths, repository -> {
            if (paths == null || paths.isEmpty()) {
                throw new ToolExecutionException("no paths given");
            }
            final DirCache index = repository.readDirCache();
            final List<String> patterns = new ArrayList<>();
            for (String path : paths) {
                final String filter = pathFilter(path);
                if (filter != null) {
                    final boolean tracked = index.findEntry(filter) >= 0
                        || index.getEntriesWithin(filter).length > 0;
                    final Path file = basepath.resolve(filter);
                    if (!tracked && !Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
                        throw new ToolExecutionException(path + " does not match any file");
                    }
                    if (!tracked && !Files.isDirectory(file) && isIgnored(repository, filter)) {
                        throw new ToolExecutionException(path + " is ignored");
                    }
                }
                patterns.add((filter == null) ? "." : filter);
            }

            final Git git = new Git(repository);
            for (boolean update : new boolean[] { false, true }) { // additions, then deletions
                final AddCommand add = git.add().setUpdate(update);
                patterns.forEach(add::addFilepattern);
                add.call();
            }
            return "staged " + String.join(", ", paths);
        });
    }

    @Tool(name = "GitCommit", value = "Commit the staged changes")
    @ToolResources({
        @ToolResource(type = ResourceType.VARIABLES, names = {
            "GIT_AUTHOR_NAME", "GIT_AUTHOR_EMAIL", "GIT_COMMITTER_NAME", "GIT_COMMITTER_EMAIL"
        })
    })
    @ToolPolicy(READWRITE)
    public String commit(
        @P("commit message")
        final String message
    ) {
        return execute("💾 Committing", repository -> {
            if (message == null || message.isBlank()) {
                throw new ToolExecutionException("the commit message can not be blank");
            }
            final String name = repository.getConfig().getString("user", null, "name");
            final String email = repository.getConfig().getString("user", null, "email");
            if (name == null || name.isBlank() || email == null || email.isBlank()) {
                throw new ToolExecutionException(
                    "commit identity missing: user.name and user.email must be in the git configuration");
            }
            final Git git = new Git(repository);
            final Status staged = git.status().call();
            if (staged.getAdded().isEmpty() && staged.getChanged().isEmpty() && staged.getRemoved().isEmpty()) {
                throw new ToolExecutionException("nothing staged to commit");
            }
            final PersonIdent identity = new PersonIdent(name, email);
            final RevCommit commit = git.commit()
                .setMessage(message)
                .setAuthor(identity)
                .setCommitter(identity)
                .setSign(false)
                .setNoVerify(true)
                .call();
            return "committed " + commit.name();
        });
    }

    @Tool(name = "GitBranchCreate", value = "Create a local branch at HEAD, without switching to it")
    @ToolPolicy(READWRITE)
    public String branchCreate(
        @P("name of the new branch")
        final String name
    ) {
        return execute("🌱 Creating branch " + name, repository -> {
            new Git(repository).branchCreate().setName(name).call();
            return "branch " + name + " created";
        });
    }

    @Tool(name = "GitCheckout", value = "Switch to a local branch. With force=true local changes are DISCARDED and can not be recovered.")
    @ToolPolicy(READWRITE)
    public String checkout(
        @P("name of the local branch")
        final String branch,
        @P(value = "discard local changes, default false", required = false)
        final Boolean force
    ) {
        return execute("🔀 Switching to branch " + branch, repository -> {
            requireLocalBranch(repository, branch);
            try {
                new Git(repository).checkout()
                    .setName(branch)
                    .setForced(Boolean.TRUE.equals(force))
                    .call();
            } catch (CheckoutConflictException x) {
                throw new ToolExecutionException(
                    "local changes would be overwritten: " + String.join(", ", x.getConflictingPaths()));
            }
            return "switched to branch " + branch;
        });
    }

    @Tool(name = "GitFetch", value = "Fetch new commits and branches from a remote")
    @ToolResources({
        @ToolResource(type = ResourceType.VARIABLES, names = {"GIT_HTTP_USER_AGENT"}),
        @ToolResource(type = ResourceType.PROPERTIES, names = {"http.maxRedirects", "https.protocols"})
    })
    @ToolPolicy(READWRITE)
    public String fetch(
        @P(value = "name of a configured remote, default origin", required = false)
        final String remote
    ) {
        final String name = (remote == null || remote.isBlank()) ? DEFAULT_REMOTE : remote;

        return execute("⬇️ Fetching from " + name, repository -> {
            final FetchResult result = fetch(repository, name);

            final StringBuilder summary = new StringBuilder();
            for (TrackingRefUpdate update : result.getTrackingRefUpdates()) {
                summary.append(Repository.shortenRefName(update.getLocalName()))
                    .append(": ").append(update.getResult()).append('\n');
            }
            return summary.isEmpty() ? "already up to date" : summary.toString();
        });
    }

    @Tool(name = "GitPull", value = "Update the current branch from its upstream, fast-forward only")
    @ToolResources({
        @ToolResource(type = ResourceType.VARIABLES, names = {"GIT_HTTP_USER_AGENT"}),
        @ToolResource(type = ResourceType.PROPERTIES, names = {"http.maxRedirects", "https.protocols"})
    })
    @ToolPolicy(READWRITE)
    public String pull() {
        return execute("⬇️ Pulling", repository -> {
            final String branch = repository.getBranch();
            final BranchConfig upstream = new BranchConfig(repository.getConfig(), branch);
            final String remote = upstream.getRemote();
            final String tracking = upstream.getRemoteTrackingBranch();
            if (repository.getConfig().getString("branch", branch, "merge") == null || tracking == null) {
                throw new ToolExecutionException("branch " + branch + " has no upstream");
            }

            fetch(repository, remote);

            final Ref ref = repository.exactRef(tracking);
            if (ref == null) {
                throw new ToolExecutionException("the upstream of " + branch + " does not exist");
            }
            final MergeResult result = new Git(repository).merge()
                .include(ref)
                .setFastForward(MergeCommand.FastForwardMode.FF_ONLY)
                .setSquash(false)
                .setCommit(true)
                .call();

            return switch (result.getMergeStatus()) {
                case ALREADY_UP_TO_DATE -> branch + " is already up to date";
                case FAST_FORWARD -> branch + " fast-forwarded to " + result.getNewHead().name();
                case ABORTED -> throw new ToolExecutionException(
                    "fast-forward is not possible: " + branch + " and its upstream have diverged");
                default -> throw new ToolExecutionException("pull failed: " + result.getMergeStatus());
            };
        });
    }

    @Tool(name = "GitPush", value = "Push a local branch to the branch with the same name on a remote. With force=true the remote history is OVERWRITTEN and commits can be lost.")
    @ToolResources({
        @ToolResource(type = ResourceType.VARIABLES, names = {"GIT_HTTP_USER_AGENT"}),
        @ToolResource(type = ResourceType.PROPERTIES, names = {"http.maxRedirects", "https.protocols"})
    })
    @ToolPolicy(READWRITE)
    public String push(
        @P(value = "name of a configured remote, default origin", required = false)
        final String remote,
        @P(value = "local branch to push, default the current one", required = false)
        final String branch,
        @P(value = "overwrite the remote branch, default false", required = false)
        final Boolean force
    ) {
        final String name = (remote == null || remote.isBlank()) ? DEFAULT_REMOTE : remote;

        return execute("⬆️ Pushing to " + name, repository -> {
            final String source = (branch == null || branch.isBlank()) ? repository.getBranch() : branch;
            requireLocalBranch(repository, source);
            requireAllowed(repository, name, true);

            final String ref = Constants.R_HEADS + source;
            final boolean forced = Boolean.TRUE.equals(force);
            final StringBuilder summary = new StringBuilder();
            for (PushResult result : new Git(repository).push()
                    .setRemote(name)
                    .setRefSpecs(new RefSpec((forced ? "+" : "") + ref + ":" + ref))
                    .setForce(forced)
                    .setCredentialsProvider(credentials())
                    .setTransportConfigCallback(onlyAllowed())
                    .call()) {
                for (RemoteRefUpdate update : result.getRemoteUpdates()) {
                    final RemoteRefUpdate.Status status = update.getStatus();
                    if (status != RemoteRefUpdate.Status.OK && status != RemoteRefUpdate.Status.UP_TO_DATE) {
                        throw new ToolExecutionException("push rejected: " + status
                            + ((update.getMessage() == null) ? "" : " " + update.getMessage()));
                    }
                    summary.append(source).append(": ").append(status).append('\n');
                }
            }
            return summary.toString();
        });
    }

    // --------------------------------------------------------- private methods

    private interface Operation {
        String run(Repository repository) throws Exception;
    }

    /*
     * Common handling of all tools: progress, repository life cycle, failures
     * and output limit.
     */
    private String execute(final String message, final Operation operation) {
        return run(message, () -> {
            try (Repository repository = new SandboxedRepository.Opener().open(basepath)) {
                return operation.run(repository);
            }
        });
    }

    private String run(final String message, final Callable<String> operation) {
        progress(message);
        try {
            return truncate(operation.call());
        } catch (Exception x) {
            String error = String.valueOf(x.getMessage());
            if (token != null && !token.isEmpty()) {
                error = error.replace(token, "***");
            }
            progress("❌ " + error);
            // the cause is not attached on purpose: it may carry credentials
            throw new ToolExecutionException(error);
        }
    }

    private String truncate(final String output) {
        final byte[] bytes = output.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= outputLimit) {
            return output;
        }
        int end = outputLimit;
        while (end > 0 && (bytes[end] & 0xC0) == 0x80) { // do not split a character
            --end;
        }
        return new String(bytes, 0, end, StandardCharsets.UTF_8)
            + "\n[output truncated: total size " + bytes.length + " bytes]";
    }

    /* the path relative to the repository root, null for the root itself */
    private String pathFilter(final String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        checkPath(path);
        final String relative = basepath.relativize(fullPath(path)).toString().replace('\\', '/');
        return relative.isEmpty() ? null : relative;
    }

    private boolean isIgnored(final Repository repository, final String path) throws Exception {
        return !new Git(repository).status()
            .addPath(path)
            .setIgnoreSubmodules(IgnoreSubmoduleMode.ALL)
            .call()
            .getUntracked().contains(path);
    }

    private AbstractTreeIterator tree(final ObjectReader reader, final ObjectId tree) throws IOException {
        if (tree == null) {
            return new EmptyTreeIterator();
        }
        final CanonicalTreeParser parser = new CanonicalTreeParser();
        parser.reset(reader, tree);
        return parser;
    }

    private void prefix(final List<String> list, final String prefix, final Collection<String> files) {
        new TreeSet<>(files).forEach(file -> list.add(prefix + file));
    }

    private void section(final StringBuilder result, final String title, final Collection<String> lines) {
        if (!lines.isEmpty()) {
            result.append('\n').append(title).append(':');
            lines.forEach(line -> result.append("\n  ").append(line));
        }
    }

    private void requireLocalBranch(final Repository repository, final String branch) throws IOException {
        if (repository.exactRef(Constants.R_HEADS + branch) == null) {
            throw new ToolExecutionException("local branch " + branch + " not found");
        }
    }

    private FetchResult fetch(final Repository repository, final String remote) throws Exception {
        requireAllowed(repository, remote, false);

        return new Git(repository).fetch()
            .setRemote(remote)
            .setRecurseSubmodules(FetchRecurseSubmodulesMode.NO)
            .setCredentialsProvider(credentials())
            .setTransportConfigCallback(onlyAllowed())
            .call();
    }

    /* checks all the URLs of the remote, before any connection is made */
    private void requireAllowed(final Repository repository, final String remote,
                                final boolean push) throws Exception {
        if (allowed == null) {
            throw new ToolExecutionException("remote operations are disabled: no repository URL is allowed");
        }
        if (!repository.getConfig().getSubsections("remote").contains(remote)) {
            throw new ToolExecutionException("remote " + remote + " is not configured");
        }
        final RemoteConfig config = new RemoteConfig(repository.getConfig(), remote);
        final List<URIish> urls = (push && !config.getPushURIs().isEmpty())
            ? config.getPushURIs() : config.getURIs();
        if (urls.isEmpty() || !urls.stream().allMatch(allowed::matches)) {
            throw new ToolExecutionException(
                "the URL of remote " + remote + " is not the allowed repository URL");
        }
    }

    /* second line of defence: checks the URL each connection actually uses */
    private TransportConfigCallback onlyAllowed() {
        return transport -> {
            if (!allowed.matches(transport.getURI())) {
                throw new ToolExecutionException("not the allowed repository URL");
            }
        };
    }

    private UsernamePasswordCredentialsProvider credentials() {
        return (token == null) ? null : new UsernamePasswordCredentialsProvider(username, token);
    }
}
