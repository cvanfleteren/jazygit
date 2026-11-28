package net.vanfleteren.jazygit.core.git.files;

import static net.vanfleteren.jazygit.core.git.process.GitCommand.git;

import io.vavr.collection.List;
import io.vavr.collection.Seq;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.git.model.DiffOptions;
import net.vanfleteren.jazygit.core.git.model.DiffText;
import net.vanfleteren.jazygit.core.git.model.StashMode;
import net.vanfleteren.jazygit.core.git.process.GitCommand;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitError.*;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.git.process.GitOutput;
import net.vanfleteren.jazygit.core.git.process.GitProcess;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.process.Limited;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.RepoPath;
import net.vanfleteren.jazygit.core.repo.Sha;
import net.vanfleteren.jazygit.core.repo.Stash;

/**
 * The {@link Stashes} of a repository, through the {@code git stash} command line tool. A checkout that takes the
 * changes along stashes them through {@link #pushQuietly} and {@link #popQuietly}.
 */
public final class CliStashes implements Stashes {

    // What git says when the staged changes of a stash do not apply.
    private static final String WITHOUT_INDEX = "Try without --index";
    // What git prefixes the message of a stash with when it is given one.
    private static final Pattern BRANCH_PREFIX = Pattern.compile("^On [^:]+: ");
    // The branch a stash was made on, in the message git gives it with a message and without one.
    private static final Pattern STASHED_ON = Pattern.compile("^(?:WIP on|On) ([^:]+): ");
    // What git names in place of the branch when a stash is made on a detached HEAD.
    private static final String NO_BRANCH = "(no branch)";
    // The name of a stash of the unstaged changes only, when the user gives it none.
    private static final Option<String> UNSTAGED = Option.of("unstaged changes");
    // Commits the staged changes for a moment, while the unstaged ones are stashed: no hook runs and nothing asks
    // for a key to sign it.
    private static final GitCommand TEMPORARY_COMMIT = git(
            "-c",
            "core.hooksPath=/dev/null",
            "-c",
            "commit.gpgSign=false",
            "commit",
            "--no-verify",
            "--quiet",
            "--message",
            "jazygit: the staged changes, while stashing the unstaged ones");
    // Takes the temporary commit back, keeping what it committed staged.
    private static final GitCommand UNCOMMIT = git("reset", "--soft", "HEAD~1");

    private final Path worktree;

    public CliStashes(Path worktree) {
        this.worktree = worktree;
    }

    /**
     * The stashes, newest first, as {@code git stash list} lists them: it runs this {@code git log} of the reflog of
     * the stash itself, so running it directly takes one process instead of two. That the stashes are the reflog of
     * {@code refs/stash} is how git's documentation of {@code git stash} describes them, not a detail of how it is
     * built. Without a stash, there is no reflog, which {@code --ignore-missing} makes an empty list rather than an
     * error.
     */
    @Override
    public Either<GitError, List<Stash>> list() {
        return list(worktree);
    }

    private static Either<GitError, List<Stash>> list(Path worktree) {
        return GitProcess.read(
                worktree,
                GitCommand.reading(
                        "log",
                        "--walk-reflogs",
                        "--first-parent",
                        "--ignore-missing",
                        "--format=%gd" + GitOutput.PRETTY_FIELD_SEPARATOR + "%H" + GitOutput.PRETTY_FIELD_SEPARATOR
                                + "%gs" + GitOutput.PRETTY_FIELD_SEPARATOR + "%at",
                        "refs/stash",
                        "--"),
                CliStashes::parse);
    }

    static Either<UnexpectedOutput, List<Stash>> parse(String raw) {
        return Either.sequenceRight(GitOutput.nonBlankLines(raw).map(CliStashes::stash))
                .map(Seq::toList);
    }

    private static Either<UnexpectedOutput, Stash> stash(String line) {
        return GitOutput.fields(line, 4)
                .flatMap(fields -> GitOutput.sha(fields.get(1))
                        .flatMap(sha -> GitOutput.epochSeconds(fields.get(3))
                                .map(time -> new Stash(
                                        fields.get(0),
                                        sha,
                                        BRANCH_PREFIX.matcher(fields.get(2)).replaceFirst(""),
                                        branch(fields.get(2)),
                                        time))));
    }

