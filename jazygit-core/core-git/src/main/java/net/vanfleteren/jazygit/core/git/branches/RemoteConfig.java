package net.vanfleteren.jazygit.core.git.branches;

import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Map;
import io.vavr.collection.Set;
import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.git.process.GitOutput;
import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.RemoteAddress;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.RemoteUrl;

/**
 * What the git configuration says of the remotes of a repository, as far as the base remote and where a branch is
 * pushed go by it (ADR 215).
 *
 * @param addresses       where each remote it configures is, by its name (ADR 218)
 * @param checkoutDefault {@code checkout.defaultRemote}
 * @param pushDefault     {@code remote.pushDefault}
 * @param pushRemotes     {@code branch.<name>.pushRemote}, by the branch
 */
record RemoteConfig(
        Map<RemoteName, RemoteAddress> addresses,
        Option<RemoteName> checkoutDefault,
        Option<RemoteName> pushDefault,
        Map<BranchName, RemoteName> pushRemotes) {

    /**
     * Nothing configured.
     */
    static final RemoteConfig NONE = new RemoteConfig(HashMap.empty(), Option.none(), Option.none(), HashMap.empty());

    /**
     * The keys it reads, as {@code git config --get-regexp} matches them: git prints the section and the key in lower
     * case.
     */
    static final String KEYS =
            "^(checkout\\.defaultremote|remote\\.pushdefault|remote\\..*\\.(url|pushurl)|branch\\..*\\.pushremote)$";

    private static final String REMOTE = "remote.";
    private static final String BRANCH = "branch.";
    private static final String PUSH_REMOTE = ".pushremote";

    /**
     * The configuration in {@code raw}, the lines {@code <key> <value>} of {@code git config --get-regexp} for
     * {@link #KEYS}.
     */
    static RemoteConfig parse(String raw) {
        List<Line> lines = GitOutput.nonBlankLines(raw).map(Line::of);
        return new RemoteConfig(
                addresses(lines),
                value(lines, "checkout.defaultremote"),
                value(lines, "remote.pushdefault"),
                lines.flatMap(RemoteConfig::pushRemote).toMap(PushRemote::branch, PushRemote::remote));
    }

    /**
     * The remotes it configures.
     */
    Set<RemoteName> remotes() {
        return addresses.keySet();
    }

    /**
     * Where each remote is: the first of its URLs, which git fetches from, and the first of its push URLs. Either can
     * have several values, which a push goes to all of, unlike the settings that hold their last value.
     */
    private static Map<RemoteName, RemoteAddress> addresses(List<Line> lines) {
        return lines.foldLeft(
                HashMap.<RemoteName, RemoteAddress>empty(),
                (found, line) -> remote(line)
                        .map(remote ->
                                found.put(remote, address(found.get(remote).getOrElse(RemoteAddress.UNKNOWN), line)))
                        .getOrElse(found));
    }

    /**
     * {@code address}, with the URL or the push URL {@code line} sets, unless an earlier line set it.
     */
    private static RemoteAddress address(RemoteAddress address, Line line) {
        Option<RemoteUrl> url = Option.of(line.value().strip())
                .filter(value -> !value.isEmpty())
                .map(RemoteUrl::new);
        return line.key().endsWith(".pushurl")
                ? new RemoteAddress(address.url(), address.pushUrl().orElse(url))
                : new RemoteAddress(address.url().orElse(url), address.pushUrl());
    }

    /**
     * The last value of {@code key}, as git has it: the files are read system, global, then local.
     */
    private static Option<RemoteName> value(List<Line> lines, String key) {
        return lines.findLast(line -> line.key().equals(key)).flatMap(line -> RemoteName.parse(line.value()));
    }

    private static Option<RemoteName> remote(Line line) {
        return Option.when(
                        line.key().startsWith(REMOTE)
                                && (line.key().endsWith(".url") || line.key().endsWith(".pushurl")),
                        () -> line.key().substring(REMOTE.length(), line.key().lastIndexOf('.')))
                .filter(name -> !name.isEmpty())
                .map(RemoteName::new);
    }

    private static Option<PushRemote> pushRemote(Line line) {
        return Option.when(
                        line.key().startsWith(BRANCH)
                                && line.key().endsWith(PUSH_REMOTE)
                                && line.key().length() > BRANCH.length() + PUSH_REMOTE.length(),
                        () -> line.key().substring(BRANCH.length(), line.key().length() - PUSH_REMOTE.length()))
                .flatMap(branch ->
                        RemoteName.parse(line.value()).map(remote -> new PushRemote(new BranchName(branch), remote)));
    }

    /**
     * A line of the output: its key, and its value.
     */
    private record Line(String key, String value) {

        static Line of(String line) {
            int space = line.indexOf(' ');
            return space < 0 ? new Line(line, "") : new Line(line.substring(0, space), line.substring(space + 1));
        }
    }

    /**
     * A {@code branch.<name>.pushRemote}: the branch, and the remote it is pushed to.
     */
    private record PushRemote(BranchName branch, RemoteName remote) {}
}
