package net.vanfleteren.jazygit.features.branches.remote.remove;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Removing a remote, once confirmed (ADR 218).
 */
public final class RemoveRemoteUpdate {

    private RemoveRemoteUpdate() {}

    public static Next update(Model model, RemoveRemoteMsg msg) {
        return switch (msg) {
            case RemoveRemoteMsg.Requested(RemoteName remote) ->
                PopupUpdate.ask(model, RemoveRemotePopup.of(model.repo(), remote));
            case RemoveRemoteMsg.Confirmed() ->
                PopupUpdate.confirm(
                        model,
                        RemoveRemotePopup.class,
                        popup -> Option.of(new RemoveRemoteCmd(popup.remote(), popup.configured())));
        };
    }
}
