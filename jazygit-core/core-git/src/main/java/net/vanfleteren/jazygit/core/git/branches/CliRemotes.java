package net.vanfleteren.jazygit.core.git.branches;

import static net.vanfleteren.jazygit.core.git.process.GitCommand.git;

import io.vavr.Tuple;
import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;
import net.vanfleteren.jazygit.core.git.history.CliRebase;
import net.vanfleteren.jazygit.core.git.history.Unfinished;
import net.vanfleteren.jazygit.core.git.model.CommitFile;
import net.vanfleteren.jazygit.core.git.model.DeleteScope;
import net.vanfleteren.jazygit.core.git.model.PullMode;
import net.vanfleteren.jazygit.core.git.model.PushDefault;
import net.vanfleteren.jazygit.core.git.model.PushMode;
import net.vanfleteren.jazygit.core.git.process.GitArgs;
import net.vanfleteren.jazygit.core.git.process.GitCommand;
import net.vanfleteren.jazygit.core.git.process.GitError;
import net.vanfleteren.jazygit.core.git.process.GitError.PushRefused;
import net.vanfleteren.jazygit.core.git.process.GitFailure;
import net.vanfleteren.jazygit.core.git.process.GitOutput;
import net.vanfleteren.jazygit.core.git.process.GitProcess;
import net.vanfleteren.jazygit.core.process.ExecutedCommand;
import net.vanfleteren.jazygit.core.process.SshAsking;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.PullRequestCommits;
import net.vanfleteren.jazygit.core.repo.RemoteBranch;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;
import net.vanfleteren.jazygit.core.repo.Tag;

/**
 * The {@link Remotes} of a repository: talks to the remotes through the {@code git} command line tool, with the
 * user's own configuration and the credentials it was given. Git itself asks nothing; ssh may ask the user through
 * jazygit for what the user starts, as {@link SshAsking} lets it, but never for a fetch, which runs in the background
 * (ADR 150). The files of a pull request are fetched through {@link CliPullRequest}, which runs git through {@link #run} and
 * reads the URLs of the remotes through {@link #remoteUrls(Path)}.
 */
public final class CliRemotes implements Remotes {

    /**
     * The remote git names for this repository itself, as for a branch created with {@code --track} from a local one.
     */
    static final RemoteName THIS_REPOSITORY = new RemoteName(".");

    // A first fetch of a big repository takes a while; a fetch that is still running is not started again.
    // Talking to a remote takes a while for a big repository, or over a slow connection.
    private static final Duration TIMEOUT = Duration.ofMinutes(2);
    private static final String REMOTE_KEY = "remote.";
    private static final String SKIP_FETCH_ALL_KEY = ".skipfetchall";
    private static final String URL_KEY = ".url";
    private static final String PRUNE_KEY = ".prune";
    private static final String FETCH_PRUNE = "fetch.prune";
    private static final String PUSH_DEFAULT = "push.default";
    // What git says when a ref to delete on a remote is not there. It is matched in English, so git is run with the
    // C locale.
    private static final String REMOTE_REF_MISSING = "remote ref does not exist";
    private static final String PULL_REBASE = "pull.rebase";
    private static final String PULL_FF = "pull.ff";
    private static final String SIMPLE = "simple";

    private final Path worktree;
    // Asked each time git talks to a remote: the environment variables that tell the credential helper which account
    // to use.
    private final Supplier<Map<String, String>> credentials;
    // How ssh may ask the user, for what the user starts.
    private final SshAsking ssh;

    /**
     * The remotes of the repository at {@code worktree}, with ssh in batch mode for everything.
     */
    public CliRemotes(Path worktree, Supplier<Map<String, String>> credentials) {
        this(worktree, credentials, BatchSsh.INSTANCE);
    }

    /**
     * The remotes of the repository at {@code worktree}, where ssh may ask the user as {@code ssh} lets it for what the
     * user starts: a pull, a push, a fast-forward, deleting or renaming a branch on its remote, and fetching chosen
     * branches. A fetch and the files of a pull request run in the background, with ssh in batch mode.
     */
    public CliRemotes(Path worktree, Supplier<Map<String, String>> credentials, SshAsking ssh) {
        this.worktree = worktree;
        this.credentials = credentials;
        this.ssh = ssh;
    }

