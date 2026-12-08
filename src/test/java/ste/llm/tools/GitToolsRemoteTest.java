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

import dev.langchain4j.exception.ToolExecutionException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.ObjectId;
import static org.assertj.core.api.BDDAssertions.then;
import static org.assertj.core.api.BDDAssertions.thenThrownBy;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ste.llm.chat.model.ConversationListener;

class GitToolsRemoteTest extends GitTestSupport {

    private GitHttpsServer server;
    private Git remote;   // bare repository published by the server
    private Git other;    // somebody else's clone
    private Git local;    // the repository the tools work on

    @BeforeEach
    void set_up_remote() throws Exception {
        final Path root = Files.createDirectories(tmp.resolve("server"));
        server = new GitHttpsServer(root);
        remote = Git.init().setBare(true).setDirectory(root.resolve("repo.git").toFile())
            .setInitialBranch("main").call();
        Git.init().setBare(true).setDirectory(root.resolve("evil.git").toFile())
            .setInitialBranch("main").call().close();

        final String bare = remote.getRepository().getDirectory().toURI().toString();
        other = newRepository("other");
        commit(other, "a.txt", "one\n");
        other.push().setRemote(bare).add("main").call();

        local = Git.cloneRepository().setURI(bare).setDirectory(tmp.resolve("local").toFile()).call();
        config(local, "remote", "origin", "url", server.url("repo.git"));
    }

    @AfterEach
    void shut_down() {
        server.close();
    }

    private GitTools tools() throws Exception {
        return tools(server.url("repo.git"), null, null);
    }

    private GitTools tools(final String allowed, final String user, final String token) throws Exception {
        return new GitTools(workTree(local).toString(), allowed, user, token, 100_000);
    }

    private ObjectId remoteCommit(final String content) throws Exception {
        final ObjectId id = commit(other, "a.txt", content);
        other.push().setRemote(remote.getRepository().getDirectory().toURI().toString()).add("main").call();
        return id;
    }

    private ObjectId remoteHead() throws Exception {
        return remote.getRepository().resolve("refs/heads/main");
    }

    private ObjectId head() throws Exception {
        return local.getRepository().resolve("HEAD");
    }

    private void hook(final String name, final Path marker) throws Exception {
        final Path hook = workTree(local).resolve(".git/hooks/" + name);
        Files.createDirectories(hook.getParent());
        Files.writeString(hook, "#!/bin/sh\ntouch '" + marker + "'\n");
        Files.setPosixFilePermissions(hook, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    // US-000015

    @Test
    void fetch_updates_remote_tracking_branches() throws Exception {
        final ObjectId id = remoteCommit("two\n");

        final String result = tools().fetch(null);

        then(local.getRepository().resolve("refs/remotes/origin/main")).isEqualTo(id);
        then(result).contains("origin/main");
        then(tools().fetch("origin")).contains("up to date");
    }

    @Test
    void allowed_url_ignores_trailing_slash_and_dot_git() throws Exception {
        tools(server.url("repo/"), null, null).fetch(null);

        then(server.requests).isNotEmpty();
    }

    @Test
    void fetch_rejects_a_changed_remote_without_connecting() throws Exception {
        config(local, "remote", "origin", "url", server.url("evil.git"));
        final GitTools tools = tools();

        thenThrownBy(() -> tools.fetch(null))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("not the allowed");
        then(server.requests).isEmpty();
    }

    @Test
    void fetch_rejects_insteadOf_rewrite_without_connecting() throws Exception {
        config(local, "url", server.url("evil.git"), "insteadOf", server.url("repo.git"));
        final GitTools tools = tools();

        thenThrownBy(() -> tools.fetch(null)).isInstanceOf(ToolExecutionException.class);
        then(server.requests).isEmpty();
    }

    @Test
    void fetch_does_not_follow_redirects() throws Exception {
        config(local, "remote", "origin", "url", server.url("moved/repo.git"));
        config(local, "http", null, "followRedirects", "true");
        config(local, "http", server.url("moved/repo.git"), "followRedirects", "true");
        final GitTools tools = tools(server.url("moved/repo.git"), null, null);

        thenThrownBy(() -> tools.fetch(null)).isInstanceOf(ToolExecutionException.class);
        then(server.requests).allMatch(path -> path.startsWith("/moved/"));
    }

    @Test
    void remote_operations_are_refused_without_allowed_url() throws Exception {
        final GitTools tools = new GitTools(workTree(local).toString());

        thenThrownBy(() -> tools.fetch(null)).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.pull()).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.push(null, null, false)).isInstanceOf(ToolExecutionException.class);
        then(server.requests).isEmpty();
    }

