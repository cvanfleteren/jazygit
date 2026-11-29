package net.vanfleteren.jazygit.features.branches.remote.remove;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.branches.StubRemotes;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteRef;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Upstream;
import net.vanfleteren.jazygit.features.branches.remote.RemoteError;
import net.vanfleteren.jazygit.features.branches.remote.edit.EditRemoteMsg;
import net.vanfleteren.jazygit.features.branches.remote.edit.RemoteNamePopup;
import net.vanfleteren.jazygit.features.branches.remote.fetch.FetchRemoteCmd;
import net.vanfleteren.jazygit.features.branches.remote.fetch.FetchRemoteMsg;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update;
import org.junit.jupiter.api.Test;

/**
 * Removing a remote once confirmed, and fetching one right away (ADR 218).
 */
class RemoveRemoteTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName UPSTREAM = new RemoteName("upstream");
    private static final RemoteName GONE = new RemoteName("gone");

    /**
     * Two remotes, origin the base: origin has two branches, which one local branch follows; upstream has one. The
     * branch of gone is what is left of a remote whose configuration went.
     */
    private static final Model REMOTES = loaded().mapRepo(repo -> repo.withRemoteSetup(new RemoteSetup(
                    Option.of(ORIGIN),
                    Option.none(),
                    HashMap.empty(),
                    HashSet.of(ORIGIN, UPSTREAM, GONE),
                    HashMap.of(
                            ORIGIN,
                            RemoteAddress.of(new RemoteUrl("https://example.com/a.git")),
                            UPSTREAM,
                            RemoteAddress.of(new RemoteUrl("https://example.com/b.git")))))
            .withRemoteBranches(new Loadable.Loaded<>(
                    List.of(ref(ORIGIN, "main"), ref(ORIGIN, "feature"), ref(UPSTREAM, "main"), ref(GONE, "old"))))
            .withBranches(new Loadable.Loaded<>(List.of(
                    Fixtures.branch(
                            new BranchName("main"),
                            true,
                            new Sha("1"),
                            Instant.EPOCH,
                            true,
                            true,
                            Option.of(new Upstream(
                                    new BranchRef.Remote(new RemoteBranch(ORIGIN, new BranchName("main"))), 0, 0))),
                    Fixtures.branch(new BranchName("alone"), false, new Sha("2"))))));

    private static RemoteRef ref(RemoteName remote, String branch) {
        return new RemoteRef(new RemoteBranch(remote, new BranchName(branch)), new Sha("1"), Instant.EPOCH);
    }

    @Test
    void theQuestionSaysWhatGoesWithTheRemote() {
        assertEquals(
                Option.of(new RemoveRemotePopup(ORIGIN, true, 2, 1, true)),
                Update.update(REMOTES, new RemoveRemoteMsg.Requested(ORIGIN))
                        .model()
                        .popup());
        assertEquals(
                Option.of(new RemoveRemotePopup(UPSTREAM, true, 1, 0, false)),
                Update.update(REMOTES, new RemoveRemoteMsg.Requested(UPSTREAM))
                        .model()
                        .popup());
    }

    @Test
    void confirmedTheRemoteIsRemovedThroughGit() {
        Model asked =
                Update.update(REMOTES, new RemoveRemoteMsg.Requested(UPSTREAM)).model();
        Update.Next confirmed = Update.update(asked, new RemoveRemoteMsg.Confirmed());
        java.util.List<RemoteName> removed = new java.util.ArrayList<>();
        StubRemotes remotes = new StubRemotes() {
            @Override
            public Either<GitFailure, List<ExecutedCommand>> remove(RemoteName name) {
                removed.add(name);
                return StubGit.ran("git remote remove");
            }
        };

        assertEquals(List.of(new RemoveRemoteCmd(UPSTREAM, true)), confirmed.cmds());
        new RemoveRemoteCmd(UPSTREAM, true).perform(StubGit.of().withRemotes(remotes));
        assertEquals(java.util.List.of(UPSTREAM), removed);
    }

    @Test
    void aRemoteNoConfigurationNamesLosesTheBranchesLeftOfIt() {
        Model asked =
                Update.update(REMOTES, new RemoveRemoteMsg.Requested(GONE)).model();
        Update.Next confirmed = Update.update(asked, new RemoveRemoteMsg.Confirmed());
        java.util.List<String> ran = new java.util.ArrayList<>();
        StubRemotes remotes = new StubRemotes() {
            @Override
            public Either<GitFailure, List<ExecutedCommand>> remove(RemoteName name) {
                ran.add("remove " + name.value());
                return StubGit.ran("git remote remove");
            }

            @Override
            public Either<GitFailure, List<ExecutedCommand>> removeLeftovers(RemoteName name) {
                ran.add("leftovers " + name.value());
                return StubGit.ran("git update-ref -d");
            }
        };

        assertEquals(Option.of(new RemoveRemotePopup(GONE, false, 1, 0, false)), asked.popup());
        assertEquals(List.of(new RemoveRemoteCmd(GONE, false)), confirmed.cmds());
        new RemoveRemoteCmd(GONE, false).perform(StubGit.of().withRemotes(remotes));
        assertEquals(java.util.List.of("leftovers gone"), ran);
    }

    @Test
    void aRemoteNoConfigurationNamesIsNeitherEditedNorFetchedSayingWhy() {
        Update.Next edited = Update.update(REMOTES, new EditRemoteMsg.EditRequested(GONE));
        Update.Next fetched = Update.update(REMOTES, new FetchRemoteMsg.Requested(GONE));

        assertEquals(Option.none(), edited.model().popup(RemoteNamePopup.class));
        assertEquals(
                Option.of(new RemoteError.NotConfigured(GONE)),
                edited.model().outcome().error());
        assertEquals(List.empty(), fetched.cmds());
        assertEquals(
                Option.of(new RemoteError.NotConfigured(GONE)),
                fetched.model().outcome().error());
    }

    @Test
    void fetchingARemoteRunsAtOnceAsTheUserAskedForIt() {
        java.util.List<RemoteName> fetched = new java.util.ArrayList<>();
        StubRemotes remotes = new StubRemotes() {
            @Override
            public Either<GitFailure, List<ExecutedCommand>> fetchNow(RemoteName remote) {
                fetched.add(remote);
                return StubGit.ran("git fetch");
            }
        };

        assertEquals(
                List.of(new FetchRemoteCmd(ORIGIN)),
                Update.update(REMOTES, new FetchRemoteMsg.Requested(ORIGIN)).cmds());
        new FetchRemoteCmd(ORIGIN).perform(StubGit.of().withRemotes(remotes));
        assertEquals(java.util.List.of(ORIGIN), fetched);
    }
}