    /**
     * The remotes {@code git fetch --all} would fetch: all of them but those with {@code skipFetchAll} set.
     */
    @Override
    public Either<GitError, List<RemoteName>> list() {
        return GitProcess.read(worktree, GitCommand.reading("remote"), raw -> Either.right(names(raw)))
                .flatMap(remotes -> skippedByFetchAll().map(remotes::removeAll).mapLeft(GitFailure::error))
                .map(remotes -> remotes.flatMap(RemoteName::parse));
    }

    private static List<String> names(String raw) {
        return GitOutput.nonBlankLines(raw).map(String::strip);
    }

    /**
     * The remotes with {@code remote.<name>.skipFetchAll} set to true.
     */
    private Either<GitFailure, List<String>> skippedByFetchAll() {
        // git config --get-regexp exits with 1, saying nothing, when no key matches.
        return GitProcess.ask(
                        worktree,
                        GitCommand.reading("config", "--bool", "--get-regexp", "^remote\\..*\\.skipfetchall$"))
                .map(answer -> answer.map(output -> skipped(output.stdout())).getOrElse(List.empty()));
    }

    /**
     * Parses {@code remote.<name>.skipfetchall <true|false>} lines into the names set to true.
     */
    static List<String> skipped(String raw) {
        return GitOutput.nonBlankLines(raw)
                .flatMap(line -> GitOutput.fields(line, " ", 2).toOption())
                .filter(fields -> fields.last().strip().equals("true"))
                .flatMap(fields -> GitOutput.after(fields.head(), REMOTE_KEY))
                .filter(rest -> rest.endsWith(SKIP_FETCH_ALL_KEY))
                .map(rest -> rest.substring(0, rest.length() - SKIP_FETCH_ALL_KEY.length()))
                .filter(name -> !name.isEmpty());
    }

    @Override
    public Either<GitError, Map<RemoteName, RemoteUrl>> urls() {
        return remoteUrls(worktree);
    }

    @Override
    public Either<GitError, Map<RemoteName, String>> setting(String key) {
        return setting(worktree, key);
    }

    /**
     * The value of {@code remote.<name>.<key>} of each remote that has it, by its name. git names the keys in lower
     * case as it prints them, so {@code key} is matched in lower case too. Only looked up, so not logged.
     */
    static Either<GitError, Map<RemoteName, String>> setting(Path worktree, String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        // git config --get-regexp exits with 1, saying nothing, when no key matches.
        String pattern = "^remote\\..*\\." + lower.replace(".", "\\.") + "$";
        return GitProcess.ask(worktree, GitCommand.reading("config", "--get-regexp", pattern))
                .map(answer -> answer.map(output -> parseSetting(output.stdout(), lower))
                        .getOrElse(HashMap.empty()))
                .mapLeft(GitFailure::error);
    }

