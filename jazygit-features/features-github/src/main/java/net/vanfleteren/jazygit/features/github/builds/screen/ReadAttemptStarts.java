package net.vanfleteren.jazygit.features.github.builds.screen;

import io.vavr.Tuple;
import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.features.github.GitHubServices;
import net.vanfleteren.jazygit.features.github.builds.RunAttempt;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Reads when each of {@code attempts}, re-runs that are done, started: one call each, as GraphQL does not say (ADR
 * 222). One whose start cannot be read is none. It runs in the background, as it talks to GitHub.
 */
public record ReadAttemptStarts(List<RunAttempt> attempts) implements Cmd {

    @Override
    public boolean background() {
        return true;
    }

    @Override
    public Msg run(Env env) {
        return new BuildsScreenMsg.AttemptStartsRead(HashMap.ofEntries(attempts.map(attempt -> Tuple.of(
                attempt,
                GitHubServices.of(env)
                        .checks()
                        .attemptStarted(attempt.runId(), attempt.attempt())
                        .getOrElse(Option.<Instant>none())))));
    }

    @Override
    public Msg failed(Failure failure) {
        return new BuildsScreenMsg.AttemptStartsRead(
                HashMap.ofEntries(attempts.map(attempt -> Tuple.of(attempt, Option.<Instant>none()))));
    }
}
