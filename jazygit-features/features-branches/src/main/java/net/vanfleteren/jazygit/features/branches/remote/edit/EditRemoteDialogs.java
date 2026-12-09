package net.vanfleteren.jazygit.features.branches.remote.edit;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.widgets.TextInputDialog;

/**
 * The popups of adding a remote and of editing one.
 */
public final class EditRemoteDialogs {

    /**
     * Asks for the name of the remote. A blank name keeps it open.
     */
    public static final TextInputDialog.Spec<RemoteNamePopup> REMOTE_NAME = new TextInputDialog.Spec<>(
                    "remote-name",
                    RemoteNamePopup.class,
                    popup -> popup.editing()
                            .map(remote -> Messages.get("branches.dialog.editRemote.title", remote.value()))
                            .getOrElse(() -> Messages.get("branches.dialog.addRemote.title")),
                    Option.of(Messages.get("branches.dialog.remoteName.placeholder")),
                    EditRemoteMsg.NameConfirmed::new)
            .withWidth(TextInputDialog.BRANCH_NAME_WIDTH);

    /**
     * Asks for the URL of the remote. A blank URL keeps it open.
     */
    public static final TextInputDialog.Spec<RemoteUrlPopup> REMOTE_URL = new TextInputDialog.Spec<>(
                    "remote-url",
                    RemoteUrlPopup.class,
                    popup -> Messages.get(
                            "branches.dialog.remoteUrl.title", popup.name().value()),
                    Option.of(Messages.get("branches.dialog.remoteUrl.placeholder")),
                    EditRemoteMsg.UrlConfirmed::new)
            .withWidth(TextInputDialog.BRANCH_NAME_WIDTH)
            .withDetails(popup -> Option.of(Messages.get(
                    popup.editing().isDefined()
                            ? "branches.dialog.remoteUrl.edited"
                            : "branches.dialog.remoteUrl.added")));

    private EditRemoteDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(
                PopupSlot.returningToFocus(new TextInputDialog<>(REMOTE_NAME, dispatch)),
                PopupSlot.returningToFocus(new TextInputDialog<>(REMOTE_URL, dispatch)));
    }
}
