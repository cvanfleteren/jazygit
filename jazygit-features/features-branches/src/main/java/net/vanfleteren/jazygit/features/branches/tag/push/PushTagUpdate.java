package net.vanfleteren.jazygit.features.branches.tag.push;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagError;
import net.vanfleteren.jazygit.features.branches.tag.TagRemote;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Pushing a tag to the remote tags go to, once confirmed (ADR 216). Without a remote, that is said instead.
 */
public final class PushTagUpdate {

    private PushTagUpdate() {}

    public static Next update(Model model, PushTagMsg msg) {
        return switch (msg) {
            case PushTagMsg.Requested(Tag tag) ->
                TagRemote.of(model.repo())
                        .map(remote -> PopupUpdate.ask(model, new PushTagPopup(tag, remote)))
                        .getOrElse(() -> Next.of(model.fail(new TagError.NoRemote(tag))));
            case PushTagMsg.Confirmed() ->
                PopupUpdate.confirm(
                        model, PushTagPopup.class, popup -> Option.of(new PushTagCmd(popup.tag(), popup.remote())));
        };
    }
}
