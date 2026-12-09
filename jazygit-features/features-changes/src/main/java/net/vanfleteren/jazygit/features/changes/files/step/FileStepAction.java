package net.vanfleteren.jazygit.features.changes.files.step;

import io.vavr.collection.List;
import net.vanfleteren.jazygit.kernel.state.view.FileStepMsg;
import net.vanfleteren.jazygit.kernel.state.view.FileStepMsg.Step;
import net.vanfleteren.jazygit.kernel.ui.FeatureAction;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Binding;
import net.vanfleteren.jazygit.kernel.ui.keys.Keymap.Scope;
import net.vanfleteren.jazygit.kernel.ui.keys.Scopes;

/**
 * Moving to the next or the previous file of the files pane, from the diff in the content panel, which keeps the focus
 * (ADR 117), or from the files pane itself, past the directories {@code j} and {@code k} stop on. The keys are in
 * every diff, rich or plain, and in every tree of the files pane; the app moves the highlight only while the files pane
 * or what the content panel shows of it has the focus.
 */
public final class FileStepAction {

    public static final FeatureAction ACTION = FeatureAction.ofKeys(keys -> inTree(
            inTree(
                    List.of(Scopes.DIFF, Scopes.REMARKED_DIFF)
                            .foldLeft(
                                    keys,
                                    (keymap, scope) -> keymap.moving(
                                            scope,
                                            step("J", "changes.help.diff.nextFile", Step.NEXT),
                                            step("K", "changes.help.diff.previousFile", Step.PREVIOUS))),
                    Scopes.FILES),
            Scopes.COMMIT_FILES));

    private FileStepAction() {}

    /**
     * {@code keys} with J and K in the tree of the files pane that {@code scope} is.
     */
    private static <S> Keymap inTree(Keymap keys, Scope<S> scope) {
        return keys.moving(
                scope,
                step("J", "changes.help.files.nextFile", Step.NEXT),
                step("K", "changes.help.files.previousFile", Step.PREVIOUS));
    }

    private static <S> Binding<S> step(String key, String descriptionKey, Step step) {
        return Binding.always(key, descriptionKey, () -> new FileStepMsg(step));
    }
}
