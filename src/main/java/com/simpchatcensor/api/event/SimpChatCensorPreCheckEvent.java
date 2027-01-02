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
 * <p>The event's threading mirrors the triggering platform event. Chat checks
 * follow {@code AsyncChatEvent#isAsynchronous()}: they are asynchronous for
 * normal chat packets but synchronous when another plugin triggers chat on the
 * server thread (a region thread on Folia), for example via
 * {@link Player#chat(String)}. Command and login checks are synchronous.
 * Listeners must check {@link #isAsynchronous()}, must not block the event
 * thread and must follow Paper/Folia thread-ownership rules when touching
 * world or player state. Chat content is serialized plain text; command content
 * includes its leading slash; login content is the remote IP address string.</p>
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
     * Creates an event whose threading follows
     * {@code source.isAsynchronous()}.
     *
     * <p>Use this constructor for command and login sources. Chat checks should
     * use {@link #SimpChatCensorPreCheckEvent(Player, String, CensorSource, boolean)}
     * with the triggering chat event's threading, because
     * {@code AsyncChatEvent} can be synchronous when a plugin triggers chat.</p>
     *
     * @param player player whose content is being checked
     * @param content raw chat message, command including its leading slash, or
     *        login IP address
     * @param source pipeline that is about to check the content
     */
    public SimpChatCensorPreCheckEvent(Player player, String content, CensorSource source) {
        this(player, content, source, Objects.requireNonNull(source, "source").isAsynchronous());
    }

    /**
     * Creates an event with an explicit threading flag.
     *
     * @param player player whose content is being checked
     * @param content raw chat message, command including its leading slash, or
     *        login IP address
     * @param source pipeline that is about to check the content
     * @param async whether the triggering platform event is asynchronous
     * @since 3.2.1
     */
    public SimpChatCensorPreCheckEvent(
            Player player,
            String content,
            CensorSource source,
            boolean async
    ) {
        super(async);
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
