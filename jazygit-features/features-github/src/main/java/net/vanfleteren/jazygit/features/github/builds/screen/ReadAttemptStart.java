package net.vanfleteren.jazygit.features.github.builds.screen;

import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.features.github.GitHubServices;
import net.vanfleteren.jazygit.features.github.builds.RunAttempt;
import net.vanfleteren.jazygit.kernel.state.Cmd;
import net.vanfleteren.jazygit.kernel.state.Env;
import net.vanfleteren.jazygit.kernel.state.Failure;
import net.vanfleteren.jazygit.kernel.state.Msg;

/**
 * Reads when {@code attempt}, a re-run that is done, started, as GraphQL does not say (ADR 222): one call, on its own,
 * so that its time shows as soon as it is read. A start that cannot be read is none. It runs in the background, as it
 * talks to GitHub.
 */
public record ReadAttemptStart(RunAttempt attempt) implements Cmd {

    @Override
    public boolean background() {
        return true;
    }

    @Override
    public Msg run(Env env) {
        return new BuildsScreenMsg.AttemptStartRead(
                attempt,
                GitHubServices.of(env)
                        .checks()
                        .attemptStarted(attempt.runId(), attempt.attempt())
                        .getOrElse(Option.<Instant>none()));
    }

    @Override
    public Msg failed(Failure failure) {
        return new BuildsScreenMsg.AttemptStartRead(attempt, Option.none());
    }
}
