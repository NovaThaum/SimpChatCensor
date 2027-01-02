package com.simpchatcensor;

import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.api.event.SimpChatCensorViolationEvent;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.config.PluginConfig;
import com.simpchatcensor.detection.BannedWordManager;
import com.simpchatcensor.detection.DetectionResult;
import com.simpchatcensor.detection.DetectionType;
import com.simpchatcensor.util.ViolationLogger;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActionExecutorApiTest {
    @TempDir
    Path tempDir;

    @Test
    void recordFiresViolationEventBeforeApplyingTheAction() {
        Player player = TestPlayers.player(false);
        DetectionResult detection = DetectionResult.of(
                DetectionType.LITERAL,
                "bad",
                "bad",
                DetectionAction.CANCEL,
                "literal"
        );
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(called::set);

        try (ViolationLogger logger = new ViolationLogger(Logger.getAnonymousLogger())) {
            ActionExecutor executor = new ActionExecutor(
                    null,
                    () -> TestConfigs.config(
                            DetectionAction.CANCEL,
                            true,
                            List.of("bad"),
                            tempDir
                    ),
                    null,
                    logger,
                    bridge
            );

            executor.record(player, detection, "bad", CensorSource.CHAT);
        }

        SimpChatCensorViolationEvent event = (SimpChatCensorViolationEvent) called.get();
        assertSame(player, event.getPlayer());
        assertEquals("bad", event.getContent());
        assertEquals(CensorSource.CHAT, event.getSource());
        assertSame(detection, event.getDetection());
        assertTrue(event.isAsynchronous());
    }

    @Test
    void recordUsesExplicitSynchronousThreadingForChat() {
        Player player = TestPlayers.player(false);
        DetectionResult detection = DetectionResult.of(
                DetectionType.LITERAL,
                "bad",
                "bad",
                DetectionAction.CANCEL,
                "literal"
        );
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(called::set);

        try (ViolationLogger logger = new ViolationLogger(Logger.getAnonymousLogger())) {
            ActionExecutor executor = new ActionExecutor(
                    null,
                    () -> TestConfigs.config(
                            DetectionAction.CANCEL,
                            true,
                            List.of("bad"),
                            tempDir
                    ),
                    null,
                    logger,
                    bridge
            );

            executor.record(player, detection, "bad", CensorSource.CHAT, false);
        }

        SimpChatCensorViolationEvent event = (SimpChatCensorViolationEvent) called.get();
        assertEquals(CensorSource.CHAT, event.getSource());
        assertSame(detection, event.getDetection());
        assertFalse(event.isAsynchronous());
    }

    @Test
    void filterActionFiresViolationEventBeforeReplacingContent() {
        Player player = TestPlayers.player(false);
        PluginConfig config = TestConfigs.config(
                DetectionAction.FILTER,
                true,
                List.of("bad"),
                tempDir
        );
        List<String> order = new ArrayList<>();
        ApiEventBridge bridge = new ApiEventBridge(event -> order.add("event"));

        try (BannedWordManager manager = new BannedWordManager(Logger.getAnonymousLogger());
             ViolationLogger logger = new ViolationLogger(Logger.getAnonymousLogger())) {
            manager.reload(config);
            DetectionResult detection = manager.scan("bad").orElseThrow();
            ActionExecutor executor = new ActionExecutor(
                    null,
                    () -> config,
                    manager,
                    logger,
                    bridge
            );

            boolean cancelled = executor.applyTextAction(
                    player,
                    "bad",
                    detection,
                    filtered -> order.add("replace:" + filtered),
                    () -> order.add("cancel"),
                    true,
                    CensorSource.CHAT
            );

            assertFalse(cancelled);
            assertEquals(List.of("event", "replace:***"), order);
        }
    }
}
