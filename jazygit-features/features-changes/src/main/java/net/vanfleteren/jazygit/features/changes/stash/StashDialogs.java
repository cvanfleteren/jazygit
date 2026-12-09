package net.vanfleteren.jazygit.features.changes.stash;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.PaneId;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog.Choice;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.TextInputDialog;

/**
 * The popups of the stash operations.
 */
public final class StashDialogs {

    /**
     * Asks which of the changes to stash. A choice with nothing to stash stays, disabled, and tells why.
     */
    public static final ChoiceDialog.Spec<StashModePopup> MODE = new ChoiceDialog.Spec<>(
            "stash-mode",
            StashModePopup.class,
            popup -> Messages.get("changes.dialog.stashMode.title"),
            List.of(
                    choice('a', StashMode.ALL, "all"),
                    choice('k', StashMode.KEEP_STAGED, "nothingStaged"),
                    choice('s', StashMode.STAGED_ONLY, "nothingStaged"),
                    choice('u', StashMode.UNSTAGED_ONLY, "nothingUnstaged")));

    /**
     * Asks for the name of a stash; a blank name stashes under a generated one.
     */
    public static final TextInputDialog.Spec<StashPopup> STASH = TextInputDialog.Spec.confirming(
            "stash-name",
            StashPopup.class,
            popup -> Messages.get("changes.dialog.stash.title." + key(popup.mode())),
            Option.of(Messages.get("changes.dialog.stash.placeholder")));

    /**
     * Asks to drop a stash.
     */
    public static final ConfirmDialog.Spec<StashDropPopup> DROP = ConfirmDialog.Spec.confirming(
            "stash-drop",
            StashDropPopup.class,
            popup -> Messages.get("changes.dialog.stashDrop.title"),
            popup -> Messages.get(
                    "changes.dialog.stashDrop.message", popup.stash().message()));

    private StashDialogs() {}

    /**
     * The popups of this feature, which send what the user does to {@code dispatch}.
     */
    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(
                PopupSlot.returningTo(PaneId.STASH, new ConfirmDialog<>(DROP, dispatch)),
                PopupSlot.returningTo(PaneId.FILES, new ChoiceDialog<>(MODE, dispatch)),
                PopupSlot.returningTo(PaneId.FILES, new TextInputDialog<>(STASH, dispatch)));
    }

    /**
     * The choice of {@code mode}, labelled {@code changes.dialog.stashMode.<mode>}, which tells what it does in
     * {@code changes.dialog.stashMode.<mode>.details}, or, when there is nothing to stash that way, why not in
     * {@code changes.dialog.stashMode.<reason>.details}.
     */
    private static Choice<StashModePopup> choice(char key, StashMode mode, String reason) {
        return new Choice<StashModePopup>(
                        key,
                        "changes.dialog.stashMode." + key(mode),
                        () -> new StashMsg.ModeChosen(mode),
                        (model, popup) -> popup.offers(mode))
                .withDetails(popup -> Messages.get(
                        "changes.dialog.stashMode." + (popup.offers(mode) ? key(mode) : reason) + ".details"));
    }

    /**
     * The part of the message keys that names {@code mode}.
     */
    private static String key(StashMode mode) {
        return switch (mode) {
            case ALL -> "all";
            case KEEP_STAGED -> "keepStaged";
            case STAGED_ONLY -> "staged";
            case UNSTAGED_ONLY -> "unstaged";
        };
    }
}
