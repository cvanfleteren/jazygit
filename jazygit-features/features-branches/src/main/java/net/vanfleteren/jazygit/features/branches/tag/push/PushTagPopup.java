package net.vanfleteren.jazygit.features.branches.tag.push;

import net.vanfleteren.jazygit.core.repo.RemoteName;
import net.vanfleteren.jazygit.core.repo.Tag;
import net.vanfleteren.jazygit.kernel.state.popup.Popup;

/**
 * Asking to confirm pushing {@code tag} to {@code remote}.
 */
public record PushTagPopup(Tag tag, RemoteName remote) implements Popup {}
