package net.vanfleteren.jazygit.features.github.builds;

import net.vanfleteren.jazygit.core.gh.model.Build;

/**
 * One attempt of a workflow run, whose start is read on its own for a re-run (ADR 222).
 *
 * @param runId   the id of the workflow run
 * @param attempt which attempt of it, from 1
 */
public record RunAttempt(long runId, int attempt) {

    /**
     * The attempt {@code build} is.
     */
    public static RunAttempt of(Build build) {
        return new RunAttempt(build.runId(), build.attempt());
    }
}
