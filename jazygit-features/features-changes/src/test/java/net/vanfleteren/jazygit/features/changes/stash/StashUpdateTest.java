package net.vanfleteren.jazygit.features.changes.stash;

import static net.vanfleteren.jazygit.core.git.StubGit.executed;
import static net.vanfleteren.jazygit.kernel.state.TestModels.*;
import static net.vanfleteren.jazygit.kernel.ui.text.ErrorTexts.errorText;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.ChangeType;
import net.vanfleteren.jazygit.core.git.model.FileEntry;
import net.vanfleteren.jazygit.core.git.model.Fixtures;
import net.vanfleteren.jazygit.core.git.model.RepoStatus;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.core.repo.Head;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.features.changes.stash.StashCmd.Stash;
import net.vanfleteren.jazygit.kernel.state.*;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.load.*;
import net.vanfleteren.jazygit.kernel.state.operation.*;
import net.vanfleteren.jazygit.kernel.state.popup.*;
import org.junit.jupiter.api.Test;

class StashUpdateTest {

    private static final net.vanfleteren.jazygit.core.repo.Stash STASH = new net.vanfleteren.jazygit.core.repo.Stash(
            "stash@{0}", new Sha("s0"), "x", Option.none(), java.time.Instant.EPOCH);
    // Named like the listed one, as a stash that was added since; it is another one.
    private static final net.vanfleteren.jazygit.core.repo.Stash UNLISTED = new net.vanfleteren.jazygit.core.repo.Stash(
            "stash@{0}", new Sha("s1"), "y", Option.none(), java.time.Instant.EPOCH);

    private static Model withChanges() {
        return withFiles(List.of(Fixtures.fileEntry("a.txt", ChangeType.MODIFIED)));
    }

    private static Model withFiles(List<FileEntry> files) {
        Model model = loaded();
        Head head = ((net.vanfleteren.jazygit.kernel.state.Loadable.Loaded<RepoStatus>)
                        model.repo().status())
                .value()
                .head();
        return Update.update(model, new LoadMsg.StatusLoaded(new RepoStatus(head, files)))
                .model();
    }

    /**
     * The name dialog for {@code mode}, opened through the choice of which changes to stash.
     */
    private static Model named(Model model, StashMode mode) {
        return Update.update(Update.update(model, new StashMsg.Requested()).model(), new StashMsg.ModeChosen(mode))
                .model();
    }

    @Test
    void requestingAsksWhichChangesToStashTellingWhatKindsThereAre() {
        assertEquals(
                Option.of(new StashModePopup(false, true)),
                Update.update(withChanges(), new StashMsg.Requested()).model().popup());

        Model stagedAndUntracked = withFiles(List.of(
                new FileEntry(new RepoPath("a.txt"), ChangeType.MODIFIED, true, false),
                new FileEntry(new RepoPath("new.txt"), ChangeType.UNTRACKED, false, true)));
        assertEquals(
                Option.of(new StashModePopup(true, false)),
                Update.update(stagedAndUntracked, new StashMsg.Requested())
                        .model()
                        .popup());
    }

    @Test
    void choosingWhichChangesAsksForTheName() {
        assertEquals(
                Option.of(new StashPopup(StashMode.UNSTAGED_ONLY)),
                named(withChanges(), StashMode.UNSTAGED_ONLY).popup());
    }

    @Test
    void aChoiceWithNothingToStashKeepsTheChoiceOpen() {
        Model open = Update.update(withChanges(), new StashMsg.Requested()).model();

        Next next = Update.update(open, new StashMsg.ModeChosen(StashMode.STAGED_ONLY));

        assertEquals(Option.of(new StashModePopup(false, true)), next.model().popup());
    }

    @Test
    void stashModesOfferOnlyWhatThereIsToStash() {
        StashModePopup unstagedOnly = new StashModePopup(false, true);
        assertEquals(
                List.of(true, false, false, true), List.of(StashMode.values()).map(unstagedOnly::offers));
        StashModePopup stagedOnly = new StashModePopup(true, false);
        assertEquals(
                List.of(true, true, true, false), List.of(StashMode.values()).map(stagedOnly::offers));
    }

    @Test
    void requestingWithoutChangesReportsThat() {
        Model model = Update.update(loaded(), new StashMsg.Requested()).model();

        assertEquals(Option.none(), model.popup(StashPopup.class));
        assertEquals(Option.of("No changes to stash"), errorText(model));
    }

    @Test
    void escapeClosesTheDialogWithoutStashing() {
        Model open = named(withChanges(), StashMode.ALL);

        Next next = Update.update(open, new PopupMsg.Dismissed(StashPopup.class));

        assertEquals(Option.none(), next.model().popup());
        assertEquals(List.of(), next.cmds());
    }

