package net.vanfleteren.jazygit.kernel.state.load;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.GitMetadata;
import net.vanfleteren.jazygit.core.git.model.MetadataStamp;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Label;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Looks at the files that the branches, the stashes and the worktrees are read from, so that a tick only reads
 * again those that changed: that takes a git process each, this none.
 */
public record CheckMetadata() implements Load {

    /**
     * The loads that a stamp of {@link GitMetadata} tells to run again.
     */
    public static final List<Load> GUARDED = List.of(LoadBranches.LISTED, new LoadStashes(), new LoadWorktrees());

    @Override
    public Option<Label> label() {
        return Option.of(Label.of("state.work.metadata"));
    }

    @Override
    public Msg run(Env env) {
        Option<GitMetadata> metadata = env.git().status().metadata();
        return new LoadMsg.MetadataChecked(
                List.of(
                        new Stamped(LoadBranches.LISTED, metadata.flatMap(GitMetadata::branches)),
                        new Stamped(new LoadStashes(), metadata.flatMap(GitMetadata::stashes)),
                        new Stamped(new LoadWorktrees(), metadata.flatMap(GitMetadata::worktrees))),
                metadata.flatMap(GitMetadata::index));
    }

    /**
     * A load, and what what it is read from looks like now; none when that cannot be told.
     */
    public record Stamped(Load load, Option<MetadataStamp> stamp) {}
}
