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

import dev.langchain4j.exception.ToolExecutionException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.util.SystemReader;
import org.junit.jupiter.api.Test;
import ste.llm.chat.model.ConversationListener;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;

class GitToolsTest extends GitTestSupport {

    private GitTools tools(final Git git) throws Exception {
        return new GitTools(workTree(git), 100_000);
    }

    private Git repositoryWithOneCommit() throws Exception {
        final Git git = newRepository("repo");
        commit(git, "a.txt", "one\n");
        return git;
    }

    private void identity(final Git git) throws Exception {
        config(git, "user", null, "name", "Me");
        config(git, "user", null, "email", "me@example.com");
    }

    private void hook(final Git git, final String name, final Path marker) throws Exception {
        final Path hook = workTree(git).resolve(".git/hooks/" + name);
        Files.createDirectories(hook.getParent());
        Files.writeString(hook, "#!/bin/sh\necho " + name + " >> '" + marker + "'\n");
        Files.setPosixFilePermissions(hook, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    /* every file goes through filters that leave a marker if executed */
    private void filters(final Git git, final Path marker) throws Exception {
        final String command = "sh -c \"echo filtered >> '" + marker + "'; echo FILTERED\"";
        config(git, "filter", "evil", "clean", command);
        config(git, "filter", "evil", "smudge", command);
        write(git, ".git/info/attributes", "*.txt filter=evil\n");
    }

    // US-000008

    @Test
    void status_reports_branch_and_changes() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, "staged.txt", "s");
        git.add().addFilepattern("staged.txt").call();
        write(git, "a.txt", "changed");
        write(git, "new.txt", "n");

        final String status = tools(git).status();

        then(status).contains("branch: main")
            .containsSubsequence("staged:", "new: staged.txt", "unstaged:", "modified: a.txt", "untracked:", "new.txt");
    }

    @Test
    void status_reports_clean_working_tree() throws Exception {
        then(tools(repositoryWithOneCommit()).status()).contains("branch: main", "working tree clean");
    }

    @Test
    void tools_fail_readably_when_the_directory_is_not_a_repository_root() throws Exception {
        final Git git = repositoryWithOneCommit();
        final Path sub = Files.createDirectories(workTree(git).resolve("sub"));
        final Path empty = Files.createDirectories(tmp.resolve("empty"));
        final Path bare = tmp.resolve("bare.git");
        Git.init().setBare(true).setDirectory(bare.toFile()).call().close();

        for (Path directory : List.of(sub, empty, bare)) {
            final GitTools tools = new GitTools(directory);  // construction must work: GitInit needs it

            thenThrownBy(tools::status)
                .isInstanceOf(ToolExecutionException.class)
                .hasMessageContaining("not the root of a git repository");
        }
    }

    @Test
    void constructor_rejects_a_file() throws Exception {
        final Path file = Files.writeString(tmp.resolve("file.txt"), "x");

        thenThrownBy(() -> new GitTools(file)).isInstanceOf(IllegalArgumentException.class);
    }

    // GitInit

    @Test
    void init_creates_a_repository_on_the_main_branch() throws Exception {
        final Path dir = Files.createDirectories(tmp.resolve("new"));
        final GitTools tools = new GitTools(dir);

        final String result = tools.init(null);

        then(result).contains("main");
        try (Git git = Git.open(dir.toFile())) {
            then(git.getRepository().getFullBranch()).isEqualTo("refs/heads/main");
            then(git.getRepository().isBare()).isFalse();
        }
        then(tools.status()).contains("branch: main", "working tree clean");
        then(tools.log(null, null)).isEqualTo("no commits");
    }

    @Test
    void init_uses_the_given_initial_branch() throws Exception {
        final Path dir = Files.createDirectories(tmp.resolve("new"));

        new GitTools(dir).init("trunk");

        try (Git git = Git.open(dir.toFile())) {
            then(git.getRepository().getFullBranch()).isEqualTo("refs/heads/trunk");
        }
    }