    private static Option<BranchName> branch(String message) {
        Matcher matcher = STASHED_ON.matcher(message);
        return matcher.find()
                ? Option.of(matcher.group(1))
                        .filter(branch -> !branch.equals(NO_BRANCH))
                        .map(BranchName::new)
                : Option.none();
    }

    /**
     * What {@code stash} stashed, as {@code git stash show} shows it: the changed files with their change counts, a
     * summary line, a blank line and the diff, read with {@code options}. Its untracked files are in it, whatever
     * the user's {@code stash.show*} settings say. Long output is cut off.
     */
    @Override
    public Either<GitError, DiffText> changes(Sha stash, DiffOptions options) {
        return CliDiffs.diff(
                worktree,
                GitCommand.reading(List.of(
                                "stash",
                                "show",
                                "--include-untracked",
                                "--stat=1000",
                                "--patch",
                                "--no-color",
                                "--no-ext-diff")
                        .appendAll(CliDiffs.STASH_SHOW_PREFIXES)
                        .appendAll(CliDiffs.flags(options))
                        .append(stash.value())));
    }

    /**
     * The files {@code stash} changed, its untracked files included, with renames found.
     */
    @Override
    public Either<GitError, List<CommitFile>> files(Sha stash) {
        return GitProcess.read(
                worktree,
                GitCommand.reading("stash", "show", "--include-untracked", "--name-status", "-z", "-M", stash.value()),
                CliDiffs::parseFiles);
    }

    /**
     * What {@code stash} changed in {@code files}, read with {@code options}, as {@link #changes} shows it. Long
     * output is cut off. {@code git stash show} takes no paths, so the stashed changes are diffed against the commit
     * they were stashed on, and the untracked files, which a stash keeps in a third parent of its own, by showing
     * that parent. Without files, nothing is read: git would show every file.
     */
    @Override
    public Either<GitError, DiffText> fileChanges(Sha stash, List<CommitFile> files, DiffOptions options) {
        if (files.isEmpty()) {
            return Either.right(DiffText.of(""));
        }
        List<String> flags = List.of("--patch", "--no-color", "--no-ext-diff", "-M")
                .appendAll(CliDiffs.PREFIXES)
                .appendAll(CliDiffs.flags(options));
        List<String> paths =
                files.flatMap(CommitFile::paths).map(RepoPath::value).prepend("--");
        String untracked = stash.value() + "^3";
        return GitProcess.read(
                        worktree,
                        GitCommand.reading(List.of("diff")
                                        .appendAll(flags)
                                        .append(stash.value() + "^1")
                                        .append(stash.value())
                                        .appendAll(paths))
                                .withLiteralPaths(),
                        CliDiffs.LIMIT)
                .flatMap(tracked -> tracked.cut()
                        ? Either.right(tracked)
                        : GitProcess.ask(worktree, GitCommand.reading("rev-parse", "--quiet", "--verify", untracked))
                                .mapLeft(GitFailure::error)
                                .flatMap(parent -> parent.isEmpty()
                                        ? Either.right(new Limited("", false))
                                        : GitProcess.read(
                                                worktree,
                                                GitCommand.reading(List.of("show", "--format=")
                                                                .appendAll(flags)
                                                                .append(untracked)
                                                                .appendAll(paths))
                                                        .withLiteralPaths(),
                                                CliDiffs.LIMIT))
                                .map(added -> joined(tracked, added)))
                .map(CliDiffs::diff);
    }

    /**
     * {@code first}, which was not cut off, and then {@code second}, cut off again as one diff (ADR 79).
     */
    private static Limited joined(Limited first, Limited second) {
        Limited both = CliDiffs.LIMIT.cut(first.text() + second.text());
        return new Limited(both.text(), both.cut() || second.cut());
    }

