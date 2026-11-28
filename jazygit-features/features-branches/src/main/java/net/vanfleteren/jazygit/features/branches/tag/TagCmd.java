package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.operation.GitOperationCmd;

/**
 * A command that acts on a tag. Each tag operation has its own, in its subpackage.
 */
public interface TagCmd extends GitOperationCmd {

    /**
     * The tag the command acts on.
     */
    Tag tag();

    @Override
    default Option<String> subject() {
        return Option.of(tag().name());
    }

    /**
     * Done, the log is read again too, for the tags in front of its commits: the repository is read again after every
     * operation, but the log only once HEAD moved, which a tag does not.
     */
    @Override
    default Msg succeeded(List<ExecutedCommand> commands) {
        return new TagsMsg.Changed(this, commands);
    }
}