    @Test
    void confirmingStashesTheChosenChangesUnderTheEnteredName() {
        Model open = named(withChanges(), StashMode.UNSTAGED_ONLY);

        Next next = Update.update(typed(open, "  my work "), new PopupMsg.Confirmed(StashPopup.class));

        assertEquals(List.of(new Stash(StashMode.UNSTAGED_ONLY, Option.of("my work"))), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void aBlankNameLeavesNamingTheStashToGit() {
        Model open = named(withChanges(), StashMode.ALL);

        Next next = Update.update(typed(open, " "), new PopupMsg.Confirmed(StashPopup.class));

        assertEquals(List.of(new Stash(StashMode.ALL, Option.none())), next.cmds());
    }

    @Test
    void doneLogsTheCommandsAndFailureIsReported() {
        Next done = Update.update(
                loaded(), succeeded(new StashCmd.Stash(StashMode.ALL, Option.of("x")), "git stash push --message x"));
        assertEquals(
                List.of(new LogEntry(StashCmd.STASH, executed("git stash push --message x"), Instant.EPOCH)),
                done.model().outcome().commandLog());

        Next failed = Update.update(loaded(), failed(new StashCmd.Stash(StashMode.ALL, Option.of("x")), "boom"));
        assertEquals(Option.of("Stash failed: boom"), errorText(failed.model()));
    }

    @Test
    void applyingAListedStashRunsGit() {
        Model model = Update.update(loaded(), new LoadMsg.StashesLoaded(List.of(STASH)))
                .model();

        assertEquals(
                List.of(new StashCmd.Apply(STASH)),
                Update.update(model, new StashMsg.ApplyRequested(STASH)).cmds());
        assertEquals(
                List.of(),
                Update.update(model, new StashMsg.ApplyRequested(UNLISTED)).cmds());
    }

    @Test
    void appliedLogsTheCommandsAndFailureIsReported() {
        Next applied =
                Update.update(loaded(), succeeded(new StashCmd.Apply(STASH), "git stash apply --index stash@{0}"));
        assertEquals(
                List.of(new LogEntry(
                        StashCmd.STASH_APPLY, executed("git stash apply --index stash@{0}"), Instant.EPOCH)),
                applied.model().outcome().commandLog());

        Next failed = Update.update(loaded(), failed(new StashCmd.Apply(STASH), "conflict"));
        assertEquals(Option.of("Applying the stash failed: conflict"), errorText(failed.model()));
    }

    @Test
    void poppingAListedStashRunsGit() {
        Model model = Update.update(loaded(), new LoadMsg.StashesLoaded(List.of(STASH)))
                .model();

        assertEquals(
                List.of(new StashCmd.Pop(STASH)),
                Update.update(model, new StashMsg.PopRequested(STASH)).cmds());
        assertEquals(
                List.of(),
                Update.update(model, new StashMsg.PopRequested(UNLISTED)).cmds());
    }

    @Test
    void droppingAListedStashAsksForConfirmationFirst() {
        Model model = Update.update(loaded(), new LoadMsg.StashesLoaded(List.of(STASH)))
                .model();

        Next asked = Update.update(model, new StashMsg.DropRequested(STASH));
        assertEquals(List.of(), asked.cmds());
        assertEquals(Option.of(new StashDropPopup(STASH)), asked.model().popup());

        Next confirmed = Update.update(asked.model(), new PopupMsg.Confirmed(StashDropPopup.class));
        assertEquals(List.of(new StashCmd.Drop(STASH)), confirmed.cmds());
        assertEquals(Option.none(), confirmed.model().popup());

        assertEquals(
                Option.none(),
                Update.update(model, new StashMsg.DropRequested(UNLISTED))
                        .model()
                        .popup());
    }

    @Test
    void cancellingTheDropClosesTheDialogWithoutDropping() {
        Model model = Update.update(loaded(), new LoadMsg.StashesLoaded(List.of(STASH)))
                .model();
        Model asked = Update.update(model, new StashMsg.DropRequested(STASH)).model();

        Next cancelled = Update.update(asked, new PopupMsg.Dismissed(StashDropPopup.class));

        assertEquals(Option.none(), cancelled.model().popup());
        assertEquals(List.of(), cancelled.cmds());
        assertEquals(
                List.of(),
                Update.update(model, new PopupMsg.Confirmed(StashDropPopup.class))
                        .cmds());
    }

    @Test
    void droppedLogsTheCommandsAndFailureIsReported() {
        Next dropped = Update.update(loaded(), succeeded(new StashCmd.Drop(STASH), "git stash drop stash@{0}"));
        assertEquals(
                List.of(new LogEntry(StashCmd.STASH_DROP, executed("git stash drop stash@{0}"), Instant.EPOCH)),
                dropped.model().outcome().commandLog());

        Next failed = Update.update(loaded(), failed(new StashCmd.Drop(STASH), "no such stash"));
        assertEquals(Option.of("Dropping the stash failed: no such stash"), errorText(failed.model()));
    }

    @Test
    void poppedLogsTheCommandsAndFailureIsReported() {
        Next popped = Update.update(loaded(), succeeded(new StashCmd.Pop(STASH), "git stash pop --index stash@{0}"));
        assertEquals(
                List.of(new LogEntry(StashCmd.STASH_POP, executed("git stash pop --index stash@{0}"), Instant.EPOCH)),
                popped.model().outcome().commandLog());

        Next failed = Update.update(loaded(), failed(new StashCmd.Pop(STASH), "conflict"));
        assertEquals(Option.of("Popping the stash failed: conflict"), errorText(failed.model()));
    }
}
