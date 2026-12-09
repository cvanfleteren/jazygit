package net.vanfleteren.jazygit.features.changes.undo;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.util.function.Consumer;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.Divergence;
import net.vanfleteren.jazygit.core.repo.ReflogEntry.Action;
import net.vanfleteren.jazygit.features.changes.reflog.content.ReflogShown;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import net.vanfleteren.jazygit.kernel.toolkit.i18n.Messages;
import net.vanfleteren.jazygit.kernel.ui.PopupSlot;
import net.vanfleteren.jazygit.kernel.ui.text.ErrorText;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog;
import net.vanfleteren.jazygit.kernel.ui.widgets.ChoiceDialog.Choice;
import net.vanfleteren.jazygit.kernel.ui.widgets.ConfirmDialog;

/**
 * The dialogs of undo (ADR 219): what it undoes and changes, to confirm; how to reset back, when it undoes a reset;
 * or why there is nothing to undo.
 */
public final class UndoDialogs {

    /**
     * Asks to confirm undoing an operation.
     */
    public static final ConfirmDialog.Spec<UndoPopup.Confirming> CONFIRM = ConfirmDialog.Spec.confirming(
            "undo",
            UndoPopup.Confirming.class,
            popup -> title(popup.plan()),
            popup -> message(popup.plan(), popup.summary(), popup.plan().move(ResetMode.KEEP)));

    /**
     * Asks how to reset back, undoing a reset, which the reflog does not say the mode of.
     */
    public static final ChoiceDialog.Spec<UndoPopup.ChoosingReset> RESET = new ChoiceDialog.Spec<>(
                    "undo-reset",
                    UndoPopup.ChoosingReset.class,
                    popup -> title(popup.plan()),
                    List.of(
                            choice('m', ResetMode.MIXED, "changes.dialog.undo.reset.mixed"),
                            choice('s', ResetMode.SOFT, "changes.dialog.undo.reset.soft"),
                            choice('k', ResetMode.KEEP, "changes.dialog.undo.reset.keep")))
            .openingAt(_ -> Option.of('m'));

    /**
     * Says why there is nothing undo can do now; Enter closes it, as Escape does.
     */
    public static final ConfirmDialog.Spec<UndoPopup.Refused> REFUSED = new ConfirmDialog.Spec<>(
            "undo-refused",
            UndoPopup.Refused.class,
            _ -> Messages.get("changes.dialog.undo.refusedTitle"),
            popup -> ErrorText.of(popup.refusal().phrase()),
            () -> new PopupMsg.Dismissed(UndoPopup.Refused.class),
            () -> new PopupMsg.Dismissed(UndoPopup.Refused.class),
            "changes.dialog.undo.hintClose");

    private UndoDialogs() {}

    public static List<PopupSlot> popups(Consumer<Msg> dispatch) {
        return List.of(
                PopupSlot.returningToFocus(new ConfirmDialog<>(CONFIRM, dispatch)),
                PopupSlot.returningToFocus(new ChoiceDialog<>(RESET, dispatch)),
                PopupSlot.returningToFocus(new ConfirmDialog<>(REFUSED, dispatch)));
    }

    private static Choice<UndoPopup.ChoosingReset> choice(char key, ResetMode mode, String labelKey) {
        return new Choice<UndoPopup.ChoosingReset>(key, labelKey, () -> new UndoMsg.ResetChosen(mode))
                .withDetails(popup ->
                        message(popup.plan(), popup.summary(), popup.plan().move(mode)));
    }

    /**
     * What is undone: {@code Undo commit: Fix the typo}, or {@code Undo rebase} for a rebase, which is undone whole.
     */
    static String title(UndoPlan plan) {
        Action action = plan.undone().action();
        String subject = whole(action) ? "" : ReflogShown.subject(action);
        return subject.isEmpty()
                ? Messages.get("changes.dialog.undo.titleBare", named(action))
                : Messages.get("changes.dialog.undo.title", named(action), subject);
    }

    /**
     * What {@code action} was, as a word or two: a step of a rebase is named as the rebase it ends.
     */
    static String named(Action action) {
        return ReflogShown.action(
                switch (action) {
                    case Action.Rebase(String _, String detail) -> new Action.Rebase("", detail);
                    case Action.Pull(Option<String> _, String detail) -> new Action.Pull(Option.none(), detail);
                    default -> action;
                });
    }

    /**
     * Whether {@code action} ends a run of entries undone whole, whose own subject says nothing of it.
     */
    private static boolean whole(Action action) {
        return switch (action) {
            case Action.Rebase(String phase, String _) -> !phase.isEmpty();
            case Action.Pull(Option<String> phase, String _) -> phase.isDefined();
            default -> false;
        };
    }

    /**
     * What undoing {@code plan} by {@code move} does: where HEAD goes, the commits it takes off the branch and brings
     * back, what happens to the changes, and which of the commits taken off are pushed already.
     */
    static String message(UndoPlan plan, UndoSummary summary, HeadMove move) {
        String where = switch (move) {
            case HeadMove.ToBranch(var branch) -> Messages.get("changes.dialog.undo.checkoutBranch", branch.value());
            case HeadMove.Detached(var sha) -> Messages.get("changes.dialog.undo.checkoutDetached", sha.shortSha());
            case HeadMove.Reset(var target, var _) ->
                Messages.get(
                        "changes.dialog.undo.moves",
                        summary.branch()
                                .map(branch -> branch.value())
                                .getOrElse(() -> Messages.get("changes.dialog.undo.detachedHead")),
                        plan.top().commit().shortSha(),
                        target.shortSha());
        };
        List<String> parts = move instanceof HeadMove.Reset(var _, ResetMode mode)
                ? List.of(where)
                        .appendAll(commits(
                                "changes.dialog.undo.takesOff",
                                summary.divergence().ahead()))
                        .appendAll(commits(
                                "changes.dialog.undo.bringsBack",
                                summary.divergence().behind()))
                        .append(modeText(mode))
                        .appendAll(pushed(summary))
                : List.of(where);
        return parts.mkString("\n\n");
    }

    /**
     * What resetting back as {@code mode} says does with the changes.
     */
    private static String modeText(ResetMode mode) {
        return Messages.get(
                switch (mode) {
                    case SOFT -> "changes.dialog.undo.mode.soft";
                    case MIXED -> "changes.dialog.undo.mode.mixed";
                    case KEEP -> "changes.dialog.undo.mode.keep";
                    case HARD -> "changes.dialog.undo.mode.hard";
                });
    }

    /**
     * The commits of {@code side}, under {@code headingKey}, if there are any.
     */
    private static Option<String> commits(String headingKey, Divergence.Side side) {
        if (side.count() == 0) {
            return Option.none();
        }
        List<String> lines = side.commits()
                .take(ReadUndo.SHOWN)
                .map(UndoDialogs::line)
                .prepend(Messages.get(headingKey, side.count()));
        int more = side.count() - Math.min(side.commits().size(), ReadUndo.SHOWN);
        return Option.of((more > 0 ? lines.append("  " + Messages.get("changes.dialog.undo.more", more)) : lines)
                .mkString("\n"));
    }

    private static String line(Commit commit) {
        return "  " + commit.shortSha() + " " + commit.message().summary();
    }

    /**
     * That some of the commits undo takes off are on the upstream already, if they are.
     */
    private static Option<String> pushed(UndoSummary summary) {
        return summary.upstream()
                .filter(_ -> summary.pushed() > 0)
                .map(upstream -> Messages.get("changes.dialog.undo.pushed", summary.pushed(), upstream.shortName()));
    }
}
