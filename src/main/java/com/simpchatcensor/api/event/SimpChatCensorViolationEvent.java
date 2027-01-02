package com.simpchatcensor.api.event;

import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.detection.DetectionResult;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.Objects;

/**
 * Fired after SimpChatCensor records a detected violation and before it applies
 * the configured action.
 *
 * <p>This event is informational and cannot be cancelled. It fires for content
 * and spam detections, including login GeoIP matches. The configured action may
 * still end in cancellation when filtering cannot safely forward the content.
 * To suppress a message before scanning, listen to
 * {@link SimpChatCensorPreCheckEvent} instead.</p>
 *
 * <p>The event's threading mirrors the triggering platform event. Chat checks
 * follow {@code AsyncChatEvent#isAsynchronous()}: they are asynchronous for
 * normal chat packets but synchronous when another plugin triggers chat on the
 * server thread (a region thread on Folia), for example via
 * {@link Player#chat(String)}. Command and login checks are synchronous.
 * Listeners must check {@link #isAsynchronous()}, must be fast, must not block,
 * and must follow Paper/Folia thread-ownership rules when touching world or
 * player state. Chat content is serialized plain text; command content includes
 * its leading slash; login content is the remote IP address string. Exceptions
 * thrown by listeners are handled by Bukkit's event system and do not change
 * SimpChatCensor's action.</p>
 *
 * @since 3.2.0
 */
public final class SimpChatCensorViolationEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final String content;
    private final CensorSource source;
    private final DetectionResult detection;

    /**
     * Creates an event whose threading follows
     * {@code source.isAsynchronous()}.
     *
     * <p>Use this constructor for command and login sources. Chat checks should
     * use {@link #SimpChatCensorViolationEvent(Player, String, CensorSource, DetectionResult, boolean)}
     * with the triggering chat event's threading, because
     * {@code AsyncChatEvent} can be synchronous when a plugin triggers chat.</p>
     *
     * @param player player that triggered the violation
     * @param content original chat message, command including its leading slash,
     *        or login IP address
     * @param source pipeline that detected the violation
     * @param detection immutable detection result
     */
    public SimpChatCensorViolationEvent(
            Player player,
            String content,
            CensorSource source,
            DetectionResult detection
    ) {
        this(player, content, source, detection,
                Objects.requireNonNull(source, "source").isAsynchronous());
    }

    /**
     * Creates an event with an explicit threading flag.
     *
     * @param player player that triggered the violation
     * @param content original chat message, command including its leading slash,
     *        or login IP address
     * @param source pipeline that detected the violation
     * @param detection immutable detection result
     * @param async whether the triggering platform event is asynchronous
     * @since 3.2.1
     */
    public SimpChatCensorViolationEvent(
            Player player,
            String content,
            CensorSource source,
            DetectionResult detection,
            boolean async
    ) {
        super(async);
        this.player = Objects.requireNonNull(player, "player");
        this.content = content == null ? "" : content;
        this.source = Objects.requireNonNull(source, "source");
        this.detection = Objects.requireNonNull(detection, "detection");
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

    public DetectionResult getDetection() {
        return detection;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
