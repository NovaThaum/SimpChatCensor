package com.simpchatcensor.api.event;

import com.simpchatcensor.api.CensorSource;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Objects;

/**
 * Fired before SimpChatCensor starts scanning chat, a command subject to
 * filtering, or a login address.
 *
 * <p>Cancelling this event only tells SimpChatCensor to skip its own handling
 * for this content. It does not cancel the original chat or command event.
 * Cancelled content is not scanned, logged or notified, and does not update
 * spam history or the chat/command activity clock. Existing history is left
 * untouched. To block the original chat or command, cancel the platform event
 * as usual.</p>
 *
 * <p>For chat and commands, the event is only fired for content that would
 * otherwise be scanned: players with {@code simpchatcensor.bypass} and commands
 * matched by {@code command-whitelist} are skipped before this event. Login
 * address checks do not consult the bypass permission.</p>
 *
 * <p>The event is asynchronous for {@link CensorSource#CHAT}, matching
 * {@code AsyncChatEvent}, and synchronous for {@link CensorSource#COMMAND} and
 * {@link CensorSource#LOGIN}. Listeners must not block the event thread and
 * must follow Paper/Folia thread-ownership rules when touching world or player
 * state. Chat content is serialized plain text; command content includes its
 * leading slash; login content is the remote IP address string.</p>
 *
 * @since 3.2.0
 */
public final class SimpChatCensorPreCheckEvent extends Event implements Cancellable {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String content;
    private final CensorSource source;
    private boolean cancelled;

    /**
     * @param player player whose content is being checked
     * @param content raw chat message, command including its leading slash, or
     *        login IP address
     * @param source pipeline that is about to check the content
     */
    public SimpChatCensorPreCheckEvent(Player player, String content, CensorSource source) {
        super(Objects.requireNonNull(source, "source").isAsynchronous());
        this.player = Objects.requireNonNull(player, "player");
        this.content = content == null ? "" : content;
        this.source = Objects.requireNonNull(source, "source");
    }

    public Player getPlayer() {
        return player;
    }

    public String getContent() {
        return content;
    }

    public CensorSource getSource() {
        return source;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