    @Test
    void init_ignores_the_default_branch_of_the_user_configuration() throws Exception {
        Files.writeString(tmp.resolve("home/user"), "[init]\n\tdefaultBranch = master\n");
        final Path dir = Files.createDirectories(tmp.resolve("new"));

        new GitTools(dir).init("");

        try (Git git = Git.open(dir.toFile())) {
            then(git.getRepository().getFullBranch()).isEqualTo("refs/heads/main");
        }
    }

    @Test
    void init_fails_if_a_repository_already_exists() throws Exception {
        final Git git = repositoryWithOneCommit();
        final String head = git.getRepository().resolve("HEAD").name();
        final Path bare = tmp.resolve("bare.git");
        Git.init().setBare(true).setDirectory(bare.toFile()).call().close();

        thenThrownBy(() -> tools(git).init(null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("already exists");
        thenThrownBy(() -> new GitTools(bare).init(null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("already exists");
        then(git.getRepository().resolve("HEAD").name()).isEqualTo(head);
        then(bare.resolve(".git")).doesNotExist();
    }

    @Test
    void init_rejects_an_invalid_branch_name_and_creates_nothing() throws Exception {
        final Path dir = Files.createDirectories(tmp.resolve("new"));
        final GitTools tools = new GitTools(dir);

        thenThrownBy(() -> tools.init("bad..name")).isInstanceOf(ToolExecutionException.class);
        then(dir.resolve(".git")).doesNotExist();
    }

    @Test
    void init_inside_another_repository_creates_a_nested_repository() throws Exception {
        final Git outer = repositoryWithOneCommit();
        final Path sub = Files.createDirectories(workTree(outer).resolve("sub"));

        new GitTools(sub).init(null);

        then(sub.resolve(".git")).isDirectory();
        then(tools(outer).status()).doesNotContain("sub/");
    }

    @Test
    void init_does_not_obey_environment_redirection() throws Exception {
        // InitCommand reads GIT_DIR and GIT_WORK_TREE: the directories given explicitly win
        final Path elsewhere = Files.createDirectories(tmp.resolve("elsewhere"));
        final SystemReader current = SystemReader.getInstance();
        SystemReader.setInstance(new SystemReader.Delegate(current) {
            @Override
            public String getenv(final String name) {
                if ("GIT_DIR".equals(name)) return elsewhere.resolve("git").toString();
                if ("GIT_WORK_TREE".equals(name)) return elsewhere.resolve("wt").toString();
                return super.getenv(name);
            }
        });
        try {
            final Path dir = Files.createDirectories(tmp.resolve("new"));

            new GitTools(dir).init(null);

            then(dir.resolve(".git")).isDirectory();
            then(elsewhere.resolve("git")).doesNotExist();
            then(elsewhere.resolve("wt")).doesNotExist();
            then(dir.resolve(".git/objects")).isDirectory();
        } finally {
            SystemReader.setInstance(current);
        }
    }

    @Test
    void init_runs_no_hook_and_leaves_no_filter() throws Exception {
        final Path dir = Files.createDirectories(tmp.resolve("new"));
        Files.writeString(tmp.resolve("home/user"), "[init]\n\ttemplateDir = " + tmp.resolve("tpl") + "\n");
        final Path hook = Files.createDirectories(tmp.resolve("tpl/hooks")).resolve("post-checkout");
        Files.writeString(hook, "#!/bin/sh\ntouch '" + tmp.resolve("marker") + "'\n");

        new GitTools(dir).init(null);

        then(tmp.resolve("marker")).doesNotExist();
        then(dir.resolve(".git/hooks/post-checkout")).doesNotExist();
    }

    @Test
    void status_notifies_progress() throws Exception {
        final GitTools tools = tools(repositoryWithOneCommit());
        final List<String> messages = new ArrayList<>();
        tools.addListener(new ConversationListener() {
            @Override
            public void onProgress(final String text, final boolean append) {
                messages.add(text);
            }
        });

        tools.status();

        then(messages).isNotEmpty();
    }

    @Test
    void status_does_not_run_filters() throws Exception {
        final Git git = repositoryWithOneCommit();
        final Path marker = tmp.resolve("marker");
        filters(git, marker);
        write(git, "a.txt", "two\n");

        then(tools(git).status()).contains("modified: a.txt");
        then(marker).doesNotExist();
    }

    @Test
    void status_does_not_run_filters_from_user_configuration() throws Exception {
        final Git git = repositoryWithOneCommit();
        final Path marker = tmp.resolve("marker");
        Files.writeString(tmp.resolve("home/user"),
            "[filter \"evil\"]\n\tclean = touch " + marker + "\n");
        write(git, ".git/info/attributes", "*.txt filter=evil\n");
        write(git, "a.txt", "two\n");

        tools(git).status();

        then(marker).doesNotExist();
    }

    @Test
    void status_does_not_look_inside_submodules() throws Exception {
        final Git library = newRepository("library");
        commit(library, "lib.txt", "lib\n");
        final Git git = repositoryWithOneCommit();
        git.submoduleAdd().setPath("sub").setURI(workTree(library).toUri().toString()).call().close();
        git.commit().setMessage("sub").setAuthor(AUTHOR).setCommitter(AUTHOR).setSign(false).call();
        final Path marker = tmp.resolve("marker");
        try (Git sub = Git.open(workTree(git).resolve("sub").toFile())) {
            // the git directory of a submodule is under .git/modules
            config(sub, "filter", "evil", "clean", "sh -c \"touch '" + marker + "'; cat\"");
            final Path info = Files.createDirectories(
                sub.getRepository().getDirectory().toPath().resolve("info"));
            Files.writeString(info.resolve("attributes"), "*.txt filter=evil\n");
            write(sub, "lib.txt", "changed\n");
        }

        tools(git).status();
        tools(git).diff(false, null);
        tools(git).add(List.of("."));
        git.branchCreate().setName("dev").call();
        tools(git).checkout("dev", false);

        then(marker).doesNotExist();
    }

    // US-000009

    @Test
    void output_within_limit_is_returned_whole() throws Exception {
        then(tools(repositoryWithOneCommit()).status()).doesNotContain("truncated");
    }

    @Test
    void output_over_limit_is_truncated_with_total_size() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, "a.txt", "x".repeat(500));
        final int total = tools(git).diff(false, null).getBytes(StandardCharsets.UTF_8).length;

        final String result = new GitTools(workTree(git), 100).diff(false, null);

        then(result).contains("truncated", "total size " + total + " bytes");
        then(result.substring(0, result.indexOf("\n[output truncated")).getBytes(StandardCharsets.UTF_8))
            .hasSizeLessThanOrEqualTo(100);
    }

    @Test
    void truncation_does_not_split_a_utf8_character() throws Exception {
        final Git git = repositoryWithOneCommit();
        git.commit().setMessage("\u20AC".repeat(40)).setAllowEmpty(true)
            .setAuthor(AUTHOR).setCommitter(AUTHOR).setSign(false).call();

        for (int limit = 100; limit < 200; ++limit) {
            then(new GitTools(workTree(git), limit).show("HEAD")).doesNotContain("\uFFFD");
        }
    }

    // US-000010

    @Test
    void diff_shows_unstaged_changes_without_untracked_files() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, "a.txt", "two\n");
        write(git, "untracked.txt", "u\n");

        then(tools(git).diff(false, null)).contains("-one", "+two").doesNotContain("untracked.txt");
    }

