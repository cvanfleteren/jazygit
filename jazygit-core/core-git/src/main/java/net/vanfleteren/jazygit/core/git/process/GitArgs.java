package net.vanfleteren.jazygit.core.git.process;

import net.vanfleteren.jazygit.core.repo.BranchName;
import net.vanfleteren.jazygit.core.repo.BranchRef;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Revision;
import net.vanfleteren.jazygit.core.repo.Tag;

/**
 * The one place a revision, a branch name or a remote is turned into text for git (ADR 40): a revision always as its
 * full ref, a full sha or {@code HEAD}, so a tag of the same name does not win, and nothing that starts with
 * {@code -}, which git would read as an option. {@code GitArchitectureTest} keeps the other classes of this package
 * from doing it themselves.
 */
public final class GitArgs {

    private GitArgs() {}

    /**
     * {@code revision}, where git takes a commit.
     */
    public static String revision(Revision revision) {
        return revision.toArg();
    }

    /**
     * {@code <revision>^<parent>}: the {@code parent}th parent of {@code revision}; {@code revision} itself for 0.
     */
    public static String parent(Revision revision, int parent) {
        return parent == 0 ? revision.toArg() : revision.toArg() + "^" + parent;
    }

    /**
     * {@code ^<revision>}: what is not on {@code revision}, for a command that walks the history.
     */
    public static String not(Revision revision) {
        return "^" + revision.toArg();
    }

    /**
     * {@code <ours>...<theirs>}: what is on one of them and not on the other.
     */
    public static String symmetric(Revision ours, Revision theirs) {
        return ours.toArg() + "..." + theirs.toArg();
    }

    /**
     * {@code <source>:<target>}: the refspec that updates {@code target} with {@code source}.
     */
    public static String refspec(Revision source, BranchRef target) {
        return source.toArg() + ":" + target.toArg();
    }

    /**
     * {@code :<target>}: the refspec that deletes {@code target}.
     */
    public static String deletion(BranchRef target) {
        return ":" + target.toArg();
    }

    /**
     * {@code --force-with-lease=<target>}: a push only updates {@code target} on the remote while it is where its
     * remote-tracking branch says.
     */
    public static String lease(BranchRef target) {
        return "--force-with-lease=" + target.toArg();
    }

    /**
     * {@code --force-with-lease=<target>:}: a push only creates {@code target} on the remote while it is not there.
     */
    public static String leaseAbsent(BranchRef target) {
        return lease(target) + ":";
    }

    /**
     * {@code branch}'s name, where git takes the name of a branch rather than a commit: the one to create, rename,
     * delete or check out, or in its configuration. A name cannot start with {@code -}.
     */
    public static String name(BranchName branch) {
        return branch.value();
    }

    /**
     * {@code tag} named in full, {@code refs/tags/<name>}, where git takes a ref: to push it, or delete it on a
     * remote.
     */
    public static String tag(Tag tag) {
        return tag.ref();
    }

    /**
     * {@code tag}'s name, where git takes the name of a tag: the one to create or delete. A name cannot start with
     * {@code -}.
     */
    public static String tagName(Tag tag) {
        return tag.name();
    }

    /**
     * {@code remote}'s name, where git takes a remote. A name cannot start with {@code -}.
     */
    public static String remote(RemoteName remote) {
        return remote.value();
    }
}
