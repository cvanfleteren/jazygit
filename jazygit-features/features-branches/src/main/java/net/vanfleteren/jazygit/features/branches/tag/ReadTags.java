package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Label;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Reads the tags, newest first, in one process (ADR 216).
 */
public record ReadTags() implements Cmd {

    @Override
    public Option<Label> label() {
        return Option.of(Label.of("branches.work.tags"));
    }

    @Override
    public Msg run(Env env) {
        return env.git().tags().list().mapLeft(Failure::of).fold(this::failed, TagsMsg.Read::new);
    }

    @Override
    public Msg failed(Failure failure) {
        return new TagsMsg.Failed(failure);
    }
}
