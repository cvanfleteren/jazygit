package net.vanfleteren.jazygit.features.branches.tag;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import net.vanfleteren.jazygit.features.branches.panes.branches.BranchesPanel;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.KernelEvent;
import net.vanfleteren.jazygit.kernel.state.Loadable;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import net.vanfleteren.jazygit.kernel.state.load.AheadUpdate;
import net.vanfleteren.jazygit.kernel.state.load.LoadCommits;
import net.vanfleteren.jazygit.kernel.state.operation.OperationUpdate;

/**
 * Reading the tags while their tab is shown (ADR 216): when it is shown, after an operation of the app, after a fetch,
 * which brings the remote's tags, after the log is read again, as when the refs changed outside the app, and in
 * another worktree opened; one read at a time.
 */
public final class TagsUpdate {

    private TagsUpdate() {}

    public static Next update(Model model, TagsMsg msg) {
        return switch (msg) {
            case TagsMsg.Read(List<TagEntry> tags) ->
                read(model, view(model).tags().reload(tags));
            case TagsMsg.Failed(Failure failure) ->
                read(model, view(model).tags().failed(failure));
            case TagsMsg.Changed(TagCmd cmd, List<ExecutedCommand> commands) -> changed(model, cmd, commands);
            case TagsMsg.Highlighted(Tag tag) ->
                Next.of(model.withPart(TagsView.PART, view(model).withHighlighted(Option.of(tag))));
        };
    }

    /**
     * What the tags do once {@code event} happened: they are read when their tab is shown, and again then after an
     * operation, a fetch, a read of the log, and in another worktree opened. Hidden, they read nothing.
     */
    public static Next reacting(Model model, KernelEvent event) {
        return switch (event) {
            case KernelEvent.TabShown(var pane, var tab)
            when pane.equals(BranchesPanel.PANE) && tab.equals(TagsView.TAB) -> reread(model);
            case KernelEvent.LogRead _,
                    KernelEvent.OperationDone _,
                    KernelEvent.RepositoryOpened _,
                    KernelEvent.Fetched _ -> shown(model) ? reread(model) : Next.of(model);
            case KernelEvent.TabShown _,
                    KernelEvent.ScreenShown _,
                    KernelEvent.ChangesOpened _,
                    KernelEvent.Switched _,
                    KernelEvent.FileToOpen _,
                    KernelEvent.RemoteChanged _ -> Next.of(model);
        };
    }

    /**
     * {@code cmd} done, as any operation is, and the log read again, whose commits show their tags.
     */
    private static Next changed(Model model, TagCmd cmd, List<ExecutedCommand> commands) {
        Next done = OperationUpdate.succeeded(model, cmd, commands);
        return done.and(new LoadCommits(AheadUpdate.ofHead(done.model())));
    }

    /**
     * Whether the branches pane of {@code model} shows the tags.
     */
    public static boolean shown(Model model) {
        return model.repoView().tab(BranchesPanel.PANE).contains(TagsView.TAB);
    }

    /**
     * Reads the tags; once the read that runs is done, when one does.
     */
    static Next reread(Model model) {
        TagsView view = view(model);
        if (view.reading()) {
            return Next.of(model.withPart(TagsView.PART, view.withAgain(true)));
        }
        return Next.of(model.withPart(TagsView.PART, view.withReading(true)), new ReadTags());
    }

    /**
     * {@code model} with {@code tags} read, reading again if that was asked for while it read and the tab is still
     * shown.
     */
    private static Next read(Model model, Loadable<List<TagEntry>> tags) {
        TagsView view = view(model);
        Model done = model.withPart(
                TagsView.PART, view.withTags(tags).withReading(false).withAgain(false));
        return view.again() && shown(done) ? reread(done) : Next.of(done);
    }

    private static TagsView view(Model model) {
        return model.part(TagsView.PART);
    }
}