    @Test
    void non_https_remotes_and_unknown_remote_names_are_refused() throws Exception {
        final GitTools tools = tools();

        for (String url : List.of(server.url("repo.git").replace("https:", "http:"),
                "ssh://git@localhost/repo.git", remote.getRepository().getDirectory().getPath())) {
            config(local, "remote", "origin", "url", url);
            thenThrownBy(() -> tools.fetch(null)).isInstanceOf(ToolExecutionException.class);
        }
        // a URL given as remote name must not be used as a URL
        thenThrownBy(() -> tools.fetch(server.url("evil.git"))).isInstanceOf(ToolExecutionException.class);
        then(server.requests).isEmpty();
    }

    @Test
    void fetch_does_not_recurse_into_submodules() throws Exception {
        other.submoduleAdd().setPath("sub").setURI(remote.getRepository().getDirectory().toURI().toString()).call().close();
        other.commit().setMessage("sub").setAuthor(AUTHOR).setCommitter(AUTHOR).setSign(false).call();
        other.push().setRemote(remote.getRepository().getDirectory().toURI().toString()).add("main").call();
        local.fetch().setRemote(remote.getRepository().getDirectory().toURI().toString())
            .setRefSpecs("refs/heads/main:refs/heads/tmp").call();
        local.merge().include(local.getRepository().resolve("refs/heads/tmp")).call();
        local.submoduleInit().call();
        local.submoduleUpdate().call();
        config(local, "fetch", null, "recurseSubmodules", "true");
        try (Git sub = Git.open(workTree(local).resolve("sub").toFile())) {
            config(sub, "remote", "origin", "url", server.url("evil.git"));
        }

        tools().fetch(null);

        then(server.requests).noneMatch(path -> path.startsWith("/evil"));
    }

