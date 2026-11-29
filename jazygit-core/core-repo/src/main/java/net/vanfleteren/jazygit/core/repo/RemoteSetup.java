package net.vanfleteren.jazygit.core.repo;

import io.vavr.collection.HashMap;
import io.vavr.collection.HashSet;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.collection.Set;
import io.vavr.control.Option;

/**
 * Which remotes a repository's branches go by, as read with the branches (ADR 215).
 *
 * @param base        the base remote ({@link BaseRemote}); none when the repository has no remote
 * @param pushDefault {@code remote.pushDefault}
 * @param pushRemotes {@code branch.<name>.pushRemote}, by the branch
 * @param remotes     the remotes of the repository
 * @param addresses   where each remote its configuration names is, by its name (ADR 218)
 */
public record RemoteSetup(
        Option<RemoteName> base,
        Option<RemoteName> pushDefault,
        Map<BranchName, RemoteName> pushRemotes,
        Set<RemoteName> remotes,
        Map<RemoteName, RemoteAddress> addresses) {

    /**
     * No remote at all, as before the branches are read.
     */
    public static final RemoteSetup NONE =
            new RemoteSetup(Option.none(), Option.none(), HashMap.empty(), HashSet.empty());

    /**
     * A repository whose only configuration is the remote {@code origin}.
     */
    public static final RemoteSetup ORIGIN = of(RemoteBranch.DEFAULT_REMOTE);

    /**
     * The remotes {@code remotes}, at no address known.
     */
    public RemoteSetup(
            Option<RemoteName> base,
            Option<RemoteName> pushDefault,
            Map<BranchName, RemoteName> pushRemotes,
            Set<RemoteName> remotes) {
        this(base, pushDefault, pushRemotes, remotes, HashMap.empty());
    }

    /**
     * A repository whose base remote is {@code base} and that sets nothing else.
     */
    public static RemoteSetup of(RemoteName base) {
        return new RemoteSetup(Option.of(base), Option.none(), HashMap.empty(), HashSet.of(base));
    }

    /**
     * The remote {@code branch} is pushed to when it follows nothing: the one set for it, else
     * {@code remote.pushDefault}, else {@code origin} when there is one, as git does, else the base remote. The base is
     * what to compare with; in a fork it is the project, not where one pushes.
     */
    public Option<RemoteName> pushRemote(BranchName branch) {
        return pushRemotes.get(branch).orElse(this::pushRemote);
    }

    /**
     * The remote pushed to when no branch says where: {@code remote.pushDefault}, else {@code origin} when there is
     * one, as git does, else the base remote.
     */
    public Option<RemoteName> pushRemote() {
        return pushDefault
                .orElse(() -> Option.of(RemoteBranch.DEFAULT_REMOTE).filter(remotes::contains))
                .orElse(() -> base);
    }

    /**
     * The remotes, by name, as git lists them.
     */
    public List<RemoteName> listed() {
        return remotes.toList().sorted();
    }

    /**
     * Whether a {@code remote.<name>} section configures {@code remote}; one only its remote-tracking branches name
     * is what is left of a remote whose configuration went, which git does not know as a remote any more.
     */
    public boolean configured(RemoteName remote) {
        return addresses.containsKey(remote);
    }

    /**
     * Where {@code remote} is, as far as its configuration says.
     */
    public RemoteAddress address(RemoteName remote) {
        return addresses.get(remote).getOrElse(RemoteAddress.UNKNOWN);
    }
}
