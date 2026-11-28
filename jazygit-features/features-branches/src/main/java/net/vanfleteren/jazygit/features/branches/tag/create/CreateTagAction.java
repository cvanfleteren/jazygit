package net.vanfleteren.jazygit.features.branches.tag.create;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Creating a tag at HEAD from the tags, or at the selected commit: of the log, of the commits of a branch, or of an
 * entry of the reflog (ADR 216).
 */
public final class CreateTagAction {

    public static final FeatureAction ACTION = new FeatureAction(
            keys -> List.of(Scopes.COMMITS, Scopes.BRANCH_COMMITS)
                    .foldLeft(
                            keys.add(
                                            Scopes.TAGS,
                                            Binding.always(
                                                    "n",
                                                    "branches.help.tags.new",
                                                    () -> new CreateTagMsg.Requested(new Revision.Head())))
                                    .add(
                                            Scopes.REFLOG,
                                            Binding.onSelected(
                                                    "T",
                                                    "branches.help.commits.tag",
                                                    entry -> new CreateTagMsg.Requested(
                                                            new Revision.Commit(entry.sha())))),
                            (added, scope) -> added.add(
                                    scope,
                                    Binding.<Commit>onSelected(
                                            "T",
                                            "branches.help.commits.tag",
                                            commit -> new CreateTagMsg.Requested(new Revision.Commit(commit.sha()))))),
            CreateTagDialogs::popups);

    private CreateTagAction() {}
}