    /**
     * Runs {@code git remote add -- <name> <url>}, then fetches it as {@link #fetchNow} does: the {@code --} keeps a
     * URL that starts with {@code -} from being taken for an option (ADR 40).
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> add(RemoteName name, RemoteUrl url) {
        return GitProcess.log(worktree, git("remote", "add", "--", GitArgs.remote(name), url.value()))
                .flatMap(added -> fetchNow(name).map(added::appendAll).mapLeft(failure -> failure.after(added)));
    }

    /**
     * Runs {@code git remote rename -- <from> <to>}.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> rename(RemoteName from, RemoteName to) {
        return GitProcess.log(worktree, git("remote", "rename", "--", GitArgs.remote(from), GitArgs.remote(to)));
    }

    /**
     * Runs {@code git remote set-url -- <name> <url>}.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> setUrl(RemoteName name, RemoteUrl url) {
        return GitProcess.log(worktree, git("remote", "set-url", "--", GitArgs.remote(name), url.value()));
    }

    /**
     * Runs {@code git remote remove -- <name>}.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> remove(RemoteName name) {
        return GitProcess.log(worktree, git("remote", "remove", "--", GitArgs.remote(name)));
    }

    /**
     * Runs {@code git branch -r -d -- <remote>/<branch>…} once, for every ref under {@code refs/remotes/<name>/} as
     * {@code git for-each-ref} lists them, as {@code git remote remove} would: a {@code HEAD} that points at one of
     * them goes itself, not the branch it points at. The names are the refs without {@code refs/remotes/}, as
     * {@code refname:short} would shorten that {@code HEAD} to the bare remote name. Nothing runs when none is left.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> removeLeftovers(RemoteName name) {
        String prefix = "refs/remotes/";
        GitCommand list =
                GitCommand.reading("for-each-ref", "--format=%(refname)", prefix + GitArgs.remote(name) + "/");
        return GitProcess.read(
                        worktree,
                        list,
                        raw -> Either.right(GitOutput.nonBlankLines(raw)
                                .map(ref -> ref.strip().substring(prefix.length()))))
                .mapLeft(error -> new GitFailure(error, List.empty()))
                .flatMap(branches -> branches.isEmpty()
                        ? GitFailure.nothing()
                        : GitProcess.log(
                                worktree,
                                git(List.of("branch", "-r", "-d", "--").appendAll(branches))));
    }

    /**
     * The URL of each remote, by its name. Only looked up, so not logged.
     */
    static Either<GitError, Map<RemoteName, RemoteUrl>> remoteUrls(Path worktree) {
        return setting(worktree, URL_KEY.substring(1)).map(urls -> urls.mapValues(RemoteUrl::new));
    }

    /**
     * Parses {@code remote.<name>.url <url>} lines into the URL of each remote; the first, for a remote with
     * several.
     */
    static Map<RemoteName, RemoteUrl> parseUrls(String raw) {
        return parseSetting(raw, URL_KEY.substring(1)).mapValues(RemoteUrl::new);
    }

    /**
     * Parses {@code remote.<name>.<key> <value>} lines into the value of each remote; the first, for a remote with
     * several.
     */
    static Map<RemoteName, String> parseSetting(String raw, String key) {
        String suffix = "." + key;
        return GitOutput.nonBlankLines(raw)
                .flatMap(line -> GitOutput.fields(line, " ", 2).toOption())
                .flatMap(fields -> GitOutput.after(fields.head(), REMOTE_KEY)
                        .filter(rest -> rest.endsWith(suffix))
                        .map(rest -> rest.substring(0, rest.length() - suffix.length()))
                        .filter(name -> !name.isEmpty())
                        .map(name ->
                                Tuple.of(new RemoteName(name), fields.last().strip())))
                .reverse()
                .toMap(url -> url);
    }

    /**
     * Pushes {@code name}, which tracks {@code upstream}, where {@code push.default} says: to {@code upstream}'s
     * remote, on the branch {@link #target} names.
     *
     * @return the command lines that were run, or why git failed; {@link PushRefused} when {@code push.default}
     *     pushes the branch nowhere, or has a value git does not know, before anything is pushed
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> push(BranchName name, RemoteBranch upstream, PushMode mode) {
        return CliConfig.effective(worktree, PUSH_DEFAULT)
                .mapLeft(error -> new GitFailure(error, List.empty()))
                .map(setting -> setting.getOrElse(SIMPLE))
                .flatMap(setting -> PushDefault.parse(setting)
                        .flatMap(pushDefault -> target(pushDefault, name, upstream))
                        .toEither(() -> new GitFailure(new PushRefused(setting, upstream), List.empty())))
                .flatMap(target -> talking(git(List.of("push")
                        .appendAll(
                                mode == PushMode.FORCE_WITH_LEASE
                                        ? List.of("--force-with-lease", "--force-if-includes")
                                        : List.empty())
                        .append(GitArgs.remote(target.remote()))
                        .append(refspec(name, target)))));
    }

    /**
     * Where {@code push.default} pushes {@code name}, which tracks {@code upstream}, as {@code git push} would push
     * it when checked out: on {@code upstream}'s remote, to the branch of the same name, or to {@code upstream} for
     * {@code upstream}; none for {@code nothing}, and for {@code simple} when {@code upstream} has another name.
     * {@code matching}, which pushes every branch of the same name, pushes this one to its name.
     */
    static Option<RemoteBranch> target(PushDefault pushDefault, BranchName name, RemoteBranch upstream) {
        RemoteBranch sameName = new RemoteBranch(upstream.remote(), name);
        return switch (pushDefault) {
            case CURRENT, MATCHING -> Option.of(sameName);
            case UPSTREAM -> Option.of(upstream);
            case NOTHING -> Option.none();
            case SIMPLE -> Option.when(upstream.branch().equals(name), sameName);
        };
    }

