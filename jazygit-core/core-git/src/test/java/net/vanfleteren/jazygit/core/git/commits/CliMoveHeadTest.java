package net.vanfleteren.jazygit.core.git.commits;

import static net.vanfleteren.jazygit.core.git.CliGitFixture.gitIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.vavr.collection.List;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeoutException;
import net.vanfleteren.jazygit.core.git.CliGitFixture;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.model.HeadMove;
import net.vanfleteren.jazygit.core.git.model.ResetMode;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.ReflogEntry;
import net.vanfleteren.jazygit.core.repo.Sha;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Moving HEAD back in a real repository, as undo does (ADR 219), with the reflog entry it writes marked.
 */
class CliMoveHeadTest {

    @TempDir
    Path repo;

    private Git repository;

    @BeforeEach
    void setUp() throws Exception {
        repository = CliGitFixture.init(repo);
    }

    @Test
    void aResetBackIsWrittenToTheReflogAsAnUndo() throws Exception {
        Sha initial = head();
        git("commit", "-q", "--allow-empty", "-m", "Second");

        List<String> executed = repository
                .commits()
                .moveHead(new HeadMove.Reset(initial, ResetMode.KEEP), ReflogEntry.UNDO_ACTION)
                .get()
                .map(ExecutedCommand::line);

        assertEquals(List.of("git reset --quiet --keep " + initial.value()), executed);
        assertEquals(initial, head());
        assertEquals(
                "jazygit: undo: updating HEAD",
                git("reflog", "-1", "--format=%gs").strip());
    }

    @Test
    void aResetThatKeepsRefusesWhenAFileItMovesHasChanges() throws Exception {
        Sha initial = head();
        Files.writeString(repo.resolve("README.md"), "changed\n");
        git("commit", "-q", "-am", "Second");
        Files.writeString(repo.resolve("README.md"), "changed again\n");

        assertInstanceOf(
                GitError.CommandFailed.class,
                repository
                        .commits()
                        .moveHead(new HeadMove.Reset(initial, ResetMode.KEEP), ReflogEntry.UNDO_ACTION)
                        .getLeft()
                        .error());
        assertEquals("changed again\n", Files.readString(repo.resolve("README.md")));
    }

    @Test
    void aCheckoutBackIsWrittenToTheReflogAsAnUndo() throws Exception {
        Sha initial = head();
        git("checkout", "-q", "-b", "feature");
        git("commit", "-q", "--allow-empty", "-m", "Second");

        repository
                .commits()
                .moveHead(new HeadMove.ToBranch(new BranchName("main")), ReflogEntry.UNDO_ACTION)
                .get();
        assertEquals("main", git("branch", "--show-current").strip());
        assertEquals("jazygit: undo", git("reflog", "-1", "--format=%gs").strip());

        repository
                .commits()
                .moveHead(new HeadMove.Detached(initial), ReflogEntry.UNDO_ACTION)
                .get();
        assertEquals("", git("branch", "--show-current").strip());
        assertEquals(initial, head());
    }

    @Test
    void aCheckoutBackThatWouldOverwriteChangesSaysSo() throws Exception {
        git("checkout", "-q", "-b", "feature");
        Files.writeString(repo.resolve("README.md"), "feature\n");
        git("commit", "-q", "-am", "Second");
        Files.writeString(repo.resolve("README.md"), "dirty\n");

        assertInstanceOf(
                GitError.LocalChanges.class,
                repository
                        .commits()
                        .moveHead(new HeadMove.ToBranch(new BranchName("main")), ReflogEntry.UNDO_ACTION)
                        .getLeft()
                        .error());
    }

    private Sha head() throws IOException, InterruptedException, TimeoutException {
        return new Sha(git("rev-parse", "HEAD").strip());
    }

    private String git(String... args) throws IOException, InterruptedException, TimeoutException {
        return gitIn(repo, args);
    }
}
