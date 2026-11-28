package net.vanfleteren.jazygit.features.branches.tag.push;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.AllBranches;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteSetup;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.TestModels;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import org.junit.jupiter.api.Test;

/**
 * Pushing a tag to the remote the tags go to, once confirmed (ADR 216).
 */
class PushTagTest {

    private static final Tag V1 = new Tag("v1");
    private static final RemoteName ORIGIN = new RemoteName("origin");

    @Test
    void pushingATagAsksToConfirmNamingTheRemote() {
        Next asked = Update.update(loaded(), new PushTagMsg.Requested(V1));

        assertEquals(Option.of(new PushTagPopup(V1, ORIGIN)), asked.model().popup());
        assertEquals(List.empty(), asked.cmds());
    }

    @Test
    void confirmingPushesIt() {
        Model asked = Update.update(loaded(), new PushTagMsg.Requested(V1)).model();

        Next pushed = Update.update(asked, new PushTagMsg.Confirmed());

        assertEquals(List.of(new PushTagCmd(V1, ORIGIN)), pushed.cmds());
        assertEquals(Option.none(), pushed.model().popup());
    }

    @Test
    void withoutARemoteItSaysSo() {
        Model noRemote = Update.update(
                        loaded(),
                        TestModels.branchesLoaded(new AllBranches(TestModels.BRANCHES, List.empty(), RemoteSetup.NONE)))
                .model();

        Next refused = Update.update(noRemote, new PushTagMsg.Requested(V1));

        assertEquals(List.empty(), refused.cmds());
        assertEquals(
                Option.of(new TagError.NoRemote(V1)), refused.model().outcome().error());
    }
}
