package net.vanfleteren.jazygit.features.branches.branch;

import static net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutModels.withCheckoutError;
import static net.vanfleteren.jazygit.kernel.state.TestModels.*;
import static net.vanfleteren.jazygit.kernel.ui.text.ErrorTexts.errorText;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.model.*;
import net.vanfleteren.jazygit.core.repo.*;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutCmd;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutCmd.Checkout;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutCmd.CheckoutWithStash;
import net.vanfleteren.jazygit.features.branches.branch.checkout.CheckoutMsg;
import net.vanfleteren.jazygit.features.branches.branch.checkout.StashCheckoutPopup;
import net.vanfleteren.jazygit.features.branches.branch.delete.DeleteBranchCmd;
import net.vanfleteren.jazygit.features.branches.branch.delete.DeleteBranchMsg;
import net.vanfleteren.jazygit.features.branches.branch.delete.DeleteBranchPopup;
import net.vanfleteren.jazygit.features.branches.branch.merge.MergeMsg;
import net.vanfleteren.jazygit.features.branches.branch.newbranch.NameAsked;
import net.vanfleteren.jazygit.features.branches.branch.newbranch.NewBranchCmd;
import net.vanfleteren.jazygit.features.branches.branch.newbranch.NewBranchMsg;
import net.vanfleteren.jazygit.features.branches.branch.newbranch.NewBranchPopup;
import net.vanfleteren.jazygit.features.branches.branch.pull.PullCheck;
import net.vanfleteren.jazygit.features.branches.branch.pull.PullCmd;
import net.vanfleteren.jazygit.features.branches.branch.pull.PullMsg;
import net.vanfleteren.jazygit.features.branches.branch.pull.PullPopup;
import net.vanfleteren.jazygit.features.branches.branch.push.ForcePushCheck;
import net.vanfleteren.jazygit.features.branches.branch.push.ForcePushPopup;
import net.vanfleteren.jazygit.features.branches.branch.push.PushCmd;
import net.vanfleteren.jazygit.features.branches.branch.push.PushMsg;
import net.vanfleteren.jazygit.features.branches.branch.push.SetUpstreamPopup;
import net.vanfleteren.jazygit.features.branches.branch.rebase.RebaseCmd;
import net.vanfleteren.jazygit.features.branches.branch.rebase.RebaseMsg;
import net.vanfleteren.jazygit.features.branches.branch.rebase.RebasePopup;
import net.vanfleteren.jazygit.features.branches.branch.rename.RenameBranchCmd;
import net.vanfleteren.jazygit.features.branches.branch.rename.RenameBranchMsg;
import net.vanfleteren.jazygit.features.branches.branch.rename.RenameBranchPopup;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.load.LoadBranches;
import net.vanfleteren.jazygit.kernel.state.load.LoadMsg;
import net.vanfleteren.jazygit.kernel.state.load.LoadStashes;
import net.vanfleteren.jazygit.kernel.state.load.LoadStatus;
import net.vanfleteren.jazygit.kernel.state.popup.PopupMsg;
import org.junit.jupiter.api.Test;

/**
 * The branch transitions: checkout, creating and deleting branches.
 */
class BranchUpdateTest {