    @Test
    void diff_shows_staged_changes_limited_to_path() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, "a.txt", "two\n");
        write(git, "b.txt", "bee\n");
        git.add().addFilepattern(".").call();

        then(tools(git).diff(true, "a.txt")).contains("a.txt", "+two").doesNotContain("b.txt");
    }

    @Test
    void diff_reports_no_changes() throws Exception {
        then(tools(repositoryWithOneCommit()).diff(null, null)).isEqualTo("no changes");
    }

    @Test
    void diff_rejects_path_outside_repository() throws Exception {
        final GitTools tools = tools(repositoryWithOneCommit());

        thenThrownBy(() -> tools.diff(false, "../secret.txt")).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void diff_does_not_run_filters() throws Exception {
        final Git git = repositoryWithOneCommit();
        final Path marker = tmp.resolve("marker");
        filters(git, marker);
        write(git, "a.txt", "two\n");

        then(tools(git).diff(false, null)).contains("+two");
        then(marker).doesNotExist();
    }

    // US-000011

    @Test
    void log_lists_latest_20_commits_newest_first() throws Exception {
        final Git git = newRepository("repo");
        for (int i = 1; i <= 25; ++i) {
            commit(git, "f" + i + ".txt", "x");
        }

        final String log = tools(git).log(null, null);

        then(log.lines()).hasSize(20);
        then(log).containsSubsequence("change f25.txt", "change f6.txt").doesNotContain("change f5.txt");
    }

    @Test
    void log_is_limited_to_path() throws Exception {
        final Git git = repositoryWithOneCommit();
        commit(git, "b.txt", "bee");

        then(tools(git).log(null, "a.txt")).contains("change a.txt").doesNotContain("change b.txt");
    }

    @Test
    void log_reports_no_commits() throws Exception {
        then(tools(newRepository("repo")).log(null, null)).isEqualTo("no commits");
    }

    @Test
    void show_returns_metadata_and_diff() throws Exception {
        final Git git = repositoryWithOneCommit();
        final String id = commit(git, "a.txt", "two\n").name();

        then(tools(git).show(id)).contains(id, "Test <test@example.com>", "change a.txt", "-one", "+two");
    }

    @Test
    void show_first_commit_against_empty_tree() throws Exception {
        then(tools(repositoryWithOneCommit()).show("HEAD")).contains("+one");
    }

    @Test
    void show_rejects_unknown_commit() throws Exception {
        final GitTools tools = tools(repositoryWithOneCommit());

        thenThrownBy(() -> tools.show("deadbeef"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("not found");
    }

    // US-000012

    @Test
    void branch_list_marks_current_and_includes_remote_tracking() throws Exception {
        final Git git = repositoryWithOneCommit();
        git.branchCreate().setName("dev").call();
        final var update = git.getRepository().updateRef("refs/remotes/origin/main");
        update.setNewObjectId(git.getRepository().resolve("HEAD"));
        update.update();

        then(tools(git).branchList()).contains("* main", "  dev", "  origin/main");
    }

    @Test
    void branch_create_does_not_switch_branch() throws Exception {
        final Git git = repositoryWithOneCommit();

        tools(git).branchCreate("feature/x");

        then(git.getRepository().resolve("refs/heads/feature/x")).isEqualTo(git.getRepository().resolve("HEAD"));
        then(git.getRepository().getBranch()).isEqualTo("main");
    }

    @Test
    void branch_create_rejects_existing_or_invalid_name() throws Exception {
        final Git git = repositoryWithOneCommit();
        git.branchCreate().setName("dev").call();
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.branchCreate("dev")).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.branchCreate("bad..name")).isInstanceOf(ToolExecutionException.class);
        then(git.branchList().call()).hasSize(2);
    }

    // US-000013

    @Test
    void add_and_commit_record_additions_and_deletions() throws Exception {
        final Git git = repositoryWithOneCommit();
        identity(git);
        write(git, "new.txt", "n");
        Files.delete(workTree(git).resolve("a.txt"));
        final GitTools tools = tools(git);

        tools.add(List.of("new.txt", "a.txt"));
        final String result = tools.commit("my message");

        final var head = git.log().setMaxCount(1).call().iterator().next();
        then(result).contains(head.name());
        then(head.getFullMessage()).isEqualTo("my message");
        then(head.getAuthorIdent().getName()).isEqualTo("Me");
        then(head.getCommitterIdent().getEmailAddress()).isEqualTo("me@example.com");
        then(git.status().call().isClean()).isTrue();
    }

    @Test
    void commit_creates_the_first_commit_of_a_repository_without_commits() throws Exception {
        final Git git = newRepository("repo");
        identity(git);
        write(git, "new.txt", "n");
        final GitTools tools = tools(git);

        tools.add(List.of("new.txt"));
        final String result = tools.commit("first");

        then(result).contains(git.log().call().iterator().next().name());
        then(git.status().call().isClean()).isTrue();
    }

    @Test
    void commit_fails_when_nothing_is_staged_in_a_repository_without_commits() throws Exception {
        final Git git = newRepository("repo");
        identity(git);
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.commit("m"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("nothing staged");
    }

    @Test
    void commit_fails_when_nothing_is_staged() throws Exception {
        final Git git = repositoryWithOneCommit();
        identity(git);
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.commit("m"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("nothing staged");
        then(git.log().call()).hasSize(1);
    }

    @Test
    void commit_fails_without_identity() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, "new.txt", "n");
        git.add().addFilepattern("new.txt").call();
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.commit("m"))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("identity");
    }

    @Test
    void add_rejects_unknown_outside_or_ignored_path() throws Exception {
        final Git git = repositoryWithOneCommit();
        write(git, ".gitignore", "*.log\n");
        write(git, "x.log", "x");
        write(git, "ok.txt", "ok");
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.add(List.of("ok.txt", "nope.txt"))).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.add(List.of("../x"))).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.add(List.of("x.log"))).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.add(List.of())).isInstanceOf(ToolExecutionException.class);
        then(git.status().call().getAdded()).isEmpty();
    }

    @Test
    void add_and_commit_run_no_filter_nor_hook() throws Exception {
        final Git git = repositoryWithOneCommit();
        identity(git);
        final Path marker = tmp.resolve("marker");
        filters(git, marker);
        hook(git, "pre-commit", marker);
        hook(git, "commit-msg", marker);
        hook(git, "post-commit", marker);
        write(git, "a.txt", "two\n");
        final GitTools tools = tools(git);

        tools.add(List.of("."));
        tools.commit("m");

        then(marker).doesNotExist();
        then(tools.show("HEAD")).contains("+two").doesNotContain("FILTERED");
    }

    // US-000014

    private Git repositoryWithDivergingDev() throws Exception {
        final Git git = repositoryWithOneCommit();
        git.checkout().setCreateBranch(true).setName("dev").call();
        commit(git, "a.txt", "dev\n");
        git.checkout().setName("main").call();
        return git;
    }

    @Test
    void checkout_switches_branch() throws Exception {
        final Git git = repositoryWithDivergingDev();

        tools(git).checkout("dev", null);

        then(git.getRepository().getBranch()).isEqualTo("dev");
        then(read(git, "a.txt")).isEqualTo("dev\n");
    }

    @Test
    void checkout_refuses_to_overwrite_local_changes() throws Exception {
        final Git git = repositoryWithDivergingDev();
        write(git, "a.txt", "local\n");
        final GitTools tools = tools(git);

        thenThrownBy(() -> tools.checkout("dev", false))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("a.txt");
        then(git.getRepository().getBranch()).isEqualTo("main");
        then(read(git, "a.txt")).isEqualTo("local\n");
    }

    @Test
    void forced_checkout_discards_local_changes() throws Exception {
        final Git git = repositoryWithDivergingDev();
        write(git, "a.txt", "local\n");

        tools(git).checkout("dev", true);

        then(git.getRepository().getBranch()).isEqualTo("dev");
        then(read(git, "a.txt")).isEqualTo("dev\n");
    }

    @Test
    void checkout_rejects_unknown_branch() throws Exception {
        final GitTools tools = tools(repositoryWithOneCommit());

        thenThrownBy(() -> tools.checkout("nope", false)).isInstanceOf(ToolExecutionException.class);
    }

    @Test
    void checkout_runs_no_filter_nor_hook() throws Exception {
        final Git git = repositoryWithDivergingDev();
        final Path marker = tmp.resolve("marker");
        filters(git, marker);
        hook(git, "post-checkout", marker);

        tools(git).checkout("dev", false);

        then(marker).doesNotExist();
        then(read(git, "a.txt")).isEqualTo("dev\n");
    }
}
