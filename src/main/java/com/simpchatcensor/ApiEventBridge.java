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
     */
    public boolean isPreCheckCancelled(Player player, String content, CensorSource source) {
        SimpChatCensorPreCheckEvent event = new SimpChatCensorPreCheckEvent(player, content, source);
        eventCaller.accept(event);
        return event.isCancelled();
    }

    /**
     * Notifies listeners that a violation was detected.
     */
    public void fireViolation(
            Player player,
            String content,
            CensorSource source,
            DetectionResult detection
    ) {
        eventCaller.accept(new SimpChatCensorViolationEvent(player, content, source, detection));
    }
}
