package net.vanfleteren.jazygit.features.githubbuilds;

import java.time.Duration;
import net.vanfleteren.jazygit.core.gh.timing.CheckTimings;
import net.vanfleteren.jazygit.features.github.GitHubId;
import net.vanfleteren.jazygit.features.githubbuilds.content.BuildsScreenSource;
import net.vanfleteren.jazygit.features.githubbuilds.panes.BuildsRunsPanel;
import net.vanfleteren.jazygit.features.githubbuilds.panes.BuildsScreenSpec;
import net.vanfleteren.jazygit.features.githubbuilds.panes.BuildsWorkflowsPanel;
import net.vanfleteren.jazygit.features.githubbuilds.screen.BuildsScreen;
import net.vanfleteren.jazygit.features.githubbuilds.screen.BuildsScreenAction;
import net.vanfleteren.jazygit.features.githubbuilds.screen.BuildsScreenMsg;
import net.vanfleteren.jazygit.features.githubbuilds.screen.BuildsScreenUpdate;
import net.vanfleteren.jazygit.kernel.ui.Feature;

/**
 * GitHub's builds screen (ADR 212): the workflows of the repository, their runs and how each job of a run did. It is a
 * part of GitHub's feature in a module of its own (ADR 224): on for a repository while GitHub is, and deleted with it.
 */
public final class GitHubBuildsFeature {

    /**
     * How often the builds screen reads what GitHub has again.
     */
    private static final Duration INTERVAL = Duration.ofMinutes(1);

    /**
     * Opening the builds screen, which brings its panes and its content, keeps its layout, reads its runs as the
     * timers say, and answers what happens in the kernel.
     */
    public static final Feature FEATURE = Feature.of(BuildsScreenAction.ACTION)
            .showing(new BuildsScreenSource())
            .keeping(BuildsScreen.WIDTH, BuildsScreen.HEIGHTS)
            .every(INTERVAL, BuildsScreenMsg.Tick::new)
            // The builds screen reads its newest runs again while one of them runs, as the checks are (ADR 212).
            .every(CheckTimings.READ_WHILE_PENDING, BuildsScreenMsg.RunningTick::new)
            .reacting(BuildsScreenUpdate::to)
            .screen(BuildsScreenSpec.SPEC)
            .pane(BuildsScreen.SCREEN, BuildsWorkflowsPanel::of)
            .pane(BuildsScreen.SCREEN, BuildsRunsPanel::of)
            .partOf(GitHubId.ID);

    private GitHubBuildsFeature() {}
}
