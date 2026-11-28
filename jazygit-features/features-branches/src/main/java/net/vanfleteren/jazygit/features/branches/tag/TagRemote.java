package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.kernel.state.Repo;

/**
 * The remote tags are pushed to and deleted on (ADR 216): where git pushes the checked out branch, in git's own order
 * ({@code pushremote_for_branch}): its {@code branch.<name>.pushRemote}, else {@code remote.pushDefault}, else the
 * remote of its upstream; then {@code origin}, else the base remote. Not the base remote first: in a fork, that is the
 * project, where one does not push (ADR 215); nor the upstream's remote before {@code remote.pushDefault}, which in a
 * triangular fork, following the project and pushing to the fork, is the project too.
 */
public final class TagRemote {

    private TagRemote() {}

    /**
     * The remote of {@code repo} its tags go to; none when it has no remote. A remote that is not there is passed over.
     */
    public static Option<RemoteName> of(Repo repo) {
        RemoteSetup setup = repo.remoteSetup();
        Option<Branch> current = repo.currentBranch();
        return List.of(
                        current.flatMap(branch -> setup.pushRemotes().get(branch.name())),
                        setup.pushDefault(),
                        current.flatMap(Branch::remoteUpstream).map(RemoteBranch::remote),
                        Option.of(RemoteBranch.DEFAULT_REMOTE),
                        setup.base())
                .flatMap(candidate -> candidate)
                .find(setup.remotes()::contains);
    }
}
