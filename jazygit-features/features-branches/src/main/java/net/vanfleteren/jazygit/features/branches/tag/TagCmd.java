package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.Tag;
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
}
