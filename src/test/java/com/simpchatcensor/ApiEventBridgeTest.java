package com.simpchatcensor;

import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.api.event.SimpChatCensorPreCheckEvent;
import com.simpchatcensor.api.event.SimpChatCensorViolationEvent;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.detection.DetectionResult;
import com.simpchatcensor.detection.DetectionType;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiEventBridgeTest {
    @Test
    void cancelsPreCheckWhenAListenerCancelsIt() {
        Player player = TestPlayers.player(false);
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(event -> {
            called.set(event);
            ((SimpChatCensorPreCheckEvent) event).setCancelled(true);
        });

        assertTrue(bridge.isPreCheckCancelled(player, "hello", CensorSource.CHAT));
        SimpChatCensorPreCheckEvent event = (SimpChatCensorPreCheckEvent) called.get();
        assertSame(player, event.getPlayer());
        assertEquals("hello", event.getContent());
        assertEquals(CensorSource.CHAT, event.getSource());
        assertTrue(event.isAsynchronous());
    }

    @Test
    void continuesPreCheckWhenNoListenerCancelsIt() {
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(called::set);

        assertFalse(bridge.isPreCheckCancelled(
                TestPlayers.player(false),
                "/msg bad",
                CensorSource.COMMAND
        ));
        SimpChatCensorPreCheckEvent event = (SimpChatCensorPreCheckEvent) called.get();
        assertFalse(event.isCancelled());
        assertFalse(event.isAsynchronous());
    }

    @Test
    void preCheckUsesExplicitSynchronousThreadingForChat() {
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(called::set);

        assertFalse(bridge.isPreCheckCancelled(
                TestPlayers.player(false),
                "hello",
                CensorSource.CHAT,
                false
        ));
        SimpChatCensorPreCheckEvent event = (SimpChatCensorPreCheckEvent) called.get();
        assertEquals(CensorSource.CHAT, event.getSource());
        assertFalse(event.isAsynchronous());
    }

    @Test
    void forwardsViolationDetailsToListeners() {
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

        bridge.fireViolation(player, "/msg bad", CensorSource.COMMAND, detection);

        SimpChatCensorViolationEvent event = (SimpChatCensorViolationEvent) called.get();
        assertSame(player, event.getPlayer());
        assertEquals("/msg bad", event.getContent());
        assertEquals(CensorSource.COMMAND, event.getSource());
        assertSame(detection, event.getDetection());
        assertFalse(event.isAsynchronous());
    }

    @Test
    void violationUsesExplicitSynchronousThreadingForChat() {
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

        bridge.fireViolation(player, "bad", CensorSource.CHAT, detection, false);

        SimpChatCensorViolationEvent event = (SimpChatCensorViolationEvent) called.get();
        assertEquals(CensorSource.CHAT, event.getSource());
        assertSame(detection, event.getDetection());
        assertFalse(event.isAsynchronous());
    }
}