    @Test
    void certificates_are_verified_whatever_the_configuration() throws Exception {
        server.distrust();
        config(local, "http", null, "sslVerify", "false");
        config(local, "http", server.url("repo.git"), "sslVerify", "false");
        commit(local, "b.txt", "bee\n");
        final ObjectId before = remoteHead();
        final GitTools tools = tools(server.url("repo.git"), "me", "s3cr3t-token");

        thenThrownBy(() -> tools.fetch(null)).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.push(null, null, true)).isInstanceOf(ToolExecutionException.class);
        then(server.requests).isEmpty();
        then(remoteHead()).isEqualTo(before);
    }

    // US-000016

    @Test
    void fetch_authenticates_with_the_token() throws Exception {
        server.requireCredentials("me", "s3cr3t-token");
        final ObjectId id = remoteCommit("two\n");

        tools(server.url("repo.git"), "me", "s3cr3t-token").fetch(null);

        then(local.getRepository().resolve("refs/remotes/origin/main")).isEqualTo(id);
    }

    @Test
    void wrong_or_missing_credentials_fail_without_disclosing_the_token() throws Exception {
        server.requireCredentials("me", "right");
        final List<String> output = new ArrayList<>();
        final GitTools wrong = tools(server.url("repo.git"), "me", "s3cr3t-token");
        wrong.addListener(new ConversationListener() {
            @Override
            public void onProgress(final String text, final boolean append) {
                output.add(text);
            }
        });
        final Handler handler = new Handler() {
            @Override
            public void publish(final LogRecord record) {
                output.add(String.valueOf(record.getMessage()));
            }
            @Override
            public void flush() {
            }
            @Override
            public void close() {
            }
        };
        Logger.getLogger("").addHandler(handler);

        try {
            thenThrownBy(() -> wrong.fetch(null)).isInstanceOf(ToolExecutionException.class)
                .satisfies(e -> output.add(e.toString()));
            thenThrownBy(() -> tools().fetch(null)).isInstanceOf(ToolExecutionException.class);
        } finally {
            Logger.getLogger("").removeHandler(handler);
        }

        then(output).noneMatch(line -> line.contains("s3cr3t-token"));
    }

    // US-000017

    @Test
    void pull_fast_forwards() throws Exception {
        final ObjectId id = remoteCommit("two\n");

        tools().pull();

        then(head()).isEqualTo(id);
        then(read(local, "a.txt")).isEqualTo("two\n");
        then(tools().pull()).contains("up to date");
    }

    @Test
    void pull_refuses_diverged_branches_whatever_the_configuration() throws Exception {
        remoteCommit("two\n");
        final ObjectId mine = commit(local, "b.txt", "mine\n");
        config(local, "pull", null, "rebase", "true");
        config(local, "branch", "main", "mergeoptions", "--squash");
        final GitTools tools = tools();

        thenThrownBy(() -> tools.pull())
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("fast-forward");
        then(head()).isEqualTo(mine);
        then(local.status().call().isClean()).isTrue();
    }

    @Test
    void pull_fails_without_upstream() throws Exception {
        local.checkout().setCreateBranch(true).setName("lonely").call();
        final GitTools tools = tools();

        thenThrownBy(() -> tools.pull())
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("upstream");
    }

    @Test
    void pull_runs_no_filter_nor_hook() throws Exception {
        remoteCommit("two\n");
        final Path marker = tmp.resolve("marker");
        config(local, "filter", "evil", "smudge", "touch " + marker);
        write(local, ".git/info/attributes", "*.txt filter=evil\n");
        hook("post-merge", marker);

        tools().pull();

        then(read(local, "a.txt")).isEqualTo("two\n");
        then(marker).doesNotExist();
    }

    // US-000018

    @Test
    void push_sends_the_current_branch() throws Exception {
        final ObjectId id = commit(local, "b.txt", "bee\n");

        final String result = tools().push(null, null, null);

        then(remoteHead()).isEqualTo(id);
        then(result).contains("main");
    }

    @Test
    void rejected_push_leaves_the_remote_unchanged() throws Exception {
        final ObjectId theirs = remoteCommit("two\n");
        commit(local, "b.txt", "bee\n");
        final GitTools tools = tools();

        thenThrownBy(() -> tools.push(null, null, false))
            .isInstanceOf(ToolExecutionException.class).hasMessageContaining("rejected");
        then(remoteHead()).isEqualTo(theirs);
    }

    @Test
    void forced_push_overwrites_the_remote() throws Exception {
        remoteCommit("two\n");
        final ObjectId mine = commit(local, "b.txt", "bee\n");

        tools().push("origin", "main", true);

        then(remoteHead()).isEqualTo(mine);
    }

    @Test
    void push_rejects_a_different_pushurl_without_connecting() throws Exception {
        commit(local, "b.txt", "bee\n");
        final GitTools tools = tools();

        config(local, "remote", "origin", "pushurl", server.url("evil.git"));
        thenThrownBy(() -> tools.push(null, null, false)).isInstanceOf(ToolExecutionException.class);
        thenThrownBy(() -> tools.push(null, null, true)).isInstanceOf(ToolExecutionException.class);

        // several URLs, only one of which is allowed
        local.getRepository().getConfig().setStringList("remote", "origin", "pushurl",
            List.of(server.url("repo.git"), server.url("evil.git")));
        local.getRepository().getConfig().save();
        thenThrownBy(() -> tools.push(null, null, false)).isInstanceOf(ToolExecutionException.class);

        then(server.requests).isEmpty();
    }

    @Test
    void push_runs_no_hook() throws Exception {
        commit(local, "b.txt", "bee\n");
        final Path marker = tmp.resolve("marker");
        hook("pre-push", marker);

        tools().push(null, null, false);

        then(marker).doesNotExist();
    }
}