    /**
     * Runs {@code git push --set-upstream <remote> refs/heads/<name>:refs/heads/<branch>}: pushes {@code name} to
     * {@code upstream}, which it then tracks. Git only sets the upstream when the push succeeds.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> pushSettingUpstream(BranchName name, RemoteBranch upstream) {
        return talking(git("push", "--set-upstream", GitArgs.remote(upstream.remote()), refspec(name, upstream)));
    }

    /**
     * Runs {@code git push --force-with-lease --force-if-includes --atomic --set-upstream <remote>
     * refs/heads/<local>:refs/heads/<branch>…}: GitHub takes all of them or none, and refuses one that is no longer
     * where it was last fetched, or that was fetched where the local branch never was, as when a fetch in the
     * background brought in what an agent pushed.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> pushAll(RemoteName remote, List<Push> branches) {
        return talking(git(List.of(
                        "push",
                        "--force-with-lease",
                        "--force-if-includes",
                        "--atomic",
                        "--set-upstream",
                        GitArgs.remote(remote))
                .appendAll(
                        branches.map(pushed -> refspec(pushed.local(), new RemoteBranch(remote, pushed.target()))))));
    }

    /**
     * What to push {@code name} as: {@code refs/heads/<name>:refs/heads/<branch>}, in full, so that a tag of the same
     * name is not pushed instead (ADR 40).
     */
    private static String refspec(BranchName name, RemoteBranch target) {
        return GitArgs.refspec(new BranchRef.Local(name), new BranchRef.Local(target.branch()));
    }

    /**
     * Runs {@code git pull --no-edit}: pulls the checked out branch from its upstream, merging or rebasing as
     * git's {@code pull.rebase} and {@code pull.ff} say, or as {@code mode} says when it is not
     * {@link PullMode#CONFIGURED} ({@code --rebase}, {@code --no-rebase}). A merge commit gets git's own message
     * instead of an editor, and with {@code pull.rebase=interactive} the todo list is taken as it is. A pull that
     * stops on conflicts is left so, for the user to resolve them; a rebase that stops otherwise is aborted again.
     * One that git refuses to start, as the repository is in the middle of something else, leaves that alone.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> pull(PullMode mode) {
        return asking(remote -> Unfinished.runOrUndo(
                worktree,
                remote.apply(git(pullArguments(mode)).withEnvironment(HashMap.of("GIT_SEQUENCE_EDITOR", ":"))),
                left -> Option.when(left.rebasing(), CliRebase.ABORT)));
    }

    static List<String> pullArguments(PullMode mode) {
        return switch (mode) {
            case CONFIGURED -> List.of("pull", "--no-edit");
            case REBASE -> List.of("pull", "--rebase");
            case MERGE -> List.of("pull", "--no-rebase", "--no-edit");
        };
    }

    /**
     * Whether {@code branch.<branch>.rebase}, which {@code branch.autoSetupRebase} sets, {@code pull.rebase} or
     * {@code pull.ff} is set.
     */
    @Override
    public Either<GitError, Boolean> pullConfigured(BranchName branch) {
        return List.of("branch." + GitArgs.name(branch) + ".rebase", PULL_REBASE, PULL_FF)
                .foldLeft(
                        Either.<GitError, Boolean>right(false),
                        (found, key) -> found.flatMap(set -> set
                                ? Either.right(true)
                                : CliConfig.effective(worktree, key).map(Option::isDefined)));
    }

