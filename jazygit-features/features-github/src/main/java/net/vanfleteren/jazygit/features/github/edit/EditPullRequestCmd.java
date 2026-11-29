package net.vanfleteren.jazygit.features.github.edit;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.gh.model.PullRequestEdit;
import net.vanfleteren.jazygit.core.gh.process.GhFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.PrNumber;
import net.vanfleteren.jazygit.features.github.GitHubFailure;
import net.vanfleteren.jazygit.features.github.GitHubServices;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Msg;
import net.vanfleteren.jazygit.kernel.state.operation.Operation;
import net.vanfleteren.jazygit.kernel.state.operation.OperationCmd;

/**
 * Writing the body of a pull request in the editor, and saving what was changed of it (ADR 59).
 */
public sealed interface EditPullRequestCmd extends Cmd {

    // The branch is not busy meanwhile: an edit does not touch it, so it waits for nothing done to it, nor holds
    // anything up; the popup tells it is being saved.
    Operation EDIT_PR = Operation.of("github.log.title.editPr", "github.error.editPr.failed");

    Operation EDIT_BODY = Operation.of("github.log.title.editPrBody", "github.error.editPrBody.failed");

    /**
     * The file the body is written in, in the editor; editors take it for Markdown, as GitHub does.
     */
    String FILE_NAME = "PR_BODY.md";

    /**
     * Opens {@code text} in git's editor, with the terminal handed over to it, and reports how it was saved.
     */
    record EditBody(String text) implements EditPullRequestCmd {

        @Override
        public Msg run(Env env) {
            return env.terminal()
                    .handOver(() -> env.git().editor().editText(FILE_NAME, text))
                    .mapLeft(Failure::of)
                    .fold(
                            this::failed,
                            edited -> new EditPullRequestMsg.EditorClosed(edited.saved(), edited.commands()));
        }

        @Override
        public Msg failed(Failure failure) {
            return new EditPullRequestMsg.EditorFailed(failure);
        }
    }

    /**
     * Saves what was changed of pull request {@code number}, from {@code branch}: what {@code edit} changes of its
     * title, body and base, then, when {@code draft} is given, makes it a draft or ready for review, as gh does that
     * apart.
     */
    record SavePullRequest(BranchName branch, PrNumber number, PullRequestEdit edit, Option<Boolean> draft)
            implements EditPullRequestCmd, OperationCmd {

        @Override
        public Operation operation() {
            return EDIT_PR;
        }

        @Override
        public Option<String> subject() {
            return Option.of(branch.value());
        }

        /**
         * A new base or draft shows on the branch, so the pull requests are read again.
         */
        @Override
        public boolean changesForge() {
            return edit.base().isDefined() || draft.isDefined();
        }

        @Override
        public Msg run(Env env) {
            Either<GhFailure, List<ExecutedCommand>> saved = edit.changes()
                    ? GitHubServices.of(env).pullRequests().edit(number, edit)
                    : Either.right(List.empty());
            return saved.mapLeft(GitHubFailure::of)
                    .fold(
                            this::failed,
                            edited -> draft.map(drafting -> GitHubServices.of(env)
                                            .pullRequests()
                                            .setDraft(number, drafting)
                                            .fold(
                                                    failure -> partly(edited, failure),
                                                    drafted -> succeeded(edited.appendAll(drafted))))
                                    .getOrElse(() -> succeeded(edited)));
        }

        /**
         * Making it a draft or ready failed, after {@code edited} ran, which saved what {@code edit} changes, if it
         * changes anything.
         */
        private Msg partly(List<ExecutedCommand> edited, GhFailure failure) {
            return new EditPullRequestMsg.SaveFailed(
                    this,
                    GitHubFailure.of(new GhFailure(failure.error(), edited.appendAll(failure.commands()))),
                    edit.changes());
        }

        @Override
        public Msg succeeded(List<ExecutedCommand> commands) {
            return new EditPullRequestMsg.Saved(this, commands);
        }

        @Override
        public Msg failed(Failure failure) {
            return new EditPullRequestMsg.SaveFailed(this, failure, false);
        }
    }
}
