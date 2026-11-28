package net.vanfleteren.jazygit.kernel.ui.commits;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.tamboui.toolkit.app.ToolkitTestRunner;
import io.vavr.collection.List;
import java.time.Instant;
import net.vanfleteren.jazygit.core.repo.Commit;
import net.vanfleteren.jazygit.core.repo.CommitMessage;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.ui.RenderedText;
import org.junit.jupiter.api.Test;

/**
 * A commit row drawn narrower than it is: its tags keep the spaces around them, and what does not fit is cut at the
 * end, the subject first.
 */
class CommitRowsWidthTest {

    private static final Commit TAGGED = new Commit(
            new Sha("abcdef0"),
            "Ada",
            "ada@example.com",
            Instant.EPOCH,
            new CommitMessage("Release it", ""),
            List.empty(),
            List.of(new Tag("snapshot-v1"), new Tag("snapshot-v2"), new Tag("really-long-tag-name")));

    @Test
    void theTagsKeepTheirSpacesAndTheSubjectIsCutFirst() throws Exception {
        assertEquals("abcdef0 Ad ○ snapshot-v1 snapshot-v2 rea", drawn(40));
    }

    @Test
    void manyTagsAreCutAtTheEndNotBetween() throws Exception {
        assertEquals("abcdef0 Ad ○ snapshot-v1 sn", drawn(27));
    }

    private static String drawn(int width) throws Exception {
        try (ToolkitTestRunner testRunner = ToolkitTestRunner.runTest(
                () -> CommitRows.row(TAGGED, "○ ", false).element())) {
            return RenderedText.ofSize(
                            testRunner,
                            () -> CommitRows.row(TAGGED, "○ ", false).element(),
                            width,
                            1)
                    .lines()
                    .findFirst()
                    .orElse("")
                    .stripTrailing();
        }
    }
}
