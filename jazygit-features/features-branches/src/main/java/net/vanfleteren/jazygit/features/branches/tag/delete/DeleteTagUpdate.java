package net.vanfleteren.jazygit.features.branches.tag.delete;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagRemote;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Deleting a tag, here, on the remote tags go to, or both (ADR 216).
 */
public final class DeleteTagUpdate {

    private DeleteTagUpdate() {}

    public static Next update(Model model, DeleteTagMsg msg) {
        return switch (msg) {
            case DeleteTagMsg.Requested(Tag tag) ->
                PopupUpdate.ask(model, new DeleteTagPopup(tag, TagRemote.of(model.repo())));
            case DeleteTagMsg.Chosen(DeleteScope scope) ->
                PopupUpdate.confirm(
                        model,
                        DeleteTagPopup.class,
                        popup -> Option.when(
                                !scope.remote() || popup.remote().isDefined(),
                                () -> new DeleteTagCmd(popup.tag(), popup.remote(), scope)));
        };
    }
}
