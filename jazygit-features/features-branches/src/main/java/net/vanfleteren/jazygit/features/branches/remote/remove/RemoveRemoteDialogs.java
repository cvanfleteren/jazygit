package net.vanfleteren.jazygit.features.branches.remote.remove;

import io.vavr.collection.List;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;

/**
 * The popup of removing a remote.
 */
public final class RemoveRemoteDialogs {

    /**
     * Asks to confirm removing a remote, saying what goes with it: its branches, the upstreams that name it, and the
     * base remote when it is that.
     */
    public static final ConfirmDialog.Spec<RemoveRemotePopup> REMOVE_REMOTE = new ConfirmDialog.Spec<>(
            "remove-remote",
            RemoveRemotePopup.class,
            popup -> Messages.get(
                    "branches.dialog.removeRemote.title", popup.remote().value()),
            RemoveRemoteDialogs::message,
            RemoveRemoteMsg.Confirmed::new);

    private RemoveRemoteDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ConfirmDialog<>(REMOVE_REMOTE, dispatch)));
    }

    /**
     * What removing the remote of {@code popup} takes along, as one text.
     */
    static String message(RemoveRemotePopup popup) {
        if (!popup.configured()) {
            return Messages.get(
                    "branches.dialog.removeRemote.leftovers", popup.remote().value(), popup.branches());
        }
        String removes = Messages.get(
                "branches.dialog.removeRemote.message", popup.remote().value(), popup.branches(), popup.following());
        return popup.base() ? removes + " " + Messages.get("branches.dialog.removeRemote.base") : removes;
    }
}
