package net.vanfleteren.jazygit.features.branches.tag.delete;

import io.vavr.collection.List;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog.Choice;

/**
 * The popups of deleting a tag.
 */
public final class DeleteTagDialogs {

    /**
     * Asks where to delete a tag. Those that act on the remote stay, disabled, when the repository has none, and
     * say so.
     */
    public static final ChoiceDialog.Spec<DeleteTagPopup> DELETE_TAG = new ChoiceDialog.Spec<>(
            "delete-tag",
            DeleteTagPopup.class,
            popup -> Messages.get("branches.dialog.deleteTag.title", popup.tag().name()),
            List.of(
                    new Choice<DeleteTagPopup>(
                                    'd',
                                    "branches.dialog.deleteTag.local",
                                    () -> new DeleteTagMsg.Chosen(DeleteScope.LOCAL))
                            .withDetails("branches.dialog.deleteTag.local.details"),
                    onRemote('r', "branches.dialog.deleteTag.remote", DeleteScope.REMOTE),
                    onRemote('b', "branches.dialog.deleteTag.both", DeleteScope.BOTH)));

    private DeleteTagDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(PopupSlot.returningTo(Scopes.BRANCHES.pane(), new ChoiceDialog<>(DELETE_TAG, dispatch)));
    }

    /**
     * A choice that deletes on the remote, named in its label; without one, it says so instead of what it does.
     */
    private static Choice<DeleteTagPopup> onRemote(char key, String labelKey, DeleteScope scope) {
        return new Choice<DeleteTagPopup>(
                        key,
                        popup -> popup.remote()
                                .map(remote -> Messages.get(labelKey, remote.value()))
                                .getOrElse(() -> Messages.get(labelKey + "NoRemote")),
                        () -> new DeleteTagMsg.Chosen(scope),
                        DeleteTagDialogs::hasRemote)
                .withDetails(popup -> Messages.get(
                        popup.remote().isDefined() ? labelKey + ".details" : "branches.dialog.deleteTag.noRemote"));
    }

    private static boolean hasRemote(Model model, DeleteTagPopup popup) {
        return popup.remote().isDefined();
    }
}