    @Override
    public Either<GitFailure, List<ExecutedCommand>> savePullMode(PullMode mode) {
        return switch (mode) {
            case CONFIGURED -> GitFailure.nothing();
            case REBASE -> CliConfig.writeLocal(worktree, PULL_REBASE, Option.of("true"));
            case MERGE -> CliConfig.writeLocal(worktree, PULL_REBASE, Option.of("false"));
        };
    }

    @Override
    public Either<GitFailure, Boolean> fetch(RemoteName remote) {
        return fetch(worktree, remote, Option.of(System.getenv("GIT_SSH_COMMAND")), credentials.get());
    }

    /**
     * Runs {@code git fetch --porcelain --prune --no-write-fetch-head <remote>}, or {@code --no-prune} when
     * {@link #prunes} says the user turned pruning off, and tells whether it changed a remote-tracking branch:
     * {@code --porcelain} prints a line for each ref it updated, created or pruned, and nothing when it changed none,
     * so that the branches need not be read again (ADR 58). Pruning, the remote-tracking branches of branches deleted
     * on the remote go, so git marks the local branches that followed them as gone; with {@code --no-prune} they stay,
     * and a local branch still tracks its deleted remote branch, never gone. It leaves {@code FETCH_HEAD} alone, which
     * nothing reads after it, but a pull does after its own fetch. Git's own prompts are already off; ssh would still
     * ask for a passphrase or about an unknown host on the terminal, so it runs in batch mode.
     *
     * @param environment the value of the environment variable {@code GIT_SSH_COMMAND}, if it is set
     * @param credentials environment variables that tell the credential helper which account to use
     */
    static Either<GitFailure, Boolean> fetch(
            Path worktree, RemoteName remote, Option<String> environment, Map<String, String> credentials) {
        // Not --quiet, which keeps --porcelain from printing too; --porcelain prints no progress either.
        return prunes(worktree, remote)
                .mapLeft(error -> new GitFailure(error, List.empty()))
                .flatMap(prune -> toRemote(worktree, git(fetchArguments(remote, prune)), environment, credentials))
                .flatMap(fetch -> GitProcess.run(worktree, fetch))
                .mapLeft(CliRemotes::refusedKey)
                .map(fetched -> !fetched.stdout().isBlank());
    }

    /**
     * Runs the fetch of {@link #fetch(RemoteName)} as one operation the user started, logged, where ssh may ask.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> fetchNow(RemoteName remote) {
        return prunes(worktree, remote)
                .mapLeft(error -> new GitFailure(error, List.empty()))
                .flatMap(prune -> talking(git(fetchArguments(remote, prune))));
    }

    static List<String> fetchArguments(RemoteName remote, boolean prune) {
        return List.of(
                "fetch",
                "--porcelain",
                prune ? "--prune" : "--no-prune",
                "--no-write-fetch-head",
                GitArgs.remote(remote));
    }

    /**
     * Whether a fetch of {@code remote} prunes: unless {@code remote.<remote>.prune}, or when that is not set
     * {@code fetch.prune}, is explicitly false, as git reads a boolean. Unset, it prunes, unlike git, so that the
     * local branches whose remote branch was deleted show as gone.
     */
    static Either<GitError, Boolean> prunes(Path worktree, RemoteName remote) {
        return CliConfig.effectiveBool(worktree, REMOTE_KEY + GitArgs.remote(remote) + PRUNE_KEY)
                .flatMap(set -> set.isDefined() ? Either.right(set) : CliConfig.effectiveBool(worktree, FETCH_PRUNE))
                .map(set -> set.getOrElse(true));
    }

