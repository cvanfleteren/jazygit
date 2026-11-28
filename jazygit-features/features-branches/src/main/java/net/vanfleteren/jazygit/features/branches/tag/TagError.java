package net.vanfleteren.jazygit.features.branches.tag;

import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.AppError;
import net.vanfleteren.jazygit.kernel.state.Phrase;

/**
 * What went wrong with an operation on a tag, or kept it from being done (ADR 216).
 */
public sealed interface TagError extends AppError {

    /**
     * A tag was to be created as {@code text}, which git takes as the name of no tag.
     */
    record InvalidName(String text) implements TagError {

        @Override
        public Phrase phrase() {
            return Phrase.of("branches.error.tag.invalidName", text.strip());
        }
    }

    /**
     * {@code tag} was to be pushed, but the repository has no remote to push it to.
     */
    record NoRemote(Tag tag) implements TagError {

        @Override
        public Phrase phrase() {
            return Phrase.of("branches.error.tag.noRemote", tag.name());
        }
    }
}