    /**
     * Runs {@code git stash pop --index <ref>} for {@code stash}, under the name it has now, or
     * {@code git stash pop <ref>} as {@link #keepingStaged} does. Git refuses e.g. when local changes would be
     * overwritten, or when the stash conflicts, which keeps it.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> pop(Stash stash) {
        return onStash(stash, ref -> keepingStaged(worktree, "pop", ref));
    }

    /**
     * Runs {@code git stash drop <ref>} for {@code stash}, under the name it has now.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> drop(Stash stash) {
        return onStash(stash, ref -> GitProcess.log(worktree, git("stash", "drop", ref)));
    }

    /**
     * Runs {@code run} on the name {@code stash} has now: a stash added or removed since it was listed renamed it,
     * and its old name is another stash now. A stash that is gone is a {@link StashGone}.
     */
    private Either<GitFailure, List<ExecutedCommand>> onStash(
            Stash stash, Function<String, Either<GitFailure, List<ExecutedCommand>>> run) {
        return list().mapLeft(error -> new GitFailure(error, List.empty()))
                .flatMap(stashes -> stashes.find(listed -> listed.sha().equals(stash.sha()))
                        .map(current -> run.apply(current.ref()))
                        .getOrElse(() -> Either.left(new GitFailure(new StashGone(stash.message()), List.empty()))));
    }

    /**
     * Stashes what {@code mode} picks, under the name {@code message}. Without a message, git names the stash after
     * the branch and its commit, e.g. {@code WIP on main: abc1234 Add widget}.
     * <ul>
     *   <li>{@link StashMode#ALL} runs {@code git stash push --include-untracked --message <message>};
     *   <li>{@link StashMode#KEEP_STAGED} runs {@code git stash push --keep-index --message <message>};
     *   <li>{@link StashMode#STAGED_ONLY} runs {@code git stash push --staged --message <message>}; see
     *       {@link #pushStaged};
     *   <li>{@link StashMode#UNSTAGED_ONLY} has no git option of its own; see {@link #pushUnstaged}.
     * </ul>
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> push(StashMode mode, Option<String> message) {
        return switch (mode) {
            case ALL -> GitProcess.log(worktree, pushing(List.of("--include-untracked"), message));
            case KEEP_STAGED -> GitProcess.log(worktree, pushing(List.of("--keep-index"), message));
            case STAGED_ONLY -> pushStaged(message);
            case UNSTAGED_ONLY -> pushUnstaged(message);
        };
    }

    /**
     * Runs {@code git stash push --staged --message <message>}. Git stores the stash before it takes the staged
     * changes out of the working tree, and fails when it cannot, as for staged and unstaged edits on neighbouring
     * lines, or a file edited after adding it: then the stash it stored is dropped again, and the files stay as
     * they were.
     */
    private Either<GitFailure, List<ExecutedCommand>> pushStaged(Option<String> message) {
        return count(worktree)
                .flatMap(before -> GitProcess.log(worktree, pushing(List.of("--staged"), message))
                        .fold(failure -> Either.left(failure.followedBy(dropNewer(before))), Either::right));
    }

    /**
     * Drops the newest stash when there are more than {@code before}: the one a failed push stored.
     */
    private Either<GitFailure, List<ExecutedCommand>> dropNewer(int before) {
        return list().mapLeft(error -> new GitFailure(error, List.empty()))
                .flatMap(stashes -> stashes.size() > before ? drop(stashes.head()) : GitFailure.nothing());
    }

    /**
     * Stashes the unstaged changes to tracked files only. With nothing staged, or before the first commit, that is
     * {@code git stash push}. Otherwise the staged changes are committed for a moment, without hooks or signing, the
     * rest is stashed with {@code git stash push}, and {@code git reset --soft HEAD~1} takes the commit back, leaving
     * the staged changes staged. Git's own {@code --staged} cannot set them aside instead: it fails for staged and
     * unstaged edits on neighbouring lines. When stashing the rest fails, the commit is taken back all the same.
     * Without a message, the stash is named for what it holds, as git would name it after the temporary commit.
     */
    private Either<GitFailure, List<ExecutedCommand>> pushUnstaged(Option<String> message) {
        GitCommand rest = pushing(List.empty(), message.orElse(UNSTAGED));
        return nothingStaged(worktree)
                .flatMap(clean -> clean ? Either.right(false) : born(worktree))
                .flatMap(commit -> commit
                        ? GitProcess.log(worktree, TEMPORARY_COMMIT)
                                .flatMap(committed -> stashingTheRest(rest)
                                        .map(committed::appendAll)
                                        .mapLeft(failure -> failure.after(committed)))
                        : GitProcess.log(worktree, pushing(List.empty(), message)));
    }