    /**
     * Runs {@code git fetch --no-write-fetch-head <remote> +refs/heads/<branch>:refs/remotes/<remote>/<branch>…}: the
     * branches are fetched by refspecs of their own, as the remote's fetch refspec may leave them out. It does not
     * prune, as the other branches are not looked at.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> fetchBranches(RemoteName remote, List<BranchName> branches) {
        return talking(git(List.of("fetch", "--no-write-fetch-head", GitArgs.remote(remote))
                .appendAll(branches.map(branch -> "+"
                        + GitArgs.refspec(new BranchRef.Local(branch), new RemoteBranch(remote, branch).tracking())))));
    }

    /**
     * Runs {@code git fetch <remote> refs/heads/<upstream>:refs/heads/<name>}: fast-forwards {@code name}, which
     * is not checked out, to {@code upstream}, the branch it tracks; the remote is {@code .} for a local one. Git
     * refuses when that is not a fast-forward.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> fastForward(BranchName name, BranchRef upstream) {
        return switch (upstream) {
            case BranchRef.Local(BranchName branch) -> fastForward(name, THIS_REPOSITORY, branch);
            case BranchRef.Remote(RemoteBranch remote) -> fastForward(name, remote.remote(), remote.branch());
        };
    }

    private Either<GitFailure, List<ExecutedCommand>> fastForward(
            BranchName name, RemoteName remote, BranchName branch) {
        return talking(git(
                "fetch",
                GitArgs.remote(remote),
                GitArgs.refspec(new BranchRef.Local(branch), new BranchRef.Local(name))));
    }

    /**
     * Deletes the branch {@code name} where {@code scope} says: locally, and/or {@code remote}, the branch it is
     * pushed to. With both, the remote one goes first, so a failure leaves the local branch in place.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> deleteBranch(
            BranchName name, RemoteBranch remote, DeleteScope scope) {
        return GitFailure.sequence(
                () -> scope.remote() ? deleteRemoteBranch(remote) : GitFailure.nothing(),
                () -> scope.local() ? CliBranches.deleteLocal(worktree, name) : GitFailure.nothing());
    }

    /**
     * Runs {@code git push <remote> --delete refs/heads/<branch>}: the branch is named in full, as it is on the
     * remote, so a tag of the same name there neither makes git refuse nor is deleted instead (ADR 40).
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> deleteRemoteBranch(RemoteBranch remote) {
        return talking(git(
                "push",
                GitArgs.remote(remote.remote()),
                "--delete",
                GitArgs.revision(new BranchRef.Local(remote.branch()))));
    }

    /**
     * Runs {@code git push <remote> refs/tags/<tag>}: the tag is named in full, so that a branch of the same name is
     * not pushed instead (ADR 40).
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> pushTag(RemoteName remote, Tag tag) {
        return talking(git("push", GitArgs.remote(remote), GitArgs.tag(tag)));
    }

    /**
     * Runs {@code git push <remote> --delete refs/tags/<tag>}, named in full as {@link #pushTag} names it.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> deleteRemoteTag(RemoteName remote, Tag tag) {
        return talking(git("push", GitArgs.remote(remote), "--delete", GitArgs.tag(tag)));
    }

    /**
     * Runs {@link #deleteRemoteTag} when {@code scope} deletes on the remote, then {@code git tag -d -- <tag>} when it
     * deletes here. With both, git saying the remote has no such tag ({@code remote ref does not exist}) is taken as
     * deleted there, and the local one is deleted after it.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> deleteTag(Tag tag, RemoteName remote, DeleteScope scope) {
        return GitFailure.sequence(
                () -> scope.remote()
                        ? deleteRemoteTag(remote, tag)
                                .<Either<GitFailure, List<ExecutedCommand>>>fold(
                                        failure -> deletedAnyway(failure, scope)
                                                ? Either.right(failure.commands())
                                                : Either.left(failure),
                                        Either::right)
                        : GitFailure.nothing(),
                () -> scope.local() ? CliTags.deleteLocal(worktree, tag) : GitFailure.nothing());
    }

    /**
     * Whether deleting a tag on the remote that failed for {@code failure} counts as done, deleting it in
     * {@code scope}: with both, when the remote does not have the tag, which some remotes refuse to delete
     * ({@code remote ref does not exist}), where others only warn.
     */
    static boolean deletedAnyway(GitFailure failure, DeleteScope scope) {
        return scope.local()
                && failure.error() instanceof GitError.CommandFailed failed
                && failed.says(REMOTE_REF_MISSING);
    }