    /**
     * The loaded model, with feature tracking origin/feature.
     */
    private static Model tracking() {
        return localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                                Fixtures.branch(
                                        new BranchName("feature"),
                                        false,
                                        new Sha("ffff"),
                                        Instant.EPOCH,
                                        true,
                                        false,
                                        Option.of(new Upstream(
                                                new BranchRef.Remote(
                                                        new RemoteBranch("origin", new BranchName("feature"))),
                                                0,
                                                0)))))
                .model();
    }

    /**
     * The loaded model, with main checked out and feature not, both tracking their remote branch.
     */
    private static Model pullable(int mainAhead, int featureAhead) {
        return localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(
                                        new BranchName("main"),
                                        true,
                                        new Sha("aaaa"),
                                        Instant.EPOCH,
                                        true,
                                        true,
                                        Option.of(new Upstream(
                                                new BranchRef.Remote(
                                                        new RemoteBranch("origin", new BranchName("main"))),
                                                mainAhead,
                                                1))),
                                Fixtures.branch(
                                        new BranchName("feature"),
                                        false,
                                        new Sha("ffff"),
                                        Instant.EPOCH,
                                        true,
                                        false,
                                        Option.of(new Upstream(
                                                new BranchRef.Remote(
                                                        new RemoteBranch("origin", new BranchName("feature"))),
                                                featureAhead,
                                                1)))))
                .model();
    }

    @Test
    void checkoutRequestOfAnotherBranchChecksItOut() {
        Model failedBefore = Update.update(
                        loaded(), failed(new CheckoutCmd.Checkout(new BranchName("feature")), "boom"))
                .model();

        Next next = Update.update(failedBefore, new CheckoutMsg.Requested(new BranchName("feature")));

        assertEquals(List.of(new Checkout(new BranchName("feature"))), next.cmds());
        assertEquals(Option.none(), next.model().outcome().error());
    }

    @Test
    void checkoutRefusedForLocalChangesAsksToStashThem() {
        Next next = Update.update(
                loaded(),
                new CheckoutMsg.NeedsStash(
                        new CheckoutCmd.Checkout(new BranchName("feature")),
                        net.vanfleteren.jazygit.core.git.StubGit.executed("git checkout --quiet feature --")));

        assertEquals(
                Option.of(new StashCheckoutPopup(new CheckoutCmd.Checkout(new BranchName("feature")))),
                next.model().popup(StashCheckoutPopup.class));
        // The checkout that ran is logged like any other.
        assertEquals(
                List.of("git checkout --quiet feature --"),
                next.model()
                        .outcome()
                        .commandLog()
                        .flatMap(entry -> entry.commands())
                        .map(command -> command.line()));
    }

    @Test
    void theOfferToStashDoesNotTakeAwayADialogTheUserIsTypingIn() {
        Model typing = NameAsked.asked(tracking(), new NewBranchMsg.Requested(new BranchName("main")));

        Model next = Update.update(
                        typing,
                        new CheckoutMsg.NeedsStash(new CheckoutCmd.Checkout(new BranchName("feature")), List.empty()))
                .model();

        assertEquals(typing.popup(), next.popup());
    }

    @Test
    void aBusyBranchIsNotCheckedOutMergedRebasedOntoOrBranchedFrom() {
        Model pushing = TestModels.busy(tracking(), new BranchRef.Local(new BranchName("feature")), PushCmd.PUSH);

        assertEquals(
                List.of(),
                Update.update(pushing, new CheckoutMsg.Requested(new BranchName("feature")))
                        .cmds());
        assertEquals(
                Option.none(),
                Update.update(pushing, new MergeMsg.Requested(new BranchRef.Local(new BranchName("feature"))))
                        .model()
                        .popup());
        // The rebase popup opens, for the base branch, but does not rebase onto the busy one (ADR 91).
        Model rebasing = Update.update(pushing, new RebaseMsg.Requested(new BranchRef.Local(new BranchName("feature"))))
                .model();
        assertTrue(rebasing.popup(RebasePopup.class).isDefined());
        assertEquals(
                List.of(),
                Update.update(rebasing, new RebaseMsg.Chosen(RebaseMsg.Target.ONTO))
                        .cmds());
        assertEquals(
                Option.none(),
                NameAsked.asked(pushing, new NewBranchMsg.Requested(new BranchName("feature")))
                        .popup());
    }

    @Test
    void checkoutRequestWithChangedFilesStillTriesTheCheckoutFirst() {
        Model dirty = Update.update(
                        loaded(),
                        new LoadMsg.StatusLoaded(new RepoStatus(
                                Head.onBranch(new BranchName("main"), new Sha("aaaa")),
                                List.of(Fixtures.fileEntry("a.txt", ChangeType.MODIFIED)))))
                .model();

        assertEquals(
                List.of(new Checkout(new BranchName("feature"))),
                Update.update(dirty, new CheckoutMsg.Requested(new BranchName("feature")))
                        .cmds());
    }

    @Test
    void confirmingTheStashChecksOutThroughAStashAndClosesThePopup() {
        Model asked = Update.update(
                        loaded(),
                        new CheckoutMsg.NeedsStash(new CheckoutCmd.Checkout(new BranchName("feature")), List.empty()))
                .model();

        Next next = Update.update(asked, new PopupMsg.Confirmed(StashCheckoutPopup.class));

        assertEquals(List.of(new CheckoutWithStash(new BranchName("feature"))), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void cancellingTheStashClosesThePopupWithoutCheckingOut() {
        Model asked = Update.update(
                        loaded(),
                        new CheckoutMsg.NeedsStash(new CheckoutCmd.Checkout(new BranchName("feature")), List.empty()))
                .model();

        Next next = Update.update(asked, new PopupMsg.Dismissed(StashCheckoutPopup.class));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void confirmingWithoutAnOpenPopupDoesNothing() {
        assertEquals(
                List.of(),
                Update.update(loaded(), new PopupMsg.Confirmed(StashCheckoutPopup.class))
                        .cmds());
    }

    @Test
    void checkoutRequestIsIgnoredForTheCurrentOrAnUnknownBranch() {
        Model model = loaded();

        assertEquals(
                List.of(),
                Update.update(model, new CheckoutMsg.Requested(new BranchName("main")))
                        .cmds());
        assertEquals(
                List.of(),
                Update.update(model, new CheckoutMsg.Requested(new BranchName("gone")))
                        .cmds());
        assertEquals(
                List.of(),
                Update.update(TestModels.init("repo").model(), new CheckoutMsg.Requested(new BranchName("feature")))
                        .cmds());
    }

    @Test
    void pushRequestOfABranchWithoutUpstreamAsksWhereToPushIt() {
        Next asked = Update.update(
                withCheckoutError(loaded(), "foo", "boom"), new PushMsg.Requested(new BranchName("feature")));

        assertEquals(List.of(), asked.cmds());
        assertEquals(
                Option.of(new SetUpstreamPopup(new BranchName("feature"), "origin feature", Option.none())),
                asked.model().popup());
        assertEquals(Option.none(), asked.model().outcome().error());
        assertEquals(
                io.vavr.collection.HashSet.empty(), asked.model().jobs().busy().keySet());

        Next confirmed = TestModels.stepped(
                typed(asked.model(), "  upstream   shared/feature "), new PushMsg.UpstreamConfirmed());
        assertEquals(
                List.of(new PushCmd.PushSettingUpstream(
                        new BranchName("feature"), new RemoteBranch("upstream", new BranchName("shared/feature")))),
                confirmed.cmds());
        assertEquals(Option.none(), confirmed.model().popup());
        assertEquals(
                io.vavr.collection.HashSet.of(new BranchRef.Local(new BranchName("feature"))),
                confirmed.model().jobs().busy().keySet());

        Next cancelled = Update.update(asked.model(), new PopupMsg.Dismissed(SetUpstreamPopup.class));
        assertEquals(List.of(), cancelled.cmds());
        assertEquals(Option.none(), cancelled.model().popup());
    }

    @Test
    void aBranchThatFollowsALocalBranchIsPushedWhereTheUserSaysRatherThanOntoThatBranch() {
        Model model = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                                Fixtures.branch(
                                        new BranchName("feature"),
                                        false,
                                        new Sha("ffff"),
                                        Instant.EPOCH,
                                        true,
                                        false,
                                        Option.of(new Upstream(new BranchRef.Local(new BranchName("main")), 1, 0)))))
                .model();

        Next asked = Update.update(model, new PushMsg.Requested(new BranchName("feature")));

        assertEquals(List.of(), asked.cmds());
        assertEquals(
                Option.of(new SetUpstreamPopup(new BranchName("feature"), "origin feature", Option.none())),
                asked.model().popup());
        assertEquals(
                new RemoteBranch("origin", new BranchName("feature")),
                model.repo().branch(new BranchName("feature")).get().pushTarget());
    }

    @Test
    void anUpstreamThatIsNotARemoteAndABranchKeepsTheDialogOpen() {
        Model asked = Update.update(loaded(), new PushMsg.Requested(new BranchName("feature")))
                .model();

        for (String text : List.of("", "origin", "origin feature extra")) {
            Next next = Update.update(typed(asked, text), new PushMsg.UpstreamConfirmed());
            assertEquals(List.of(), next.cmds());
            assertEquals(
                    Option.of(new SetUpstreamPopup(new BranchName("feature"), text, Option.none())),
                    next.model().popup());
            assertTrue(next.model().outcome().error().isDefined());
        }
    }

    @Test
    void confirmingAnUpstreamWithoutTheDialogDoesNothing() {
        assertEquals(
                List.of(),
                Update.update(typed(loaded(), "origin feature"), new PushMsg.UpstreamConfirmed())
                        .cmds());
    }

    @Test
    void aPushThatPushDefaultRefusesAsksWhereToPushTheBranchOnItsUpstreamsRemote() {
        PushCmd.Push push = new PushCmd.Push(
                new BranchName("feature"),
                new RemoteBranch("origin", new BranchName("feature")),
                PushMode.FAST_FORWARD);
        Model pushing = TestModels.stepped(tracking(), new PushMsg.Requested(new BranchName("feature")))
                .model();
        SetUpstreamPopup.Refusal refused =
                new SetUpstreamPopup.Refusal("simple", new RemoteBranch("upstream", new BranchName("develop")));

        Next next = TestModels.done(pushing, push, new PushMsg.Refused(push, refused, List.empty()));

        assertEquals(
                Option.of(new SetUpstreamPopup(new BranchName("feature"), "upstream feature", Option.of(refused))),
                next.model().popup());
        assertEquals(Option.none(), next.model().outcome().error());
        assertEquals(
                io.vavr.collection.HashSet.empty(), next.model().jobs().busy().keySet());
        assertEquals(
                List.of(new PushCmd.PushSettingUpstream(
                        new BranchName("feature"), new RemoteBranch("upstream", new BranchName("feature")))),
                Update.update(next.model(), new PushMsg.UpstreamConfirmed()).cmds());
    }

    @Test
    void pushRequestOfAKnownBranchPushesIt() {
        Model failedBefore = Update.update(
                        tracking(),
                        failed(
                                new PushCmd.Push(
                                        new BranchName("feature"),
                                        new RemoteBranch("origin", new BranchName("feature")),
                                        PushMode.FAST_FORWARD),
                                "boom"))
                .model();

        Next next = TestModels.stepped(failedBefore, new PushMsg.Requested(new BranchName("feature")));

        assertEquals(
                List.of(new PushCmd.Push(
                        new BranchName("feature"),
                        new RemoteBranch("origin", new BranchName("feature")),
                        PushMode.FAST_FORWARD)),
                next.cmds());
        assertEquals(Option.none(), next.model().outcome().error());
        assertEquals(
                io.vavr.collection.HashSet.of(new BranchRef.Local(new BranchName("feature"))),
                next.model().jobs().busy().keySet());
        // Not pushed again while it is being pushed.
        assertEquals(
                List.of(),
                Update.update(next.model(), new PushMsg.Requested(new BranchName("feature")))
                        .cmds());
        assertEquals(
                List.of(),
                Update.update(loaded(), new PushMsg.Requested(new BranchName("gone")))
                        .cmds());
    }

    private static final RemoteBranch ORIGIN_FEATURE = new RemoteBranch("origin", new BranchName("feature"));

    private static ForcePushPopup forcePopup(int ahead, int behind) {
        return new ForcePushPopup(new BranchName("feature"), ahead, behind);
    }

    @Test
    void pushRequestOfADivergedBranchAsksGitWhetherItHadWhatIsOnTheRemote() {
        Next asked = Update.update(featureTracking(1, 2), new PushMsg.Requested(new BranchName("feature")));

        assertEquals(List.of(new ForcePushCheck(forcePopup(1, 2), ORIGIN_FEATURE)), asked.cmds());
        assertEquals(Option.none(), asked.model().popup());
        assertEquals(
                io.vavr.collection.HashSet.empty(), asked.model().jobs().busy().keySet());
    }

    @Test
    void aDivergedBranchThatHadWhatIsOnTheRemoteIsForcePushedOnceConfirmed() {
        Next asked = Update.update(featureTracking(1, 2), new PushMsg.ForceChecked(forcePopup(1, 2), true));

        assertEquals(List.of(), asked.cmds());
        assertEquals(Option.of(forcePopup(1, 2)), asked.model().popup());

        Next confirmed = TestModels.stepped(asked.model(), new PushMsg.ForceConfirmed());
        assertEquals(
                List.of(new PushCmd.Push(new BranchName("feature"), ORIGIN_FEATURE, PushMode.FORCE_WITH_LEASE)),
                confirmed.cmds());
        assertEquals(Option.none(), confirmed.model().popup());
        assertEquals(
                io.vavr.collection.HashSet.of(new BranchRef.Local(new BranchName("feature"))),
                confirmed.model().jobs().busy().keySet());

        Next cancelled = Update.update(asked.model(), new PopupMsg.Dismissed(ForcePushPopup.class));
        assertEquals(List.of(), cancelled.cmds());
        assertEquals(Option.none(), cancelled.model().popup());
    }

    @Test
    void aDivergedBranchBehindWhatSomeoneElsePushedIsNotOfferedAForcePush() {
        Next next = Update.update(featureTracking(1, 2), new PushMsg.ForceChecked(forcePopup(1, 2), false));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup(ForcePushPopup.class));
        assertEquals(
                Option.of("Branch feature has diverged from its upstream, which has commits it never had; pull it"
                        + " first, so a force push does not drop them"),
                errorText(next.model()));
    }

    private static List<Branch> featureTrackingBranches(int ahead, int behind) {
        return List.of(
                Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                Fixtures.branch(
                        new BranchName("feature"),
                        false,
                        new Sha("ffff"),
                        Instant.EPOCH,
                        true,
                        false,
                        Option.of(new Upstream(
                                new BranchRef.Remote(new RemoteBranch("origin", new BranchName("feature"))),
                                ahead,
                                behind))));
    }

    private static Model featureTracking(int ahead, int behind) {
        return localBranchesRead(loaded(), featureTrackingBranches(ahead, behind))
                .model();
    }

    @Test
    void aBranchFollowingAnotherNameIsPushedWhetherThatOneIsBehindOrDiverged() {
        RemoteBranch develop = new RemoteBranch("origin", new BranchName("develop"));
        for (var counts : List.of(io.vavr.Tuple.of(0, 2), io.vavr.Tuple.of(1, 2))) {
            Model model = localBranchesRead(
                            loaded(),
                            List.of(
                                    Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                                    Fixtures.branch(
                                            new BranchName("feature"),
                                            false,
                                            new Sha("ffff"),
                                            Instant.EPOCH,
                                            true,
                                            false,
                                            Option.of(new Upstream(
                                                    new BranchRef.Remote(develop), counts._1, counts._2)))))
                    .model();

            Next next = Update.update(model, new PushMsg.Requested(new BranchName("feature")));

            // Where it goes, and whether git takes it, is known once push.default is read (ADR 40).
            assertEquals(
                    List.of(new PushCmd.Push(new BranchName("feature"), develop, PushMode.FAST_FORWARD)), next.cmds());
            assertEquals(Option.none(), next.model().popup());
            assertEquals(Option.none(), next.model().outcome().error());
        }
    }

    @Test
    void aBranchOnlyBehindWhatItHadIsForcePushedOnceConfirmed() {
        Next asked = Update.update(featureTracking(0, 2), new PushMsg.Requested(new BranchName("feature")));
        assertEquals(List.of(new ForcePushCheck(forcePopup(0, 2), ORIGIN_FEATURE)), asked.cmds());

        Next checked = Update.update(asked.model(), new PushMsg.ForceChecked(forcePopup(0, 2), true));
        assertEquals(Option.of(forcePopup(0, 2)), checked.model().popup());

        Next confirmed = TestModels.stepped(checked.model(), new PushMsg.ForceConfirmed());
        assertEquals(
                List.of(new PushCmd.Push(new BranchName("feature"), ORIGIN_FEATURE, PushMode.FORCE_WITH_LEASE)),
                confirmed.cmds());
    }

    @Test
    void aBranchOnlyBehindWhatSomeoneElsePushedIsToBePulled() {
        Next next = Update.update(featureTracking(0, 2), new PushMsg.ForceChecked(forcePopup(0, 2), false));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup(ForcePushPopup.class));
        assertEquals(
                Option.of("Branch feature is behind its upstream, which has commits it never had; pull it instead"),
                errorText(next.model()));
        assertEquals(
                io.vavr.collection.HashSet.empty(), next.model().jobs().busy().keySet());
    }

    @Test
    void anAnswerAboutABranchThatChangedMeanwhileAsksGitAgain() {
        Next next = Update.update(featureTracking(0, 3), new PushMsg.ForceChecked(forcePopup(0, 2), true));

        assertEquals(List.of(new ForcePushCheck(forcePopup(0, 3), ORIGIN_FEATURE)), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void aFailedCheckSaysSoAndOffersNothing() {
        Next next = Update.update(
                featureTracking(0, 2),
                new PushMsg.ForceCheckFailed(
                        new BranchName("feature"),
                        net.vanfleteren.jazygit.kernel.state.Failure.of(
                                new net.vanfleteren.jazygit.core.git.process.GitError.CommandFailed("boom", 1))));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup(ForcePushPopup.class));
        assertTrue(
                errorText(next.model()).exists(text -> text.contains("boom")),
                errorText(next.model()).toString());
    }

    @Test
    void forceConfirmedAsksGitAgainOnceTheBranchIsNoLongerAhead() {
        Model asked = Update.update(featureTracking(1, 2), new PushMsg.ForceChecked(forcePopup(1, 2), true))
                .model();
        Model refreshed =
                localBranchesRead(asked, featureTrackingBranches(0, 2)).model();

        Next next = Update.update(refreshed, new PushMsg.ForceConfirmed());

        // The warning said it diverged; now all a force push does is drop commits of the remote, which is asked anew.
        assertEquals(List.of(new ForcePushCheck(forcePopup(0, 2), ORIGIN_FEATURE)), next.cmds());
        assertEquals(Option.none(), next.model().popup());
        assertEquals(
                io.vavr.collection.HashSet.empty(), next.model().jobs().busy().keySet());
    }

    @Test
    void forceConfirmedPushesWithoutForceOnceTheBranchIsNoLongerBehind() {
        Model asked = Update.update(featureTracking(1, 2), new PushMsg.ForceChecked(forcePopup(1, 2), true))
                .model();
        Model refreshed =
                localBranchesRead(asked, featureTrackingBranches(3, 0)).model();

        Next next = Update.update(refreshed, new PushMsg.ForceConfirmed());

        assertEquals(
                List.of(new PushCmd.Push(
                        new BranchName("feature"),
                        new RemoteBranch("origin", new BranchName("feature")),
                        PushMode.FAST_FORWARD)),
                next.cmds());
        assertEquals(Option.none(), next.model().popup(ForcePushPopup.class));
    }

    @Test
    void confirmingWithoutAPromptDoesNothing() {
        assertEquals(
                List.of(), Update.update(loaded(), new PushMsg.ForceConfirmed()).cmds());
    }

    @Test
    void failedPushIsStoredAndASuccessfulOneReloadsTheBranches() {
        Model failed = Update.update(
                        loaded(),
                        failed(
                                new PushCmd.Push(
                                        new BranchName("feature"),
                                        new RemoteBranch("origin", new BranchName("feature")),
                                        PushMode.FAST_FORWARD),
                                "boom"))
                .model();
        assertEquals(Option.of("Pushing branch feature failed: boom"), errorText(failed));

        Model pushing = Update.update(loaded(), new PushMsg.Requested(new BranchName("feature")))
                .model();
        assertEquals(
                io.vavr.collection.HashSet.empty(),
                Update.update(
                                pushing,
                                failed(
                                        new PushCmd.Push(
                                                new BranchName("feature"),
                                                new RemoteBranch("origin", new BranchName("feature")),
                                                PushMode.FAST_FORWARD),
                                        "boom"))
                        .model()
                        .jobs()
                        .busy()
                        .keySet());
        assertEquals(
                io.vavr.collection.HashSet.empty(),
                Update.update(
                                pushing,
                                succeeded(new PushCmd.Push(
                                        new BranchName("feature"),
                                        new RemoteBranch("origin", new BranchName("feature")),
                                        PushMode.FAST_FORWARD)))
                        .model()
                        .jobs()
                        .busy()
                        .keySet());

        Next done = Update.update(
                withCheckoutError(loaded(), "foo", "boom"),
                succeeded(new PushCmd.Push(
                        new BranchName("feature"),
                        new RemoteBranch("origin", new BranchName("feature")),
                        PushMode.FAST_FORWARD)));
        assertEquals(Option.none(), done.model().outcome().error());
        assertTrue(done.cmds().contains(LoadBranches.LISTED));
    }

    @Test
    void pullRequestOfTheCheckedOutBranchThatIsOnlyBehindPullsItWithoutAsking() {
        Model failedBefore = Update.update(pullable(0, 0), failed(new PullCmd.Pull(new BranchName("main")), "boom"))
                .model();

        Next next = TestModels.stepped(failedBefore, new PullMsg.Requested(new BranchName("main")));

        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"))), next.cmds());
        assertEquals(Option.none(), next.model().popup(PullPopup.class));
        assertEquals(Option.none(), next.model().outcome().error());
        assertEquals(
                io.vavr.collection.HashMap.of(new BranchRef.Local(new BranchName("main")), PullCmd.PULL),
                next.model().jobs().busy());
        // Not pulled again while it is being pulled.
        assertEquals(
                List.of(),
                Update.update(next.model(), new PullMsg.Requested(new BranchName("main")))
                        .cmds());
    }

    @Test
    void theCheckedOutBranchIsPulledAndPushedAsIfItWereSelected() {
        Model model = pullable(2, 0);

        Next pulled = Update.update(model, new PullMsg.CheckedOutRequested());
        assertEquals(List.of(new PullCheck(new BranchName("main"))), pulled.cmds());
        assertEquals(Update.update(model, new PullMsg.Requested(new BranchName("main"))), pulled);

        assertEquals(
                Update.update(model, new PushMsg.Requested(new BranchName("main"))),
                Update.update(model, new PushMsg.CheckedOutRequested()));
    }

    @Test
    void withHeadDetachedNoBranchIsPulledOrPushed() {
        Model detached = localBranchesRead(
                        loaded(), List.of(Fixtures.branch(new BranchName("main"), false, new Sha("aaaa"))))
                .model();

        for (var msg : List.of(new PullMsg.CheckedOutRequested(), new PushMsg.CheckedOutRequested())) {
            Next next = Update.update(detached, msg);
            assertEquals(List.of(), next.cmds());
            assertEquals(
                    Option.of(new BranchError.NoBranchCheckedOut()),
                    next.model().outcome().error());
        }
    }

    @Test
    void pullRequestOfADivergedCheckedOutBranchAsksWhetherGitKnowsHowToPull() {
        Next next = Update.update(pullable(2, 0), new PullMsg.Requested(new BranchName("main")));

        assertEquals(List.of(new PullCheck(new BranchName("main"))), next.cmds());
        assertEquals(Option.none(), next.model().popup());
        assertEquals(io.vavr.collection.HashMap.empty(), next.model().jobs().busy());
    }

    @Test
    void aDivergedBranchIsPulledAsGitSaysWhenPullRebaseOrPullFfIsSet() {
        Next next = TestModels.stepped(pullable(2, 0), new PullMsg.Checked(new BranchName("main"), true));

        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"), PullMode.CONFIGURED)), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void aDivergedBranchAsksHowToPullWhenNeitherSettingIsSet() {
        Next next = Update.update(pullable(2, 0), new PullMsg.Checked(new BranchName("main"), false));

        assertEquals(List.of(), next.cmds());
        assertEquals(
                Option.of(new PullPopup(new BranchName("main"))), next.model().popup());
    }

    @Test
    void theChosenWayIsTheOnePullsAndSavedOnlyWhenAskedFor() {
        Model asked = Update.update(pullable(2, 0), new PullMsg.Checked(new BranchName("main"), false))
                .model();

        Next rebasing = TestModels.stepped(asked, new PullMsg.Chosen(PullMode.REBASE));
        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"), PullMode.REBASE)), rebasing.cmds());
        assertEquals(Option.none(), rebasing.model().popup());

        Next merging = TestModels.stepped(asked, new PullMsg.Chosen(PullMode.MERGE));
        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"), PullMode.MERGE)), merging.cmds());

        Next saving = TestModels.stepped(asked, new PullMsg.Chosen(PullMode.REBASE, true));
        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"), PullMode.REBASE, true)), saving.cmds());
        assertEquals(Option.none(), saving.model().popup());

        Next cancelled = Update.update(asked, new PopupMsg.Dismissed(PullPopup.class));
        assertEquals(List.of(), cancelled.cmds());
        assertEquals(Option.none(), cancelled.model().popup());
    }

    @Test
    void aBranchThatIsNoLongerDivergedWhenGitAnswersIsHandledAgain() {
        Next next = TestModels.stepped(pullable(0, 0), new PullMsg.Checked(new BranchName("main"), false));

        assertEquals(List.of(new PullCmd.Pull(new BranchName("main"))), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void aPullThatGitRefusesAsTheBranchDivergedAsksHowToPullAndIsLogged() {
        PullCmd.Pull pull = new PullCmd.Pull(new BranchName("main"));
        Model pulling = TestModels.stepped(pullable(2, 0), new PullMsg.Checked(new BranchName("main"), true))
                .model();

        Next next = TestModels.done(
                pulling,
                pull,
                new PullMsg.NeedsStrategy(
                        pull, net.vanfleteren.jazygit.core.git.StubGit.executed("git pull --no-edit")));

        assertEquals(
                Option.of(new PullPopup(new BranchName("main"))), next.model().popup());
        assertEquals(Option.none(), next.model().outcome().error());
        assertEquals(
                io.vavr.collection.HashSet.empty(), next.model().jobs().busy().keySet());
        assertEquals(
                List.of("git pull --no-edit"),
                next.model()
                        .outcome()
                        .commandLog()
                        .flatMap(entry -> entry.commands())
                        .map(command -> command.line()));
    }

    @Test
    void anAnswerOfGitDoesNotTakeAwayAPopupTheUserOpenedMeanwhile() {
        Model merging = Update.update(
                        pullable(2, 0), new MergeMsg.Requested(new BranchRef.Local(new BranchName("feature"))))
                .model();
        assertTrue(merging.popup().isDefined());

        Next next = Update.update(merging, new PullMsg.Checked(new BranchName("main"), false));

        assertEquals(merging.popup(), next.model().popup());
        assertEquals(Option.none(), next.model().popup(PullPopup.class));
    }

    @Test
    void aFailedCheckIsReportedAsAFailedPull() {
        Next next = Update.update(
                pullable(2, 0),
                new PullMsg.CheckFailed(
                        new BranchName("main"),
                        net.vanfleteren.jazygit.kernel.state.Failure.of(
                                new net.vanfleteren.jazygit.core.git.process.GitError.CommandFailed("boom", 1))));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.of("Pulling branch main failed: boom"), errorText(next.model()));
    }

    @Test
    void pullRequestOfAnotherBranchFastForwardsIt() {
        Next next = TestModels.stepped(pullable(0, 0), new PullMsg.Requested(new BranchName("feature")));

        assertEquals(
                List.of(new PullCmd.FastForward(
                        new BranchName("feature"),
                        new BranchRef.Remote(new RemoteBranch("origin", new BranchName("feature"))))),
                next.cmds());
        assertEquals(
                io.vavr.collection.HashSet.of(new BranchRef.Local(new BranchName("feature"))),
                next.model().jobs().busy().keySet());
    }

    @Test
    void anotherBranchWithCommitsToPushIsNotFastForwarded() {
        Next next = Update.update(pullable(0, 1), new PullMsg.Requested(new BranchName("feature")));

        assertEquals(List.of(), next.cmds());
        assertEquals(
                Option.of("Cannot fast-forward branch feature: it has commits that are not pushed"),
                errorText(next.model()));
    }

    @Test
    void aBranchWithoutUpstreamIsNotPulled() {
        Next current = Update.update(loaded(), new PullMsg.Requested(new BranchName("main")));
        assertEquals(List.of(), current.cmds());
        assertEquals(Option.of("Branch main has no upstream"), errorText(current.model()));

        assertEquals(
                List.of(),
                Update.update(loaded(), new PullMsg.Requested(new BranchName("feature")))
                        .cmds());
        assertEquals(
                List.of(),
                Update.update(loaded(), new PullMsg.Requested(new BranchName("gone")))
                        .cmds());
    }

    @Test
    void aBranchWhoseUpstreamIsGoneIsNotPulledAndTheErrorSaysWhy() {
        Branch gone = Fixtures.branch(
                new BranchName("old"),
                false,
                new Sha("9"),
                Instant.EPOCH,
                false,
                false,
                new Tracking.Gone(new BranchRef.Remote(new RemoteBranch("origin", new BranchName("old")))));
        Model model = localBranchesRead(loaded(), List.of(gone)).model();

        Next pulled = Update.update(model, new PullMsg.Requested(new BranchName("old")));

        assertEquals(List.of(), pulled.cmds());
        assertEquals(
                Option.of("Branch old has no upstream anymore: origin/old was deleted on the remote"),
                errorText(pulled.model()));
        // Like a branch without an upstream, it asks where to push.
        assertEquals(
                Option.of(new SetUpstreamPopup(new BranchName("old"), "origin old", Option.none())),
                Update.update(model, new PushMsg.Requested(new BranchName("old")))
                        .model()
                        .popup());
    }

    @Test
    void failedPullIsStored() {
        assertEquals(
                Option.of("Pulling branch main failed: boom"),
                errorText(Update.update(loaded(), failed(new PullCmd.Pull(new BranchName("main")), "boom"))
                        .model()));
        assertEquals(
                Option.of("Fast-forwarding branch feature failed: boom"),
                errorText(Update.update(
                                loaded(),
                                failed(
                                        new PullCmd.FastForward(
                                                new BranchName("feature"),
                                                new BranchRef.Remote(
                                                        new RemoteBranch("origin", new BranchName("feature")))),
                                        "boom"))
                        .model()));
    }

    @Test
    void newBranchRequestOpensTheDialogAndCancelClosesIt() {
        Model open = NameAsked.asked(loaded(), new NewBranchMsg.Requested(new BranchName("feature")));
        assertEquals(Option.of(new NewBranchPopup(new BranchName("feature"))), open.popup());

        Next cancelled = Update.update(open, new PopupMsg.Dismissed(NewBranchPopup.class));
        assertEquals(Option.none(), cancelled.model().popup());
        assertEquals(List.of(), cancelled.cmds());
    }

    @Test
    void newBranchRequestedAtACommitOpensTheDialogWithItsSha() {
        net.vanfleteren.jazygit.core.repo.Commit commit = net.vanfleteren.jazygit.core.git.model.Fixtures.commit(
                new Sha("abc1234567"), "Ada", "a@e.com", java.time.Instant.EPOCH, "msg", "");
        Model model = Update.update(loaded(), TestModels.commitsLoaded(List.of(commit)))
                .model();

        assertEquals(
                Option.of(new NewBranchPopup(new Revision.Commit(new Sha("abc1234567")), Option.none())),
                NameAsked.asked(model, new NewBranchMsg.RequestedAtCommit(commit.sha()))
                        .popup());
        assertEquals(
                Option.none(),
                NameAsked.asked(model, new NewBranchMsg.RequestedAtCommit(new Sha("elsewhere")))
                        .popup());
    }

    @Test
    void confirmedNewBranchIsCreatedAtTheBase() {
        Model open = NameAsked.asked(loaded(), new NewBranchMsg.Requested(new BranchName("feature")));

        Next next = Update.update(typed(open, " topic "), new NewBranchMsg.Confirmed());

        assertEquals(
                List.of(new NewBranchCmd(
                        new BranchName("topic"),
                        new BranchRef.Local(new BranchName("feature")),
                        Option.of(new BranchName("feature")))),
                next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void blankNewBranchNameKeepsTheDialogOpen() {
        Model open = NameAsked.asked(loaded(), new NewBranchMsg.Requested(new BranchName("feature")));

        Next next = Update.update(typed(open, "  "), new NewBranchMsg.Confirmed());

        assertEquals(List.of(), next.cmds());
        assertEquals(
                Option.of(new NewBranchPopup(new BranchName("feature")).withText("  ")),
                next.model().popup());
    }

    @Test
    void failedBranchCreationIsStored() {
        Model model = Update.update(
                        loaded(),
                        failed(
                                new NewBranchCmd(
                                        new BranchName("topic"),
                                        new BranchRef.Local(new BranchName("main")),
                                        Option.none()),
                                "boom"))
                .model();

        assertEquals(Option.of("Creating branch topic failed: boom"), errorText(model));
    }

    @Test
    void renameRequestOpensTheDialogAndCancelClosesIt() {
        Model open = Update.update(loaded(), new RenameBranchMsg.Requested(new BranchName("feature")))
                .model();
        assertEquals(Option.of(new RenameBranchPopup(new BranchName("feature"))), open.popup());

        Next cancelled = Update.update(open, new PopupMsg.Dismissed(RenameBranchPopup.class));
        assertEquals(Option.none(), cancelled.model().popup());
        assertEquals(List.of(), cancelled.cmds());
    }

    @Test
    void theCheckedOutBranchCanBeRenamedButNotABusyOrUnknownOne() {
        Model pushing = TestModels.busy(loaded(), new BranchRef.Local(new BranchName("feature")), PushCmd.PUSH);

        assertEquals(
                Option.of(new RenameBranchPopup(new BranchName("main"))),
                Update.update(pushing, new RenameBranchMsg.Requested(new BranchName("main")))
                        .model()
                        .popup());
        assertEquals(
                Option.none(),
                Update.update(pushing, new RenameBranchMsg.Requested(new BranchName("feature")))
                        .model()
                        .popup());
        assertEquals(
                Option.none(),
                Update.update(pushing, new RenameBranchMsg.Requested(new BranchName("nope")))
                        .model()
                        .popup());
    }

    @Test
    void confirmedRenameRenamesTheBranch() {
        Model open = Update.update(loaded(), new RenameBranchMsg.Requested(new BranchName("feature")))
                .model();

        Next next = Update.update(typed(open, " topic "), new RenameBranchMsg.Confirmed());

        assertEquals(List.of(new RenameBranchCmd(new BranchName("feature"), new BranchName("topic"))), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void blankRenameKeepsTheDialogOpenAndTheSameNameClosesIt() {
        Model open = Update.update(loaded(), new RenameBranchMsg.Requested(new BranchName("feature")))
                .model();

        Next blank = Update.update(typed(open, "  "), new RenameBranchMsg.Confirmed());
        assertEquals(List.of(), blank.cmds());
        assertEquals(
                Option.of(new RenameBranchPopup(new BranchName("feature"), "  ")),
                blank.model().popup());

        Next same = Update.update(typed(open, "feature "), new RenameBranchMsg.Confirmed());
        assertEquals(List.of(), same.cmds());
        assertEquals(Option.none(), same.model().popup());
    }

    @Test
    void failedRenameIsStored() {
        Model model = Update.update(
                        loaded(),
                        failed(new RenameBranchCmd(new BranchName("feature"), new BranchName("main")), "boom"))
                .model();

        assertEquals(Option.of("Renaming branch feature failed: boom"), errorText(model));
    }

    @Test
    void deleteRequestOpensThePopupOnlyForAnotherKnownBranch() {
        Model model = loaded();

        assertEquals(
                Option.of(new DeleteBranchPopup(
                        new BranchName("feature"),
                        new RemoteBranch(RemoteBranch.DEFAULT_REMOTE, new BranchName("feature")),
                        Option.none())),
                Update.update(model, new DeleteBranchMsg.Requested(new BranchName("feature")))
                        .model()
                        .popup());
        assertEquals(
                Option.none(),
                Update.update(model, new DeleteBranchMsg.Requested(new BranchName("main")))
                        .model()
                        .popup());
        assertEquals(
                Option.none(),
                Update.update(model, new DeleteBranchMsg.Requested(new BranchName("gone")))
                        .model()
                        .popup());
    }

    @Test
    void remoteScopesAreRefusedForALocalOnlyBranch() {
        Model open = Update.update(loaded(), new DeleteBranchMsg.Requested(new BranchName("feature")))
                .model();

        for (DeleteScope scope : List.of(DeleteScope.REMOTE, DeleteScope.BOTH)) {
            Next next = Update.update(open, new DeleteBranchMsg.Chosen(scope));
            assertEquals(List.of(), next.cmds());
            assertEquals(
                    Option.of(new DeleteBranchPopup(
                            new BranchName("feature"),
                            new RemoteBranch(RemoteBranch.DEFAULT_REMOTE, new BranchName("feature")),
                            Option.none())),
                    next.model().popup());
        }
        assertEquals(
                List.of(new DeleteBranchCmd.DeleteBranch(
                        new BranchName("feature"),
                        new RemoteBranch("origin", new BranchName("feature")),
                        DeleteScope.LOCAL)),
                Update.update(open, new DeleteBranchMsg.Chosen(DeleteScope.LOCAL))
                        .cmds());
    }

    @Test
    void remoteScopesAreRefusedForTheDefaultBranch() {
        Model model = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                                Fixtures.branch(
                                        new BranchName("trunk"),
                                        false,
                                        new Sha("tttt"),
                                        java.time.Instant.EPOCH,
                                        true,
                                        true)))
                .model();
        Model open = Update.update(model, new DeleteBranchMsg.Requested(new BranchName("trunk")))
                .model();

        assertEquals(
                List.of(),
                Update.update(open, new DeleteBranchMsg.Chosen(DeleteScope.REMOTE))
                        .cmds());
        assertEquals(
                List.of(),
                Update.update(open, new DeleteBranchMsg.Chosen(DeleteScope.BOTH))
                        .cmds());
        assertEquals(
                List.of(new DeleteBranchCmd.DeleteBranch(
                        new BranchName("trunk"),
                        new RemoteBranch("origin", new BranchName("trunk")),
                        DeleteScope.LOCAL)),
                Update.update(open, new DeleteBranchMsg.Chosen(DeleteScope.LOCAL))
                        .cmds());
    }

    @Test
    void choosingAScopeDeletesTheBranchAndClosesThePopup() {
        Model withRemote = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("aaaa")),
                                Fixtures.branch(
                                        new BranchName("feature"),
                                        false,
                                        new Sha("ffff"),
                                        java.time.Instant.EPOCH,
                                        true)))
                .model();
        Model open = Update.update(withRemote, new DeleteBranchMsg.Requested(new BranchName("feature")))
                .model();

        Next next = TestModels.stepped(open, new DeleteBranchMsg.Chosen(DeleteScope.REMOTE));

        assertEquals(
                List.of(new DeleteBranchCmd.DeleteBranch(
                        new BranchName("feature"),
                        new RemoteBranch("origin", new BranchName("feature")),
                        DeleteScope.REMOTE)),
                next.cmds());
        assertEquals(Option.none(), next.model().popup());
        assertEquals(
                io.vavr.collection.HashSet.of(new BranchRef.Local(new BranchName("feature"))),
                next.model().jobs().busy().keySet());
    }

    @Test
    void aBranchBeingDeletedIsBusyUntilTheDeleteIsDone() {
        Model deleting = TestModels.stepped(
                        Update.update(tracking(), new DeleteBranchMsg.Requested(new BranchName("feature")))
                                .model(),
                        new DeleteBranchMsg.Chosen(DeleteScope.BOTH))
                .model();

        // Neither pushed nor deleted again meanwhile.
        assertEquals(
                List.of(),
                Update.update(deleting, new PushMsg.Requested(new BranchName("feature")))
                        .cmds());
        assertEquals(
                Option.none(),
                Update.update(deleting, new DeleteBranchMsg.Requested(new BranchName("feature")))
                        .model()
                        .popup());

        DeleteBranchCmd.DeleteBranch both = new DeleteBranchCmd.DeleteBranch(
                new BranchName("feature"), new RemoteBranch("origin", new BranchName("feature")), DeleteScope.BOTH);
        assertEquals(
                io.vavr.collection.HashSet.empty(),
                TestModels.done(
                                deleting,
                                both,
                                succeeded(new DeleteBranchCmd.DeleteBranch(
                                        new BranchName("feature"),
                                        new RemoteBranch("origin", new BranchName("feature")),
                                        DeleteScope.LOCAL)))
                        .model()
                        .jobs()
                        .busy()
                        .keySet());
        assertEquals(
                io.vavr.collection.HashSet.empty(),
                TestModels.done(
                                deleting,
                                both,
                                failed(
                                        new DeleteBranchCmd.DeleteBranch(
                                                new BranchName("feature"),
                                                new RemoteBranch("origin", new BranchName("feature")),
                                                DeleteScope.LOCAL),
                                        "boom"))
                        .model()
                        .jobs()
                        .busy()
                        .keySet());
    }

    @Test
    void cancellingClosesThePopupWithoutDeleting() {
        Model open = Update.update(loaded(), new DeleteBranchMsg.Requested(new BranchName("feature")))
                .model();

        Next next = Update.update(open, new PopupMsg.Dismissed(DeleteBranchPopup.class));

        assertEquals(List.of(), next.cmds());
        assertEquals(Option.none(), next.model().popup());
    }

    @Test
    void failedDeletionIsStored() {
        Model model = Update.update(
                        loaded(),
                        failed(
                                new DeleteBranchCmd.DeleteBranch(
                                        new BranchName("feature"),
                                        new RemoteBranch("origin", new BranchName("feature")),
                                        DeleteScope.LOCAL),
                                "boom"))
                .model();

        assertEquals(Option.of("Deleting branch feature failed: boom"), errorText(model));
    }

    @Test
    void checkedOutReloadsStatusAndBranches() {
        Next next = Update.update(
                loaded(), succeeded(new CheckoutCmd.Checkout(new BranchName("feature")), "git checkout feature"));

        assertEquals(
                List.of(
                        new LoadStatus(),
                        LoadBranches.LISTED,
                        new net.vanfleteren.jazygit.kernel.state.load.LoadStashes(),
                        new net.vanfleteren.jazygit.kernel.state.load.LoadWorktrees()),
                next.cmds());
        assertEquals(Option.none(), next.model().outcome().error());
    }

    @Test
    void failedCheckoutIsStoredAndTheRepositoryReadAgain() {
        Next next = Update.update(
                loaded(),
                failed(new CheckoutCmd.Checkout(new BranchName("feature")), "local changes would be overwritten"));

        assertEquals(
                Option.of("Checking out feature failed: local changes would be overwritten"), errorText(next.model()));
        assertEquals(
                List.of(
                        new LoadStatus(),
                        LoadBranches.LISTED,
                        new LoadStashes(),
                        new net.vanfleteren.jazygit.kernel.state.load.LoadWorktrees()),
                next.cmds());
    }

    @Test
    void rebaseRequestOfAnotherBranchOpensTheChoiceForTheCheckedOutOne() {
        Model model = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("1")),
                                Fixtures.branch(new BranchName("feature"), false, new Sha("2"))))
                .model();

        Next next = Update.update(model, new RebaseMsg.Requested(new BranchRef.Local(new BranchName("feature"))));

        assertEquals(
                Option.of(new RebasePopup(
                        new BranchName("main"), new BranchRef.Local(new BranchName("feature")), Option.none())),
                next.model().popup(RebasePopup.class));
        assertEquals(List.of(), next.cmds());
    }

    @Test
    void unknownBranchesCannotBeRebasedOnto() {
        Model model = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("1")),
                                Fixtures.branch(new BranchName("feature"), false, new Sha("2"))))
                .model();

        assertEquals(
                Option.none(),
                Update.update(model, new RebaseMsg.Requested(new BranchRef.Local(new BranchName("nope"))))
                        .model()
                        .popup(RebasePopup.class));
    }

    @Test
    void choosingARebaseClosesThePopupAndRebases() {
        Model open = localBranchesRead(
                        loaded(),
                        List.of(
                                Fixtures.branch(new BranchName("main"), true, new Sha("1")),
                                Fixtures.branch(new BranchName("feature"), false, new Sha("2"))))
                .model();
        open = Update.update(open, new RebaseMsg.Requested(new BranchRef.Local(new BranchName("feature"))))
                .model();

        Next next = Update.update(open, new RebaseMsg.Chosen(RebaseMsg.Target.ONTO));

        assertEquals(List.of(new RebaseCmd(new BranchRef.Local(new BranchName("feature")))), next.cmds());
        assertEquals(Option.none(), next.model().popup(RebasePopup.class));
    }

    @Test
    void aFailedRebaseShowsTheError() {
        Next next = Update.update(
                loaded(), failed(new RebaseCmd(new BranchRef.Local(new BranchName("feature"))), "conflict"));

        assertEquals(Option.of("Rebasing onto feature failed: conflict"), errorText(next.model()));
    }
}
