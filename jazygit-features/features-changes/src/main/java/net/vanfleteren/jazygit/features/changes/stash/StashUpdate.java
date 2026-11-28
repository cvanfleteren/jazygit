package net.vanfleteren.jazygit.features.changes.stash;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.model.ChangeType;
import net.vanfleteren.jazygit.core.git.model.FileEntry;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.core.repo.Stash;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;
import net.vanfleteren.jazygit.kernel.state.popup.PopupUpdate;

/**
 * Stashing the changes, all of them or some, and bringing a stash back, keeping it or not.
 */
public final class StashUpdate {

    private StashUpdate() {}

    public static Next update(Model model, StashMsg msg) {
        return switch (msg) {
            case StashMsg.Requested() -> requested(model);
            case StashMsg.ModeChosen(var mode) -> modeChosen(model, mode);
            case StashMsg.ApplyRequested(var stash) when !listed(model, stash) -> Next.of(model);
            case StashMsg.ApplyRequested(var stash) ->
                OperationUpdate.start(model.clearError(), new StashCmd.Apply(stash));
            case StashMsg.PopRequested(var stash) when !listed(model, stash) -> Next.of(model);
            case StashMsg.PopRequested(var stash) -> OperationUpdate.start(model.clearError(), new StashCmd.Pop(stash));
            case StashMsg.DropRequested(var stash) ->
                PopupUpdate.ask(model, Option.when(listed(model, stash), () -> new StashDropPopup(stash)));
        };
    }

    /**
     * Asks which changes to stash, when there are any, telling which kinds there are.
     */
    private static Next requested(Model model) {
        return model.repo()
                .files()
                .map(files -> files.filter(FileEntry::changed))
                .map(changed -> changed.isEmpty()
                        ? Next.of(model.fail(new StashError.NothingToStash()))
                        : PopupUpdate.ask(model, new StashModePopup(staged(changed), unstaged(changed))))
                .getOrElse(() -> Next.of(model));
    }

    /**
     * Asks for the name of the stash of the changes {@code mode} picks, when there are such changes.
     */
    private static Next modeChosen(Model model, StashMode mode) {
        return model.popup(StashModePopup.class)
                .filter(popup -> popup.offers(mode))
                .map(popup -> PopupUpdate.ask(model.withoutPopup(StashModePopup.class), new StashPopup(mode)))
                .getOrElse(() -> Next.of(model));
    }

    private static boolean staged(List<FileEntry> changed) {
        return changed.exists(FileEntry::staged);
    }

    /**
     * Whether a tracked file has an unstaged change: an untracked file is not stashed with those.
     */
    private static boolean unstaged(List<FileEntry> changed) {
        return changed.exists(file -> file.unstaged() && file.type() != ChangeType.UNTRACKED);
    }

    /**
     * Only a stash that is listed is brought back or deleted.
     */
    private static boolean listed(Model model, Stash stash) {
        return model.repo().stash(stash.sha()).isDefined();
    }
}
