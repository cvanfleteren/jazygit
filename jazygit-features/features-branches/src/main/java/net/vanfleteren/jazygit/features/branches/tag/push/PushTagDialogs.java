package net.vanfleteren.jazygit.features.branches.tag.push;

import io.vavr.collection.List;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;

/**
 * The popups of pushing a tag.
 */
public final class PushTagDialogs {

    /**
     * Asks to confirm pushing a tag, naming the remote it goes to: everyone who fetches from there gets it.
     */
    public static final ConfirmDialog.Spec<PushTagPopup> PUSH_TAG = new ConfirmDialog.Spec<>(
            "push-tag",
            PushTagPopup.class,
            popup -> Messages.get("branches.dialog.pushTag.title", popup.tag().name()),
            popup -> Messages.get(
                    "branches.dialog.pushTag.message",
                    popup.tag().name(),
                    popup.remote().value()),
            PushTagMsg.Confirmed::new);

    private PushTagDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ConfirmDialog<>(PUSH_TAG, dispatch)));
    }
}
