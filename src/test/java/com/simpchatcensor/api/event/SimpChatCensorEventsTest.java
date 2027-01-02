package com.simpchatcensor.api.event;

import com.simpchatcensor.TestPlayers;
import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.detection.DetectionResult;
import com.simpchatcensor.detection.DetectionType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SimpChatCensorEventsTest {
    @Test
    void preCheckIsCancellableAndUsesTheSourceThreadContract() {
        Player player = TestPlayers.player(false);
        SimpChatCensorPreCheckEvent chat = new SimpChatCensorPreCheckEvent(
                player, "hello", CensorSource.CHAT
        );
        SimpChatCensorPreCheckEvent command = new SimpChatCensorPreCheckEvent(
                player, "/msg bad", CensorSource.COMMAND
        );
        SimpChatCensorPreCheckEvent login = new SimpChatCensorPreCheckEvent(
                player, "203.0.113.10", CensorSource.LOGIN
        );

        assertTrue(chat.isAsynchronous());
        assertFalse(command.isAsynchronous());
        assertFalse(login.isAsynchronous());
        assertFalse(chat.isCancelled());
        chat.setCancelled(true);
        assertTrue(chat.isCancelled());
        assertNotNull(SimpChatCensorPreCheckEvent.getHandlerList());
    }

    @Test
    void violationExposesAnImmutableDetectionAndSourceThreadContract() {
        Player player = TestPlayers.player(false);
        DetectionResult detection = DetectionResult.of(
                DetectionType.SPAM,
                "hello",
                "duplicate-message",
                DetectionAction.CANCEL,
                "duplicate-message"
        );
        SimpChatCensorViolationEvent chat = new SimpChatCensorViolationEvent(
                player, "hello", CensorSource.CHAT, detection
        );
        SimpChatCensorViolationEvent login = new SimpChatCensorViolationEvent(
                player, "203.0.113.10", CensorSource.LOGIN, detection
        );

        assertTrue(chat.isAsynchronous());
        assertFalse(login.isAsynchronous());
        assertEquals("hello", chat.getContent());
        assertEquals(CensorSource.CHAT, chat.getSource());
        assertEquals(detection, chat.getDetection());
        assertNotNull(SimpChatCensorViolationEvent.getHandlerList());
    }

    @Test
    void explicitThreadingOverridesTheSourceDefault() {
        Player player = TestPlayers.player(false);
        DetectionResult detection = DetectionResult.of(
                DetectionType.LITERAL,
                "bad",
                "bad",
                DetectionAction.CANCEL,
                "literal"
        );

        SimpChatCensorPreCheckEvent syncChat = new SimpChatCensorPreCheckEvent(
                player, "bad", CensorSource.CHAT, false
        );
        SimpChatCensorPreCheckEvent asyncChat = new SimpChatCensorPreCheckEvent(
                player, "bad", CensorSource.CHAT, true
        );
        SimpChatCensorViolationEvent syncViolation = new SimpChatCensorViolationEvent(
                player, "bad", CensorSource.CHAT, detection, false
        );
        SimpChatCensorViolationEvent asyncViolation = new SimpChatCensorViolationEvent(
                player, "bad", CensorSource.CHAT, detection, true
        );

        assertFalse(syncChat.isAsynchronous());
        assertTrue(asyncChat.isAsynchronous());
        assertFalse(syncViolation.isAsynchronous());
        assertTrue(asyncViolation.isAsynchronous());
    }
}
