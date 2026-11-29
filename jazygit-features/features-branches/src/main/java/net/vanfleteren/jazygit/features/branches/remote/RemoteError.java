package net.vanfleteren.jazygit.features.branches.remote;

import net.vanfleteren.jazygit.kernel.state.AppError;
import net.vanfleteren.jazygit.kernel.state.Phrase;

/**
 * What kept an operation on a remote from being done (ADR 218).
 */
public sealed interface RemoteError extends AppError {

    /**
     * A remote was to be named {@code text}, which git would read as an option, or which has spaces.
     */
    record InvalidName(String text) implements RemoteError {

        @Override
        public Phrase phrase() {
            return Phrase.of("branches.error.remote.invalidName", text.strip());
        }
    }

    /**
     * A remote was to be named {@code text}, which another remote already is.
     */
    record NameTaken(String text) implements RemoteError {

        @Override
        public Phrase phrase() {
            return Phrase.of("branches.error.remote.nameTaken", text.strip());
        }
    }
}
