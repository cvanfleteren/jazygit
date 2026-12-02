package net.vanfleteren.jazygit.core.gh.checks;

import static net.vanfleteren.jazygit.core.gh.process.GhCommand.gh;
import static net.vanfleteren.jazygit.lib.json.Decoder.field;
import static net.vanfleteren.jazygit.lib.json.Decoder.instant;
import static net.vanfleteren.jazygit.lib.json.Decoder.nullable;

import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.gh.process.GhCommand;
import net.vanfleteren.jazygit.lib.json.Decoder;

/**
 * When an attempt of a workflow run started, over REST, as GraphQL keeps only the first attempt's start (ADR 222). gh
 * fills in the repository of the working tree for {owner} and {repo}.
 */
final class AttemptStartQuery {

    static final Decoder<Option<Instant>> DECODER = field("run_started_at", nullable(instant()));

    private AttemptStartQuery() {}

    /**
     * The call reading the attempt {@code attempt} of the workflow run {@code runId}.
     */
    static GhCommand command(long runId, int attempt) {
        return gh("api", "repos/{owner}/{repo}/actions/runs/" + runId + "/attempts/" + attempt);
    }
}
