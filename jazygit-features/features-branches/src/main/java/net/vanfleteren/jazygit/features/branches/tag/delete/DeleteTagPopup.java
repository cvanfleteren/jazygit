package net.vanfleteren.jazygit.features.branches.tag.delete;

import io.vavr.control.Option;
import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * Asking where to delete {@code tag}: here, on {@code remote}, or both; on the remote only when there is one.
 */
public record DeleteTagPopup(Tag tag, Option<RemoteName> remote) implements Popup {}
