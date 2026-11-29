package net.vanfleteren.jazygit.features.branches.remote.remove;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Branch;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Repo;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * Asking to confirm removing {@code remote}, saying what goes with it.
 *
 * @param configured whether a {@code remote.<name>} section configures it; without one, only the remote-tracking
 *                   branches left of it are there to go (ADR 218)
 * @param branches  how many remote-tracking branches it has, which go
 * @param following how many local branches follow one of them, which then follow nothing
 * @param base      whether it is the base remote, which another one then becomes (ADR 215)
 */
public record RemoveRemotePopup(RemoteName remote, boolean configured, int branches, int following, boolean base)
        implements Popup {

    /**
     * Asking to remove {@code remote} of {@code repo}, with what goes with it as far as it was read.
     */
    public static RemoveRemotePopup of(Repo repo, RemoteName remote) {
        int branches = repo.remoteBranches()
                .toOption()
                .map(refs -> refs.count(ref -> ref.branch().remote().equals(remote)))
                .getOrElse(0);
        int following = repo.branches()
                .toOption()
                .map(all -> all.count(branch -> follows(branch, remote)))
                .getOrElse(0);
        return new RemoveRemotePopup(
                remote,
                repo.remoteSetup().configured(remote),
                branches,
                following,
                repo.remoteSetup().base().contains(remote));
    }

    /**
     * Whether {@code branch} follows a branch of {@code remote}, there or gone from there.
     */
    private static boolean follows(Branch branch, RemoteName remote) {
        return branch.remoteUpstream()
                .orElse(() -> branch.goneUpstream()
                        .flatMap(gone ->
                                gone instanceof BranchRef.Remote(RemoteBranch on) ? Option.of(on) : Option.none()))
                .exists(upstream -> upstream.remote().equals(remote));
    }
}
