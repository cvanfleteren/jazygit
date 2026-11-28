package net.vanfleteren.jazygit.core.git.branches;

import static net.vanfleteren.jazygit.core.git.CliGitFixture.gitIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import net.vanfleteren.jazygit.core.git.CliGitFixture;
import net.vanfleteren.jazygit.core.git.Git;
import net.vanfleteren.jazygit.core.git.StubGit;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.git.process.GitOutput;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Listing, creating and deleting the tags of a real repository, and pushing them to a remote and deleting them there
 * (ADR 216); the parser on fixed output of {@code git for-each-ref}.
 */
class CliTagsTest {

    private static final String A = "a".repeat(40);
    private static final String B = "b".repeat(40);
    private static final String F = GitOutput.FIELD_SEPARATOR;

    @TempDir
    Path repo;

    private Git repository;
    private Sha head;

    @BeforeEach
    void setUp() throws Exception {
        repository = CliGitFixture.init(repo);
        head = new Sha(gitIn(repo, "rev-parse", "HEAD").strip());
    }

    @Test
    void aLightweightTagIsCreatedAtTheRevisionAsAPlainRef() {
        assertEquals(
                List.of("git tag --no-sign -- v1 " + head.value()),
                repository
                        .tags()
                        .create(new Tag("v1"), new Revision.Commit(head), Option.none())
                        .get()
                        .map(ExecutedCommand::line));

        TagEntry listed = repository.tags().list().get().single();
        assertEquals(new Tag("v1"), listed.tag());
        assertEquals(head, listed.commit());
        assertEquals(Option.none(), listed.annotation());
        assertEquals("Initial commit", listed.subject());
    }

    @Test
    void anAnnotatedTagKeepsItsMessageAsTypedAMarkOfAnIssueIncluded() throws Exception {
        repository
                .tags()
                .create(new Tag("v2"), new Revision.Head(), Option.of("#12 Release\n\nWith notes"))
                .get();

        TagEntry listed = repository.tags().list().get().single();
        assertEquals(head, listed.commit());
        assertEquals("#12 Release", listed.subject());
        assertTrue(listed.annotated());
        assertEquals("#12 Release\n\nWith notes", listed.annotation().get().message());
        assertEquals("Test", listed.annotation().get().tagger());
        assertEquals(
                gitIn(repo, "rev-parse", "refs/tags/v2").strip(),
                listed.annotation().get().object().value());
    }

    @Test
    void theNewestTagIsListedFirst() throws Exception {
        gitIn(repo, "tag", "old");
        Files.writeString(repo.resolve("b.txt"), "b\n");
        gitIn(repo, "add", "b.txt");
        CliGitFixture.gitWithEnvironment(
                repo,
                "GIT_COMMITTER_DATE",
                "2099-01-01T00:00:00Z",
                "-c",
                "user.name=Test",
                "-c",
                "user.email=test@example.com",
                "-c",
                "commit.gpgsign=false",
                "commit",
                "-q",
                "-m",
                "Later");
        gitIn(repo, "tag", "new");

        assertEquals(List.of("new", "old"), repository.tags().list().get().map(TagEntry::name));
    }

    @Test
    void aTagWithoutATaggerTakesTheDateOfItsCommitAndTheOthersAreStillListed() throws Exception {
        // As old repositories have them, like v0.99 of git itself: a tag object without a tagger line, so no date.
        Path object = repo.resolve("tag-object");
        Files.writeString(object, "object " + head.value() + "\ntype commit\ntag old\n\nOld tag\n");
        String old = gitIn(repo, "hash-object", "-t", "tag", "--literally", "-w", object.toString())
                .strip();
        gitIn(repo, "update-ref", "refs/tags/old", old);
        gitIn(repo, "tag", "v1");
        Instant committed = Instant.ofEpochSecond(
                Long.parseLong(gitIn(repo, "log", "-1", "--format=%ct").strip()));

        List<TagEntry> tags = repository.tags().list().get();

        assertEquals(List.of("old", "v1"), tags.map(TagEntry::name).sorted());
        TagEntry tagless = tags.find(tag -> tag.name().equals("old")).get();
        assertEquals(committed, tagless.date());
        assertEquals("", tagless.annotation().get().tagger());
        assertEquals("Old tag", tagless.subject());
    }

    @Test
    void aTagCreatedTwiceIsRefusedAndAnInvalidOneToo() {
        Tag tag = new Tag("v1");
        repository.tags().create(tag, new Revision.Head(), Option.none()).get();

        assertTrue(repository
                .tags()
                .create(tag, new Revision.Head(), Option.none())
                .isLeft());
        assertTrue(repository
                .tags()
                .create(new Tag("a..b"), new Revision.Head(), Option.none())
                .isLeft());
    }

    @Test
    void deletingATagRemovesOnlyIt() throws Exception {
        gitIn(repo, "tag", "v1");
        gitIn(repo, "tag", "v2");

        assertEquals(
                List.of("git tag -d -- v1"),
                repository.tags().delete(new Tag("v1")).get().map(ExecutedCommand::line));
        assertEquals(List.of("v2"), repository.tags().list().get().map(TagEntry::name));
    }

