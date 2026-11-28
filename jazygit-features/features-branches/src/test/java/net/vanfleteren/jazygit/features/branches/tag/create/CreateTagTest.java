package net.vanfleteren.jazygit.features.branches.tag.create;

import static net.vanfleteren.jazygit.kernel.state.TestModels.loaded;
import static net.vanfleteren.jazygit.kernel.state.TestModels.typed;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.List;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.branches.StubTags;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.features.branches.tag.TagError;
import net.vanfleteren.jazygit.kernel.state.Model;
import net.vanfleteren.jazygit.kernel.state.Update;
import net.vanfleteren.jazygit.kernel.state.Update.Next;
import org.junit.jupiter.api.Test;

/**
 * Creating a tag at a commit or at HEAD: its name, then its message, which makes it annotated (ADR 216).
 */
class CreateTagTest {

    private static final Revision AT = new Revision.Commit(new Sha("c".repeat(40)));

    /**
     * {@code model} asked for a tag at {@link #AT}, with {@code name} typed and confirmed.
     */
    private static Next named(String name) {
        Model open = Update.update(loaded(), new CreateTagMsg.Requested(AT)).model();
        return Update.update(typed(open, name), new CreateTagMsg.NameConfirmed());
    }

    @Test
    void aTagIsAskedForByItsNameFirst() {
        Next asked = Update.update(loaded(), new CreateTagMsg.Requested(new Revision.Head()));

        assertEquals(
                Option.of(new CreateTagPopup(new Revision.Head())),
                asked.model().popup());
        assertEquals(List.empty(), asked.cmds());
    }

    @Test
    void aValidNameAsksForTheMessage() {
        Next asked = named(" v1.0 ");

        assertEquals(
                Option.of(new TagMessagePopup(AT, new Tag("v1.0"))),
                asked.model().popup());
        assertEquals(List.empty(), asked.cmds());
    }

    @Test
    void aBlankNameKeepsTheDialogOpenSayingNothing() {
        Next kept = named("  ");

        assertTrue(kept.model().popup().get() instanceof CreateTagPopup);
        assertEquals(Option.none(), kept.model().outcome().error());
    }

    @Test
    void aNameGitWouldRefuseSaysWhyAndKeepsWhatWasTyped() {
        Next refused = named("v 1");

        assertEquals(Option.of(new CreateTagPopup(AT, "v 1")), refused.model().popup());
        assertEquals(
                Option.of(new TagError.InvalidName("v 1")),
                refused.model().outcome().error());
        assertEquals(List.empty(), refused.cmds());
    }

    @Test
    void anEmptyMessageMakesALightweightTag() {
        Next created = Update.update(named("v1").model(), new CreateTagMsg.MessageConfirmed());

        assertEquals(List.of(new CreateTagCmd(new Tag("v1"), AT, Option.none())), created.cmds());
        assertEquals(Option.none(), created.model().popup());
    }

    @Test
    void aMessageMakesAnAnnotatedTag() {
        Model asked = typed(named("v1").model(), "  Release 1  ");

        Next created = Update.update(asked, new CreateTagMsg.MessageConfirmed());

        assertEquals(List.of(new CreateTagCmd(new Tag("v1"), AT, Option.of("Release 1"))), created.cmds());
    }

    @Test
    void theCommandCreatesTheTagThroughGit() {
        java.util.List<String> created = new java.util.ArrayList<>();
        StubTags tags = new StubTags() {
            @Override
            public io.vavr.control.Either<GitFailure, List<ExecutedCommand>> create(
                    Tag tag, Revision at, Option<String> message) {
                created.add(tag.name() + " " + at.label() + " " + message.getOrElse("-"));
                return StubGit.ran("git tag");
            }
        };

        new CreateTagCmd(new Tag("v1"), AT, Option.of("Release"))
                .perform(StubGit.of().withTags(tags));

        assertEquals(java.util.List.of("v1 ccccccc Release"), created);
    }
}
