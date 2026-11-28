package net.vanfleteren.jazygit.features.branches.tag.delete;

import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

public sealed interface DeleteTagMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return DeleteTagUpdate.update(model, this);
    }

    /**
     * The user asked to delete {@code tag}; where is still to be chosen.
     */
    record Requested(Tag tag) implements DeleteTagMsg {}

    /**
     * The user chose where to delete the tag: here, on the remote, or both.
     */
    record Chosen(DeleteScope scope) implements DeleteTagMsg {}
}
