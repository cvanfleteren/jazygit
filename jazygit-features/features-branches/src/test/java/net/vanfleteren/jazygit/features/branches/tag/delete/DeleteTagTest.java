package net.vanfleteren.jazygit.features.branches.tag.delete;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.branches.StubRemotes;
import net.vanfleteren.jazygit.core.git.branches.StubTags;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.AllBranches;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import org.junit.jupiter.api.Test;

/**
 * Deleting a tag here, on the remote the tags go to, or both (ADR 216).
 */
class DeleteTagTest {

    private static final Tag V1 = new Tag("v1");
    private static final RemoteName ORIGIN = new RemoteName("origin");

    @Test
    void deletingATagAsksWhereNamingTheRemote() {
        Next asked = Update.update(loaded(), new DeleteTagMsg.Requested(V1));

        assertEquals(
                Option.of(new DeleteTagPopup(V1, Option.of(ORIGIN))),
                asked.model().popup());
    }

    @Test
    void eachChoiceDeletesWhereItSays() {
        Model asked = Update.update(loaded(), new DeleteTagMsg.Requested(V1)).model();

        assertEquals(
                List.of(DeleteScope.values())
                        .map(scope -> List.<Cmd>of(new DeleteTagCmd(V1, Option.of(ORIGIN), scope))),
                List.of(DeleteScope.values())
                        .map(scope -> Update.update(asked, new DeleteTagMsg.Chosen(scope))
                                .cmds()));
    }

    @Test
    void withoutARemoteOnlyTheLocalTagCanBeDeleted() {
        Model noRemote = Update.update(
                        loaded(),
                        TestModels.branchesLoaded(new AllBranches(TestModels.BRANCHES, List.empty(), RemoteSetup.NONE)))
                .model();
        Model asked = Update.update(noRemote, new DeleteTagMsg.Requested(V1)).model();

        assertEquals(Option.of(new DeleteTagPopup(V1, Option.none())), asked.popup());
        assertEquals(
                List.empty(),
                Update.update(asked, new DeleteTagMsg.Chosen(DeleteScope.REMOTE))
                        .cmds());
        assertEquals(
                List.of(DeleteTagCmd.local(V1)),
                Update.update(asked, new DeleteTagMsg.Chosen(DeleteScope.LOCAL)).cmds());
    }

    @Test
    void bothDeletesOnTheRemoteFirstAndStopsWhenThatFails() {
        java.util.List<String> ran = new java.util.ArrayList<>();
        Git git = StubGit.of()
                .withRemotes(new StubRemotes() {
                    @Override
                    public Either<GitFailure, List<ExecutedCommand>> deleteRemoteTag(RemoteName remote, Tag tag) {
                        ran.add("remote " + remote.value() + " " + tag.name());
                        return StubGit.refused("git push", "remote ref does not exist");
                    }
                })
                .withTags(new StubTags() {
                    @Override
                    public Either<GitFailure, List<ExecutedCommand>> delete(Tag tag) {
                        ran.add("local " + tag.name());
                        return StubGit.ran("git tag -d");
                    }
                });

        new DeleteTagCmd(V1, Option.of(ORIGIN), DeleteScope.BOTH).perform(git);
        new DeleteTagCmd(V1, Option.of(ORIGIN), DeleteScope.LOCAL).perform(git);

        assertEquals(java.util.List.of("remote origin v1", "local v1"), ran);
    }

    @Test
    void onlyDeletingOnTheRemoteGuardsTheRemoteRefs() {
        assertEquals(Option.none(), DeleteTagCmd.local(V1).guard());
        assertEquals(
                Option.of(Cmd.Guard.REMOTE_REFS), new DeleteTagCmd(V1, Option.of(ORIGIN), DeleteScope.REMOTE).guard());
    }
}
