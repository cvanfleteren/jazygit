# 222. A re-run is timed from its own attempt

Date: 2026-12-01

## Context

ADR 131 times a re-run from its first job's start, as its run keeps the first attempt's `createdAt`. But "re-run
failed jobs" keeps the jobs of the attempt before that passed, with their own times. The first job's start is then
the first attempt's, and the build seems to take from the first attempt's start to the end of the re-run, the hours
between the two attempts included: a build of 20 minutes, re-run after lunch, took `2h23`. That time then counts in
the median, the p90, the chart and the "vs median" of the others.

GraphQL says nothing of when an attempt started. REST does: `actions/runs/{id}/attempts/{n}` answers its
`run_started_at`. The job times cannot tell it either: a job that waits for another (`needs`) starts after it ended,
as the jobs of a re-run start after those kept from before.

## Decision

- **A re-run that is done is timed from its attempt's `run_started_at`**, read with one REST call per attempt, for
  the re-runs among the runs the builds screen shows. What is read is kept for the session: an attempt done does not
  start again. While that call is not answered, or when it failed, the re-run's time is not known: `–`.
- A re-run that runs has no time yet, as no build has: its attempt's start is read once it is done.
- **A re-run is not compared, nor compared against.** Only builds in their first attempt make the median and the p90
  of the summary, the median line of the chart and the "every branch" baseline; a re-run has no "vs median", and the
  summary's last time has no trend when it is a re-run. A re-run runs only what failed, so its time is not one of a
  build. It still shows its own time in the list and the chart, and the time line says `· attempt 2`.
- How many passed counts the builds that passed, not those with a time.
- Not: a call for every build, nor for each re-run each time the screen looks again. Not: guessing the attempt's
  start from the jobs' times. Not: changing the checks' estimates (ADR 32), which learn from first attempts only
  already.

## Consequences

- A re-run's time is that of its attempt, and the hours between two attempts count nowhere.
- Showing a re-run that is done costs one more call, once a session.
- The checks popup still says when a commit's checks started and ended across its attempts (ADR 37): that is when
  they did.
