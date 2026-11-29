package net.vanfleteren.jazygit.features.branches.remote;

import net.vanfleteren.jazygit.features.branches.remote.content.RemoteSource;
import net.vanfleteren.jazygit.features.branches.remote.edit.EditRemoteAction;
import net.vanfleteren.jazygit.features.branches.remote.fetch.FetchRemoteAction;
import net.vanfleteren.jazygit.features.branches.remote.remove.RemoveRemoteAction;
import net.vanfleteren.jazygit.kernel.ui.Feature;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * The remotes, which the remotes tab of the branches pane lists (ADR 218): opened for their branches, added, edited,
 * removed and fetched one at a time. The keys on a remote are bound in {@link Scopes#REMOTES}; the list is the pane's
 * own, as the remote branches below it are what the other branch operations act on. Adding an operation is adding its
 * subpackage, and listing its action here.
 */
public final class RemoteFeature {

    /**
     * Opening and closing a remote, the operations, in the order their keys are listed, and what the content panel
     * shows of the highlighted remote.
     */
    public static final Feature FEATURE = Feature.of(
                    RemotesAction.ACTION, EditRemoteAction.ACTION, RemoveRemoteAction.ACTION, FetchRemoteAction.ACTION)
            .showing(new RemoteSource());

    private RemoteFeature() {}
}
