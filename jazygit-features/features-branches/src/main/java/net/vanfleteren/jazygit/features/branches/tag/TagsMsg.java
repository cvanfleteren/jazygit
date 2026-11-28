package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.Update;

/**
 * Reading the tags the branches pane shows in a tab (ADR 216).
 */
public sealed interface TagsMsg extends Msg {

    @Override
    default Update.Next apply(Model model) {
        return TagsUpdate.update(model, this);
    }

    /**
     * The tags were read: {@code tags}, newest first.
     */
    record Read(List<TagEntry> tags) implements TagsMsg {}

    /**
     * The tags could not be read, for {@code failure}.
     */
    record Failed(Failure failure) implements TagsMsg {}

    /**
     * {@code cmd} changed the tags, running {@code commands}.
     */
    record Changed(TagCmd cmd, List<ExecutedCommand> commands) implements TagsMsg {}

    /**
     * The tag {@code tag} was highlighted, which the content panel shows.
     */
    record Highlighted(Tag tag) implements TagsMsg {}
}
