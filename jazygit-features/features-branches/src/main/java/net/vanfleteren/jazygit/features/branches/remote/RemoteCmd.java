package net.vanfleteren.jazygit.features.branches.remote;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.operation.GitOperationCmd;

/**
 * A command that acts on a remote (ADR 218). Each operation on the remotes has its own, in its subpackage.
 */
public interface RemoteCmd extends GitOperationCmd {

    /**
     * The remote the command acts on.
     */
    RemoteName remote();

    @Override
    default Option<String> subject() {
        return Option.of(remote().value());
    }

    /**
     * It changes the remote-tracking branches, which a fetch running meanwhile would change too.
     */
    @Override
    default Option<Guard> guard() {
        return Option.of(Guard.REMOTE_REFS);
    }

    /**
     * What the forges read goes by the remotes, as after a push.
     */
    @Override
    default boolean changesForge() {
        return true;
    }

    /**
     * The remote open in the remotes tab once this is done, {@code open} before: the same one, unless this removed or
     * renamed it.
     */
    default Option<RemoteName> stillOpen(Option<RemoteName> open) {
        return open;
    }

    /**
     * Done, the remote open follows what it did.
     */
    @Override
    default Msg succeeded(List<ExecutedCommand> commands) {
        return new RemotesMsg.Changed(this, commands);
    }
}