    /**
     * Fetches {@code upstream}'s remote, so that the rename starts from what is there now, then runs
     * {@code git push --atomic --force-with-lease=refs/heads/<branch>: --force-with-lease=refs/heads/<old> <remote>
     * refs/remotes/<remote>/<old>:refs/heads/<branch> :refs/heads/<old>}: it pushes the commit the remote-tracking
     * branch has, not the local branch, and git refuses all of it when the new name is taken or the old one moved.
     * An upstream the fetch pruned is not pushed at all. Last, {@code git config branch.<branch>.merge
     * refs/heads/<branch>} has {@code branch} follow the renamed one; its remote stays. Not {@code git branch
     * --set-upstream-to}, which needs the remote-tracking branch, which the push does not make when the remote's fetch
     * refspec leaves it out. That step is no part of the rename on the remote, which happened when it fails.
     */
    @Override
    public Either<GitFailure, List<ExecutedCommand>> renameUpstream(BranchName branch, RemoteBranch upstream) {
        BranchRef.Local old = new BranchRef.Local(upstream.branch());
        BranchRef.Local target = new BranchRef.Local(branch);
        // One operation: ssh asks for the push what it asked for the fetch again, and a cancel refuses both.
        return asking(remote -> GitFailure.sequence(
                        // Always --prune, whatever fetch.prune says: the rename checks next that the old branch is
                        // still on the remote, which a remote-tracking branch kept for a deleted one would hide.
                        () -> GitProcess.log(
                                worktree,
                                remote.apply(git(
                                        "fetch",
                                        "--prune",
                                        "--no-write-fetch-head",
                                        GitArgs.remote(upstream.remote())))),
                        () -> stillOnRemote(upstream, branch),
                        () -> GitProcess.log(
                                worktree,
                                remote.apply(git(
                                        "push",
                                        "--atomic",
                                        GitArgs.leaseAbsent(target),
                                        GitArgs.lease(old),
                                        GitArgs.remote(upstream.remote()),
                                        GitArgs.refspec(upstream.tracking(), target),
                                        GitArgs.deletion(old))))))
                .mapLeft(failure -> failure.error() instanceof GitError.UpstreamNotOnRemote
                        ? failure
                        : new GitFailure(
                                new GitError.UpstreamNotRenamed(upstream, branch, failure.error()), failure.commands()))
                .flatMap(renamed -> GitProcess.log(
                                worktree,
                                git(
                                        "config",
                                        "--local",
                                        "branch." + GitArgs.name(branch) + ".merge",
                                        GitArgs.revision(target)))
                        .map(renamed::appendAll)
                        .mapLeft(failure -> failure.after(renamed)));
    }

    /**
     * Whether {@code upstream} is still on its remote, as its remote-tracking branch tells after a fetch; when not,
     * {@link GitError.UpstreamNotOnRemote}. Only looked up, so not logged.
     */
    private Either<GitFailure, List<ExecutedCommand>> stillOnRemote(RemoteBranch upstream, BranchName branch) {
        return GitProcess.ask(
                        worktree,
                        GitCommand.reading("rev-parse", "--verify", "--quiet", GitArgs.revision(upstream.tracking())))
                .flatMap(answer -> answer.isDefined()
                        ? GitFailure.nothing()
                        : Either.left(
                                new GitFailure(new GitError.UpstreamNotOnRemote(upstream, branch), List.empty())));
    }

    @Override
    public Either<GitError, List<CommitFile>> pullRequestFiles(PullRequestCommits commits) {
        return CliPullRequest.files(worktree, commits, credentials.get());
    }

    /**
     * Runs {@code command}, which talks to a remote, for its effect, as the user started it: ssh may ask the user.
     */
    private Either<GitFailure, List<ExecutedCommand>> talking(GitCommand command) {
        return asking(remote -> GitProcess.log(worktree, remote.apply(command)));
    }

    /**
     * What {@code talk} gives, which runs the commands it is given ready to talk to a remote, as one operation the
     * user started: ssh may ask the user while it runs, as {@link #ssh} lets it. Its failure is a refused key as
     * {@link #refusedKey} says, or what the user cancelled.
     */
    private <T> Either<GitFailure, T> asking(Function<Function<GitCommand, GitCommand>, Either<GitFailure, T>> talk) {
        Map<String, String> given = credentials.get();
        SshAsking.Asked<Either<GitFailure, T>> asked = ssh.asking(
                worktree,
                variables -> talk.apply(command ->
                        command.withEnvironment(given.merge(variables)).withTimeout(TIMEOUT)));
        return asked.result().mapLeft(failure -> cancelled(refusedKey(failure), asked.cancelled()));
    }

