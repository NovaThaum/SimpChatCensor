package com.simpchatcensor;

import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.api.event.SimpChatCensorPreCheckEvent;
import com.simpchatcensor.api.event.SimpChatCensorViolationEvent;
import com.simpchatcensor.detection.DetectionResult;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Internal bridge that fires the public integration events and converts their
 * outcome for the core pipeline.
 */
public final class ApiEventBridge {
    private final Consumer<Event> eventCaller;

    public ApiEventBridge(JavaPlugin plugin) {
        this(event -> plugin.getServer().getPluginManager().callEvent(event));
    }

    ApiEventBridge(Consumer<Event> eventCaller) {
        this.eventCaller = Objects.requireNonNull(eventCaller, "eventCaller");
    }

    /**
     * Fires a pre-check event and reports whether a listener asked the core
     * pipeline to skip this content.
     *
     * <p>This overload derives the event threading from {@code source}. Chat
     * processing must use
     * {@link #isPreCheckCancelled(Player, String, CensorSource, boolean)} so a
     * plugin-triggered synchronous chat check stays synchronous.</p>
     */
    public boolean isPreCheckCancelled(Player player, String content, CensorSource source) {
        return isPreCheckCancelled(player, content, source,
                Objects.requireNonNull(source, "source").isAsynchronous());
    }

    /**
     * Fires a pre-check event with the triggering platform event's threading
     * and reports whether a listener asked the core pipeline to skip this
     * content.
     */
    public boolean isPreCheckCancelled(
            Player player,
            String content,
            CensorSource source,
            boolean async
    ) {
        SimpChatCensorPreCheckEvent event =
                new SimpChatCensorPreCheckEvent(player, content, source, async);
        eventCaller.accept(event);
        return event.isCancelled();
    }

    /**
     * Notifies listeners that a violation was detected.
     *
     * <p>This overload derives the event threading from {@code source}. Chat
     * processing must use
     * {@link #fireViolation(Player, String, CensorSource, DetectionResult, boolean)}
     * so a plugin-triggered synchronous chat check stays synchronous.</p>
     */
    public void fireViolation(
            Player player,
            String content,
            CensorSource source,
            DetectionResult detection
    ) {
        fireViolation(player, content, source, detection,
                Objects.requireNonNull(source, "source").isAsynchronous());
    }

    /**
     * Notifies listeners that a violation was detected, using the triggering
     * platform event's threading.
     */
    public void fireViolation(
            Player player,
            String content,
            CensorSource source,
            DetectionResult detection,
            boolean async
    ) {
        eventCaller.accept(
                new SimpChatCensorViolationEvent(player, content, source, detection, async)
        );
    }
}