    /**
     * Runs {@code rest}, the push of the unstaged changes, and then takes the temporary commit back, also when
     * {@code rest} fails.
     */
    private Either<GitFailure, List<ExecutedCommand>> stashingTheRest(GitCommand rest) {
        return GitProcess.log(worktree, rest)
                .fold(
                        failure -> Either.left(failure.followedBy(GitProcess.log(worktree, UNCOMMIT))),
                        pushed -> GitProcess.log(worktree, UNCOMMIT)
                                .map(pushed::appendAll)
                                .mapLeft(failure -> failure.after(pushed)));
    }

    /**
     * Whether {@code HEAD} names a commit: not before the first commit. Only asked, so not logged.
     */
    private static Either<GitFailure, Boolean> born(Path worktree) {
        return GitProcess.ask(worktree, git("rev-parse", "--quiet", "--verify", "HEAD"))
                .map(Option::isDefined);
    }

    /**
     * {@code git stash push <options> --message <message>}.
     */
    private static GitCommand pushing(List<String> options, Option<String> message) {
        return git(List.of("stash", "push")
                .appendAll(options)
                .appendAll(message.toList().flatMap(text -> List.of("--message", text))));
    }

    /**
     * Runs {@code git stash apply --index <ref>} for {@code stash}, under the name it has now, or
     * {@code git stash apply <ref>} as {@link #keepingStaged} does. The stash is kept, also when it conflicts.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> apply(Stash stash) {
        return onStash(stash, ref -> keepingStaged(worktree, "apply", ref));
    }

    /**
     * Runs {@code git stash push --quiet}: stashes the changes to tracked files, to take them elsewhere.
     */
    public static Either<GitFailure, Stashed> pushQuietly(Path worktree) {
        // Git succeeds without stashing when there is nothing to stash; then there is nothing to pop
        // either, and popping would apply an older, unrelated stash. Only the push is logged.
        return count(worktree)
                .flatMap(before -> GitProcess.log(worktree, git("stash", "push", "--quiet"))
                        .flatMap(pushed -> count(worktree).map(after -> new Stashed(after > before, pushed))));
    }

    /**
     * Runs {@code git stash pop --index --quiet}: brings back what {@link #pushQuietly} stashed, as
     * {@link #keepingStaged} does.
     */
    public static Either<GitFailure, List<ExecutedCommand>> popQuietly(Path worktree) {
        return keepingStaged(worktree, "pop", "--quiet");
    }

    /**
     * Runs {@code git stash <verb> --index <arg>}, {@code pop} or {@code apply}: brings back a stash with its staged
     * changes staged again. When the staged changes do not apply where they are brought back, git changes nothing,
     * and they are brought back unstaged instead, with {@code git stash <verb> <arg>}. With something staged
     * already, git refuses {@code --index} and unstages it, where a {@code <verb>} without it keeps it staged: then
     * the stash is brought back unstaged straight away.
     */
    private static Either<GitFailure, List<ExecutedCommand>> keepingStaged(Path worktree, String verb, String arg) {
        return nothingStaged(worktree)
                .flatMap(clean ->
                        clean ? withIndex(worktree, verb, arg) : GitProcess.log(worktree, git("stash", verb, arg)));
    }

    private static Either<GitFailure, List<ExecutedCommand>> withIndex(Path worktree, String verb, String arg) {
        return GitProcess.log(worktree, git("stash", verb, "--index", arg))
                .fold(
                        failure -> failure.error() instanceof CommandFailed failed && failed.says(WITHOUT_INDEX)
                                ? GitProcess.log(worktree, git("stash", verb, arg))
                                        .map(failure.commands()::appendAll)
                                        .mapLeft(again -> again.after(failure.commands()))
                                : Either.left(failure),
                        Either::right);
    }

    /**
     * Whether the index is the same as {@code HEAD}: nothing is staged. Only asked, so not logged.
     */
    private static Either<GitFailure, Boolean> nothingStaged(Path worktree) {
        return GitProcess.ask(worktree, git("diff", "--cached", "--quiet", "--no-ext-diff"))
                .map(Option::isDefined);
    }

    /**
     * How many stashes there are. Only asked, so not logged.
     */
    private static Either<GitFailure, Integer> count(Path worktree) {
        return list(worktree).map(List::size).mapLeft(error -> new GitFailure(error, List.empty()));
    }

    /**
     * Whether {@code git stash push} stashed anything, and the commands that found out.
     */
    public record Stashed(boolean any, List<ExecutedCommand> commands) {}
}
