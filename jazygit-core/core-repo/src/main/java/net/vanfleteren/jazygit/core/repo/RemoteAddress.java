package net.vanfleteren.jazygit.core.repo;

import io.vavr.control.Option;

/**
 * Where a remote is, as its configuration says (ADR 218).
 *
 * @param url     {@code remote.<name>.url}, which it is fetched from, and pushed to unless {@code pushUrl} says
 *                otherwise
 * @param pushUrl {@code remote.<name>.pushurl}, when it is pushed to elsewhere
 */
public record RemoteAddress(Option<RemoteUrl> url, Option<RemoteUrl> pushUrl) {

    /**
     * No URL known, as for a remote only its remote-tracking branches name.
     */
    public static final RemoteAddress UNKNOWN = new RemoteAddress(Option.none(), Option.none());

    /**
     * A remote fetched from and pushed to at {@code url}.
     */
    public static RemoteAddress of(RemoteUrl url) {
        return new RemoteAddress(Option.of(url), Option.none());
    }

    /**
     * {@code pushUrl}, when it is another than {@code url}: where the remote is pushed to, if not where it is fetched
     * from.
     */
    public Option<RemoteUrl> otherPushUrl() {
        return pushUrl.filter(push -> !url.contains(push));
    }
}