    /**
     * {@code failure}, once the user cancelled {@code cancelled}, if anything: a cancelled passphrase of a key fails as
     * a refused key, whose hint to add the key to the agent holds; anything else ssh asked fails as cancelled.
     */
    static GitFailure cancelled(GitFailure failure, Option<SshAsking.Cancelled> cancelled) {
        return cancelled.fold(
                () -> failure,
                prompt -> failure.map(error -> prompt.passphrase()
                        ? error instanceof GitError.SshKeyRefused
                                ? error
                                : new GitError.SshKeyRefused(prompt.prompt().strip())
                        : new GitError.SshCancelled(prompt.prompt().strip())));
    }

    /**
     * Runs {@code command}, which talks to a remote, for its effect.
     *
     * @param credentials environment variables that tell the credential helper which account to use
     */
    static Either<GitFailure, List<ExecutedCommand>> run(
            Path worktree, GitCommand command, Map<String, String> credentials) {
        return toRemote(worktree, command, credentials)
                .flatMap(remote -> GitProcess.log(worktree, remote))
                .mapLeft(CliRemotes::refusedKey);
    }

    /**
     * {@code failure}, as {@link GitError.SshKeyRefused} when the server refused ssh's keys: git itself only says it
     * could not read from the remote, which leaves the user to guess why.
     */
    private static GitFailure refusedKey(GitFailure failure) {
        return failure.map(error -> error instanceof GitError.CommandFailed failed
                ? GitOutput.nonBlankLines(failed.output())
                        .map(String::strip)
                        .find(line -> line.contains("Permission denied (publickey"))
                        .<GitError>map(GitError.SshKeyRefused::new)
                        .getOrElse(error)
                : error);
    }

    /**
     * {@code command}, which talks to a remote, run so that ssh fails instead of asking for a passphrase or about
     * an unknown host on the terminal, which the TUI owns; and with the time the network takes.
     *
     * @param environment the value of the environment variable {@code GIT_SSH_COMMAND}, if it is set
     * @param credentials environment variables that tell the credential helper which account to use
     */
    static Either<GitFailure, GitCommand> toRemote(
            Path worktree, GitCommand command, Option<String> environment, Map<String, String> credentials) {
        return configuredSsh(worktree, environment)
                .map(ssh -> command.withEnvironment(credentials.put("GIT_SSH_COMMAND", batchMode(ssh)))
                        .withTimeout(TIMEOUT));
    }

    /**
     * {@code command}, which talks to a remote, as {@link #toRemote(Path, GitCommand, Option, Map)} runs it, with
     * the ssh command of this process's environment.
     */
    static Either<GitFailure, GitCommand> toRemote(Path worktree, GitCommand command, Map<String, String> credentials) {
        return toRemote(worktree, command, Option.of(System.getenv("GIT_SSH_COMMAND")), credentials);
    }

    /**
     * The ssh command git would run, or none when it runs plain {@code ssh}: {@code GIT_SSH_COMMAND}, else
     * {@code core.sshCommand}. Only looked up, so not logged.
     */
    static Either<GitFailure, Option<String>> configuredSsh(Path worktree, Option<String> environment) {
        Option<String> set = environment.filter(command -> !command.isBlank());
        // git config --get exits with 1, saying nothing, when the key is not set.
        return set.isDefined()
                ? Either.right(set)
                : GitProcess.ask(worktree, GitCommand.reading("config", "--get", "core.sshCommand"))
                        .map(answer ->
                                answer.map(output -> output.stdout().strip()).filter(command -> !command.isEmpty()));
    }

    /**
     * {@code ssh}, the configured command, run so that it fails instead of asking anything.
     */
    static String batchMode(Option<String> ssh) {
        return ssh.getOrElse("ssh") + " -o BatchMode=yes";
    }
}
