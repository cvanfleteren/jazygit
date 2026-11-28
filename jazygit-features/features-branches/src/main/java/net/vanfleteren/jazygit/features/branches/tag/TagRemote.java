package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.kernel.state.Repo;

/**
 * The remote tags are pushed to and deleted on (ADR 216): where the checked out branch is pushed, its upstream's
 * remote or the one it is pushed to without one; with HEAD detached, {@code remote.pushDefault}, else {@code origin},
 * else the base remote. Not the base remote first: in a fork, that is the project, where one does not push (ADR 215).
 */
public final class TagRemote {

    private TagRemote() {}

    /**
     * The remote of {@code repo} its tags go to; none when it has no remote.
     */
    public static Option<RemoteName> of(Repo repo) {
        RemoteSetup setup = repo.remoteSetup();
        return repo.currentBranch()
                .map(Branch::pushTarget)
                .map(RemoteBranch::remote)
                .filter(setup.remotes()::contains)
                .orElse(setup::pushRemote);
    }
}
