package net.vanfleteren.jazygit.core.gh.checks;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import io.vavr.control.Either;
import io.vavr.control.Option;
import java.time.Instant;
import net.vanfleteren.jazygit.core.gh.process.GhProcess;
import org.junit.jupiter.api.Test;

/**
 * The call that reads when an attempt of a workflow run started, which GraphQL does not say (ADR 222).
 */
class AttemptStartQueryTest {

    @Test
    void theAttemptIsReadThroughRest() {
        assertEquals(
                List.of("gh", "api", "repos/{owner}/{repo}/actions/runs/123/attempts/2"),
                AttemptStartQuery.command(123, 2).executed().commandLine());
    }

    @Test
    void itStartedWhenItsRunStartedAtSays() {
        assertEquals(
                Either.right(Option.of(Instant.parse("2026-11-30T13:05:00Z"))),
                GhProcess.decoded("""
                        { "id": 123, "run_attempt": 2, "created_at": "2026-11-30T11:00:00Z",
                          "run_started_at": "2026-11-30T13:05:00Z" }""", AttemptStartQuery.DECODER));
    }

    @Test
    void withoutARunStartedAtItIsNotKnown() {
        assertEquals(
                Either.right(Option.none()),
                GhProcess.decoded("{ \"id\": 123, \"run_started_at\": null }", AttemptStartQuery.DECODER));
    }
}
