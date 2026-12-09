package net.vanfleteren.jazygit.features.branches.tag.create;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.widgets.TextInputDialog;

/**
 * The popups of creating a tag.
 */
public final class CreateTagDialogs {

    /**
     * Asks for the name of the new tag. A blank name keeps it open.
     */
    public static final TextInputDialog.Spec<CreateTagPopup> TAG_NAME = new TextInputDialog.Spec<>(
                    "create-tag",
                    CreateTagPopup.class,
                    popup -> Messages.get("branches.dialog.createTag.title", at(popup.at())),
                    Option.of(Messages.get("branches.dialog.createTag.placeholder")),
                    CreateTagMsg.NameConfirmed::new)
            .withWidth(TextInputDialog.BRANCH_NAME_WIDTH);

    /**
     * Asks for the message of the new tag, which makes it annotated; left empty, it is lightweight.
     */
    public static final TextInputDialog.Spec<TagMessagePopup> TAG_MESSAGE = new TextInputDialog.Spec<>(
                    "tag-message",
                    TagMessagePopup.class,
                    popup -> Messages.get(
                            "branches.dialog.tagMessage.title", popup.tag().name(), at(popup.at())),
                    Option.of(Messages.get("branches.dialog.tagMessage.placeholder")),
                    CreateTagMsg.MessageConfirmed::new)
            .withWidth(TextInputDialog.BRANCH_NAME_WIDTH)
            .withDetails(popup -> Option.of(Messages.get(
                    popup.message().isBlank()
                            ? "branches.dialog.tagMessage.lightweight"
                            : "branches.dialog.tagMessage.annotated")));

    private CreateTagDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(
                PopupSlot.returningToFocus(new TextInputDialog<>(TAG_NAME, dispatch)),
                PopupSlot.returningToFocus(new TextInputDialog<>(TAG_MESSAGE, dispatch)));
    }

    /**
     * What the tag is made at, as the titles say it: {@code HEAD}, or the short sha of a commit.
     */
    private static String at(Revision at) {
        return at.label();
    }
}
