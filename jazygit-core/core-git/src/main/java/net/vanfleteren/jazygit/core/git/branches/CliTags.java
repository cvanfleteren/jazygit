package net.vanfleteren.jazygit.core.git.branches;

import static net.vanfleteren.jazygit.core.git.process.GitCommand.git;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.nio.file.Path;
import net.vanfleteren.jazygit.core.git.process.GitArgs;
import net.vanfleteren.jazygit.core.git.process.GitCommand;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitError.UnexpectedOutput;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.git.process.GitOutput;
import net.vanfleteren.jazygit.core.git.process.GitProcess;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.core.repo.TagEntry;

/**
 * The {@link Tags} of a repository, through the {@code git tag} and {@code git for-each-ref} command line tools.
 */
public final class CliTags implements Tags {

    // What ends a tag in the output of the listing: its message can span lines, so a newline does not. git writes a
    // newline after it.
    private static final String RECORD_SEPARATOR = "\u001e";
    private static final String COMMIT = "commit";
    private static final String TAG = "tag";
    // The fields of a tag: its name, the type and id of the object it points at, and of the one that object points
    // at in turn when it is a tag object, when it was made, and when that commit was, for a tag object without a
    // tagger, which has no date of its own; by whom, then the subject and the body of its message, free text, last.
    private static final List<String> FIELDS = List.of(
            "%(refname:strip=2)",
            "%(objecttype)",
            "%(objectname)",
            "%(*objecttype)",
            "%(*objectname)",
            "%(creatordate:unix)",
            "%(*committerdate:unix)",
            "%(taggername)",
            "%(contents:subject)",
            "%(contents:body)");
    private static final String FORMAT = "--format=" + FIELDS.mkString(GitOutput.REF_FIELD_SEPARATOR) + "%1e";

    private final Path worktree;

    public CliTags(Path worktree) {
        this.worktree = worktree;
    }

    /**
     * Runs {@code git for-each-ref --sort=-creatordate refs/tags}: the creator date is the tagger's for an annotated
     * tag, its commit's committer's for a lightweight one.
     */
    @Override
    public Either<GitError, List<TagEntry>> list() {
        return GitProcess.read(
                worktree, GitCommand.reading("for-each-ref", "--sort=-creatordate", FORMAT, Tag.TAGS), CliTags::parse);
    }

    /**
     * The tags in the output of {@link #list}, one a record, in the order git gives them; those of anything but a
     * commit are left out.
     */
    static Either<UnexpectedOutput, List<TagEntry>> parse(String raw) {
        List<String> records = List.of(raw.split(RECORD_SEPARATOR))
                .map(record -> record.startsWith("\n") ? record.substring(1) : record)
                .filter(record -> !record.isBlank());
        return Either.sequenceRight(records.map(CliTags::entry))
                .map(entries -> entries.flatMap(entry -> entry).toList());
    }

    /**
     * The tag a record describes; none for one of anything but a commit.
     */
    private static Either<UnexpectedOutput, Option<TagEntry>> entry(String record) {
        return GitOutput.fields(record, FIELDS.size()).flatMap(fields -> {
            String type = fields.get(1);
            boolean annotated = type.equals(TAG);
            if (annotated ? !fields.get(3).equals(COMMIT) : !type.equals(COMMIT)) {
                return Either.right(Option.none());
            }
            Tag tag = new Tag(fields.get(0));
            String subject = fields.get(8);
            String body = fields.get(9).strip();
            // A tag object without a tagger, as old repositories have, has no date: it takes its commit's.
            String date = fields.get(5).isBlank() ? fields.get(6) : fields.get(5);
            return GitOutput.sha(fields.get(2))
                    .flatMap(object -> GitOutput.sha(annotated ? fields.get(4) : fields.get(2))
                            .flatMap(commit -> GitOutput.epochSeconds(date)
                                    .map(made -> Option.of(new TagEntry(
                                            tag,
                                            commit,
                                            Option.when(
                                                    annotated,
                                                    () -> new TagEntry.Annotation(
                                                            object,
                                                            fields.get(7),
                                                            body.isEmpty() ? subject : subject + "\n\n" + body)),
                                            made,
                                            subject)))));
        });
    }

    /**
     * Runs {@code git tag -a -m <message> --cleanup=whitespace -- <tag> <at>} for an annotated tag, or
     * {@code git tag --no-sign -- <tag> <at>} for a lightweight one. The message is kept as it was typed but for the
     * whitespace around it: a line starting with {@code #}, as {@code #12}, is not a comment. A lightweight tag is
     * not signed even when {@code tag.gpgSign} says to sign tags, which would make it an annotated one.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> create(Tag tag, Revision at, Option<String> message) {
        List<String> kind = message.map(text -> List.of("-a", "-m", text, "--cleanup=whitespace"))
                .getOrElse(List.of("--no-sign"));
        return GitProcess.log(
                worktree,
                git(List.of("tag")
                        .appendAll(kind)
                        .appendAll(List.of("--", GitArgs.tagName(tag), GitArgs.revision(at)))));
    }

    /**
     * Runs {@code git tag -d -- <tag>}.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> delete(Tag tag) {
        return deleteLocal(worktree, tag);
    }

    /**
     * Runs {@code git tag -d -- <tag>} in {@code worktree}.
     */
    static Either<GitFailure, List<ExecutedCommand>> deleteLocal(Path worktree, Tag tag) {
        return GitProcess.log(worktree, git("tag", "-d", "--", GitArgs.tagName(tag)));
    }
}
