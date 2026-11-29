package net.vanfleteren.jazygit.core.gh.model;

import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RepoPath;

/**
 * Review threads found by the path of their file, so that the threads of each file of a diff are found without going
 * through all of them for each (ADR 55).
 *
 * @param byPath for each path, the threads on it, each with where it is among all the threads
 */
public record ThreadsByPath(Map<RepoPath, List<Numbered>> byPath) {

    /**
     * {@code threads} by the path of their file.
     */
    public static ThreadsByPath of(List<ReviewThread> threads) {
        return new ThreadsByPath(threads.zipWithIndex(Numbered::new)
                .groupBy(thread -> thread.thread().path()));
    }

    /**
     * The threads on the file with the path {@code path}, renamed from {@code origin} if it was, as
     * {@link ReviewThread#isOn} matches them, in their order.
     */
    public List<ReviewThread> on(RepoPath path, Option<RepoPath> origin) {
        Option<RepoPath> other = origin.filter(old -> !old.equals(path));
        List<Numbered> found = List.of(path)
                .appendAll(other)
                .flatMap(each -> byPath.get(each).getOrElse(List.empty()))
                .filter(thread -> thread.thread().isOn(path, origin));
        return (other.isEmpty() ? found : found.sortBy(Numbered::at)).map(Numbered::thread);
    }

    /**
     * A thread, and where it is among all the threads.
     */
    public record Numbered(ReviewThread thread, int at) {}
}
