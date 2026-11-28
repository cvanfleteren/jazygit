package net.vanfleteren.jazygit.features.branches.tag;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.repo.AllBranches;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tracking;
import net.vanfleteren.jazygit.core.repo.Upstream;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import org.junit.jupiter.api.Test;

/**
 * Which remote the tags go to (ADR 216): where the checked out branch is pushed, not the base remote first, which in a
 * fork is the project.
 */
class TagRemoteTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName UPSTREAM = new RemoteName("upstream");
    private static final RemoteName FORK = new RemoteName("fork");
    private static final BranchName MAIN = new BranchName("main");
    // A fork: the pull requests, and so the base, are on upstream; one pushes to origin.
    private static final RemoteSetup FORKED =
            new RemoteSetup(Option.of(UPSTREAM), Option.none(), HashMap.empty(), HashSet.of(ORIGIN, UPSTREAM, FORK));

    @Test
    void theRemoteOfTheUpstreamOfTheCheckedOutBranch() {
        Branch following = branch(
                true,
                new Tracking.Tracks(new Upstream(new BranchRef.Remote(new RemoteBranch(FORK, MAIN)), 0, 0)),
                Option.of(ORIGIN));

        assertEquals(
                Option.of(FORK), TagRemote.of(read(List.of(following), FORKED).repo()));
    }

    @Test
    void inATriangularForkThePushDefaultWinsOverTheUpstreamAsGitHasIt() {
        // main follows the project's main, and pushes go to the fork, as git push would.
        Branch following = branch(
                true,
                new Tracking.Tracks(new Upstream(new BranchRef.Remote(new RemoteBranch(UPSTREAM, MAIN)), 0, 0)),
                Option.of(ORIGIN));
        RemoteSetup triangular =
                new RemoteSetup(Option.of(UPSTREAM), Option.of(ORIGIN), HashMap.empty(), HashSet.of(ORIGIN, UPSTREAM));

        assertEquals(
                Option.of(ORIGIN),
                TagRemote.of(read(List.of(following), triangular).repo()));
    }

    @Test
    void theBranchsOwnPushRemoteWinsOverThePushDefault() {
        Branch following = branch(
                true,
                new Tracking.Tracks(new Upstream(new BranchRef.Remote(new RemoteBranch(UPSTREAM, MAIN)), 0, 0)),
                Option.of(FORK));
        RemoteSetup own = new RemoteSetup(
                Option.of(UPSTREAM), Option.of(ORIGIN), HashMap.of(MAIN, FORK), HashSet.of(ORIGIN, UPSTREAM, FORK));

        assertEquals(Option.of(FORK), TagRemote.of(read(List.of(following), own).repo()));
    }

    @Test
    void withoutAnUpstreamTheRemoteTheBranchIsPushedToNotTheBase() {
        Branch alone = branch(true, new Tracking.None(), Option.of(ORIGIN));

        assertEquals(
                Option.of(ORIGIN), TagRemote.of(read(List.of(alone), FORKED).repo()));
    }

    @Test
    void detachedThePushDefaultElseOriginElseTheBase() {
        Branch notCheckedOut = branch(false, new Tracking.None(), Option.of(FORK));
        RemoteSetup pushDefault = new RemoteSetup(
                Option.of(UPSTREAM), Option.of(FORK), HashMap.empty(), HashSet.of(ORIGIN, UPSTREAM, FORK));
        RemoteSetup onlyUpstream =
                new RemoteSetup(Option.of(UPSTREAM), Option.none(), HashMap.empty(), HashSet.of(UPSTREAM));

        assertEquals(
                List.of(Option.of(FORK), Option.of(ORIGIN), Option.of(UPSTREAM)),
                List.of(pushDefault, FORKED, onlyUpstream)
                        .map(setup ->
                                TagRemote.of(read(List.of(notCheckedOut), setup).repo())));
    }

    @Test
    void aRemoteThatIsNotThereIsNotPushedTo() {
        Branch alone = branch(true, new Tracking.None(), Option.of(new RemoteName("gone")));
        RemoteSetup gone = new RemoteSetup(
                Option.of(UPSTREAM),
                Option.of(new RemoteName("gone")),
                HashMap.of(MAIN, new RemoteName("gone")),
                HashSet.of(ORIGIN, UPSTREAM));

        assertEquals(Option.of(ORIGIN), TagRemote.of(read(List.of(alone), gone).repo()));
        assertEquals(
                Option.none(),
                TagRemote.of(read(List.of(alone), RemoteSetup.NONE).repo()));
    }

    private static Branch branch(boolean current, Tracking tracking, Option<RemoteName> pushRemote) {
        return new Branch(
                MAIN,
                current,
                new Sha("aaaa"),
                Instant.EPOCH,
                Option.none(),
                true,
                false,
                tracking,
                Option.none(),
                pushRemote);
    }

    private static Model read(List<Branch> branches, RemoteSetup setup) {
        return Update.update(
                        TestModels.loaded(), TestModels.branchesLoaded(new AllBranches(branches, List.empty(), setup)))
                .model();
    }
}
