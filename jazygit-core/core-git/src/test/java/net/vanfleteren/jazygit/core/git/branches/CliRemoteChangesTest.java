package net.vanfleteren.jazygit.core.git.branches;

import static org.junit.jupiter.api.Assertions.*;

import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.nio.file.Path;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.process.CommandLine;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.zeroturnaround.exec.ProcessExecutor;

/**
 * Adding, renaming, pointing elsewhere and removing remotes, and fetching one as the user asks (ADR 218).
 */
class CliRemoteChangesTest {

    private static final RemoteName ORIGIN = new RemoteName("origin");
    private static final RemoteName UPSTREAM = new RemoteName("upstream");

    @TempDir
    Path dir;

    private static String git(Path in, String... args) throws Exception {
        java.util.List<String> command = new java.util.ArrayList<>(java.util.List.of("git"));
        command.addAll(java.util.List.of(args));
        return new ProcessExecutor()
                .command(command)
                .directory(in.toFile())
                .readOutput(true)
                .redirectErrorStream(true)
                .exitValueNormal()
                .execute()
                .outputUTF8();
    }

    /**
     * A bare repository with a commit on main, and an empty repository without remotes, which is returned.
     */
    private Path emptyRepoBesides(Path origin) throws Exception {
        Path seed = dir.resolve("seed");
        Path repo = dir.resolve("repo");
        git(dir, "init", "-q", "--bare", "-b", "main", origin.toString());
        git(dir, "clone", "-q", origin.toString(), seed.toString());
        git(seed, "-c", "user.name=t", "-c", "user.email=t@t", "commit", "-q", "--allow-empty", "-m", "first");
        git(seed, "push", "-q", "origin", "main");
        git(dir, "init", "-q", "-b", "main", repo.toString());
        return repo;
    }

    private static CliRemotes remotes(Path repo) {
        return new CliRemotes(repo, HashMap::empty);
    }

    /** {@code path} as a command line shows it: quoted when it holds a character a shell reads, as "\" on Windows. */
    private static String arg(Path path) {
        return CommandLine.format(List.of(path.toString()));
    }

    @Test
    void anAddedRemoteIsFetchedRightAway() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);

        List<ExecutedCommand> ran =
                remotes(repo).add(ORIGIN, new RemoteUrl(origin.toString())).get();

        assertEquals(origin + "\n", git(repo, "config", "remote.origin.url"));
        assertTrue(git(repo, "branch", "-r").contains("origin/main"));
        assertEquals(
                List.of(
                        "git remote add -- origin " + arg(origin),
                        "git fetch --porcelain --prune --no-write-fetch-head origin"),
                ran.map(ExecutedCommand::line));
    }

    @Test
    void anAddedRemoteThatCannotBeFetchedStaysAndTheFailureSaysWhatRan() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);
        Path nowhere = dir.resolve("nowhere.git");

        GitFailure failure =
                remotes(repo).add(ORIGIN, new RemoteUrl(nowhere.toString())).getLeft();

        assertEquals(nowhere + "\n", git(repo, "config", "remote.origin.url"));
        assertEquals(2, failure.commands().size());
        assertEquals(
                "git remote add -- origin " + arg(nowhere),
                failure.commands().head().line());
    }

    @Test
    void aUrlStartingWithADashIsNoOption() throws Exception {
        Path repo = emptyRepoBesides(dir.resolve("origin.git"));

        assertTrue(remotes(repo).setUrl(ORIGIN, new RemoteUrl("x")).isLeft());
        git(repo, "remote", "add", "origin", "somewhere");
        remotes(repo).setUrl(ORIGIN, new RemoteUrl("-weird")).get();

        assertEquals("-weird\n", git(repo, "config", "remote.origin.url"));
    }

    @Test
    void renamingMovesTheRemoteTrackingBranchesAndTheUpstreams() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);
        git(repo, "remote", "add", "origin", origin.toString());
        git(repo, "fetch", "-q", "origin");
        git(repo, "checkout", "-q", "-b", "local", "--track", "origin/main");

        remotes(repo).rename(ORIGIN, UPSTREAM).get();

        assertTrue(git(repo, "branch", "-r").contains("upstream/main"));
        assertEquals("upstream\n", git(repo, "config", "branch.local.remote"));
    }

    @Test
    void removingTakesItsBranchesAlong() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);
        git(repo, "remote", "add", "origin", origin.toString());
        git(repo, "fetch", "-q", "origin");

        remotes(repo).remove(ORIGIN).get();

        assertEquals("", git(repo, "remote"));
        assertEquals("", git(repo, "branch", "-r"));
    }

    @Test
    void theLeftoversOfARemoteWithoutConfigurationGoWhereRemovingItIsRefused() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);
        git(repo, "remote", "add", "origin", origin.toString());
        git(repo, "remote", "add", "originals", origin.toString());
        git(repo, "fetch", "-q", "origin");
        git(repo, "fetch", "-q", "originals");
        git(repo, "remote", "set-head", "origin", "main");
        git(repo, "config", "--remove-section", "remote.origin");

        assertTrue(remotes(repo).remove(ORIGIN).isLeft());
        List<ExecutedCommand> ran = remotes(repo).removeLeftovers(ORIGIN).get();

        // One command, however many branches are left.
        assertEquals(1, ran.size(), ran.toString());
        assertTrue(
                ran.head().line().startsWith("git branch -r -d -- origin/"),
                ran.head().line());

        // Not those of another remote whose name starts with it; a newer git also keeps its HEAD.
        String left = git(repo, "for-each-ref", "--format=%(refname)", "refs/remotes");
        assertFalse(left.contains("refs/remotes/origin/"), left);
        assertTrue(left.contains("refs/remotes/originals/main"), left);
    }

    @Test
    void fetchingNowLogsTheFetch() throws Exception {
        Path origin = dir.resolve("origin.git");
        Path repo = emptyRepoBesides(origin);
        git(repo, "remote", "add", "origin", origin.toString());

        List<ExecutedCommand> ran = remotes(repo).fetchNow(ORIGIN).get();

        assertEquals(
                List.of("git fetch --porcelain --prune --no-write-fetch-head origin"), ran.map(ExecutedCommand::line));
        assertTrue(git(repo, "branch", "-r").contains("origin/main"));
    }

    @Test
    void theAddressesAreReadWithTheBranchesTheFirstOfSeveralUrlsAsGitFetchesFromIt() {
        RemoteConfig config = RemoteConfig.parse("""
                remote.origin.url git@example.com:me/repo.git
                remote.origin.pushurl git@example.com:me/push.git
                remote.origin.pushurl git@example.com:me/mirror.git
                remote.upstream.url https://example.com/them/repo.git
                remote.upstream.url https://example.com/them/mirror.git
                """);

        assertEquals(
                new RemoteAddress(
                        Option.of(new RemoteUrl("git@example.com:me/repo.git")),
                        Option.of(new RemoteUrl("git@example.com:me/push.git"))),
                config.addresses().get(ORIGIN).get());
        assertEquals(
                RemoteAddress.of(new RemoteUrl("https://example.com/them/repo.git")),
                config.addresses().get(UPSTREAM).get());
    }
}
