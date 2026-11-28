package net.vanfleteren.jazygit.features.github.prs;

import io.vavr.Tuple;
import io.vavr.collection.HashMap;
import io.vavr.collection.Map;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.gh.model.GhAccount;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RepoSlug;
import net.vanfleteren.jazygit.features.github.GitHubFailure;
import net.vanfleteren.jazygit.features.github.GitHubServices;
import net.vanfleteren.jazygit.features.github.prs.unseen.UnseenPullRequestsStore;
import net.vanfleteren.jazygit.features.github.state.GitHubState;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Label;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Reads the open pull requests of the repository, forks included, the unseen ones kept for it, and the repositories
 * of the remotes, so that those from one's own fork are of its branches (ADR 177). It runs in the
 * background, as it talks to GitHub, and nobody waits for it.
 */
public record LoadRepositoryPullRequests() implements GitHubState.ListRead {

    @Override
    public Option<Label> label() {
        return Option.of(Label.of("github.work.pullRequests"));
    }

    @Override
    public boolean background() {
        return true;
    }

    @Override
    public Msg run(Env env) {
        return GitHubServices.of(env)
                .pullRequests()
                .ofRepository()
                .mapLeft(GitHubFailure::of)
                .fold(
                        this::failed,
                        read -> new PrOverviewMsg.RepositoryLoaded(
                                read,
                                env.service(UnseenPullRequestsStore.SERVICE).load(read.repository()),
                                remotes(env)));
    }

    /**
     * The repository of each remote, as {@code owner/name}, by its name: one's own fork is one of them (ADR 177). When
     * the remotes cannot be listed, none: the pull requests then match the branches by name alone, those of one's
     * fork left out, as before the remotes were known.
     */
    static Map<RemoteName, RepoSlug> remotes(Env env) {
        return env.git()
                .remotes()
                .urls()
                .map(urls -> urls.flatMap(
                        (remote, url) -> GhAccount.repositoryOf(url).map(repository -> Tuple.of(remote, repository))))
                .getOrElse(HashMap::empty);
    }

    @Override
    public Msg failed(Failure failure) {
        return new PrOverviewMsg.RepositoryLoadFailed(failure);
    }
}