    @Test
    void aTagIsPushedUnderItsFullNameAndDeletedThereWhileTheLocalOneStays() throws Exception {
        Path bare = Files.createTempDirectory("remote").resolve("remote.git");
        gitIn(repo, "init", "-q", "--bare", "-b", "main", bare.toString());
        gitIn(repo, "remote", "add", "origin", bare.toString());
        // A branch of the same name, which is not pushed in its place.
        gitIn(repo, "branch", "v1");
        gitIn(repo, "tag", "v1");
        RemoteName origin = new RemoteName("origin");

        assertEquals(
                List.of("git push origin refs/tags/v1"),
                repository.remotes().pushTag(origin, new Tag("v1")).get().map(ExecutedCommand::line));
        assertEquals(
                head.value() + "\trefs/tags/v1",
                gitIn(bare, "ls-remote", ".", "refs/*/v1").strip());

        assertEquals(
                List.of("git push origin --delete refs/tags/v1"),
                repository
                        .remotes()
                        .deleteRemoteTag(origin, new Tag("v1"))
                        .get()
                        .map(ExecutedCommand::line));
        assertEquals("", gitIn(bare, "ls-remote", ".", "refs/*/v1").strip());
        assertEquals(List.of("v1"), repository.tags().list().get().map(TagEntry::name));
    }

    @Test
    void deletingBothATagNeverPushedDeletesItHere() throws Exception {
        Path bare = Files.createTempDirectory("remote").resolve("remote.git");
        gitIn(repo, "init", "-q", "--bare", "-b", "main", bare.toString());
        gitIn(repo, "remote", "add", "origin", bare.toString());
        gitIn(repo, "tag", "v1");

        assertEquals(
                List.of("git push origin --delete refs/tags/v1", "git tag -d -- v1"),
                repository
                        .remotes()
                        .deleteTag(new Tag("v1"), new RemoteName("origin"), DeleteScope.BOTH)
                        .get()
                        .map(ExecutedCommand::line));
        assertEquals(List.of(), repository.tags().list().get().map(TagEntry::name));
    }

    @Test
    void aRemoteThatRefusesToDeleteATagItDoesNotHaveCountsAsDeletedOnlyWhenTheLocalOneGoesToo() {
        // What git says where the remote refuses; a local bare repository only warns.
        GitFailure missing = new GitFailure(
                new GitError.CommandFailed("error: unable to delete 'refs/tags/v1': remote ref does not exist", 1),
                StubGit.executed("git push origin --delete refs/tags/v1"));
        GitFailure rejected = new GitFailure(
                new GitError.CommandFailed("! [remote rejected] v1 (protected tag)", 1),
                StubGit.executed("git push origin --delete refs/tags/v1"));

        assertTrue(CliRemotes.deletedAnyway(missing, DeleteScope.BOTH));
        assertFalse(CliRemotes.deletedAnyway(missing, DeleteScope.REMOTE));
        assertFalse(CliRemotes.deletedAnyway(rejected, DeleteScope.BOTH));
    }

    @Test
    void deletingBothStopsBeforeTheLocalTagWhenTheRemoteRefusesForAnotherReason() throws Exception {
        gitIn(repo, "tag", "v1");

        assertTrue(repository
                .remotes()
                .deleteTag(new Tag("v1"), new RemoteName("nowhere"), DeleteScope.BOTH)
                .isLeft());
        assertEquals(List.of("v1"), repository.tags().list().get().map(TagEntry::name));
    }

    @Test
    void parseReadsLightweightAndAnnotatedTagsAndLeavesOutTagsOfOtherObjects() {
        String raw = record("v1", "commit", A, "", "", "100", "", "", "Commit subject", "")
                + record("v2", "tag", B, "commit", A, "200", "150", "Ann", "Tag subject", "Body\nline\n")
                + record("tree", "tree", B, "", "", "300", "", "", "", "")
                + record("nested", "tag", B, "tag", A, "400", "", "Ann", "Of a tag", "");

        assertEquals(
                Either.right(List.of(
                        new TagEntry(
                                new Tag("v1"), new Sha(A), Option.none(), Instant.ofEpochSecond(100), "Commit subject"),
                        new TagEntry(
                                new Tag("v2"),
                                new Sha(A),
                                Option.of(new TagEntry.Annotation(new Sha(B), "Ann", "Tag subject\n\nBody\nline")),
                                Instant.ofEpochSecond(200),
                                "Tag subject"))),
                CliTags.parse(raw));
    }

    @Test
    void parseOfNoTagsIsNone() {
        assertEquals(Either.right(List.empty()), CliTags.parse(""));
    }

    @Test
    void parseFailsOnARecordOfAnotherShape() {
        assertTrue(CliTags.parse("v1" + F + "commit\u001e\n").isLeft());
    }

    private static String record(String... fields) {
        return String.join(F, fields) + "\u001e\n";
    }
}
