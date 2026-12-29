package com.simpchatcensor;

import com.simpchatcensor.api.CensorSource;
import com.simpchatcensor.api.event.SimpChatCensorPreCheckEvent;
import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.detection.SpamDetector;
import com.simpchatcensor.listener.ChatListener;
import com.simpchatcensor.listener.CommandListener;
import com.simpchatcensor.listener.ConnectionListener;
import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetAddress;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiPreCheckListenerTest {
    @TempDir
    Path tempDir;

    @Test
    void chatPreCheckCancellationSkipsAllFurtherProcessing() {
        Player player = TestPlayers.player(false);
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(event -> {
            called.set(event);
            ((SimpChatCensorPreCheckEvent) event).setCancelled(true);
        });
        try (SpamDetector spamDetector = new SpamDetector()) {
            spamDetector.reload(TestConfigs.duplicateMessageSpam());
            assertTrue(spamDetector.detect(player.getUniqueId(), "bad", System.currentTimeMillis()).isEmpty());
            ChatListener listener = new ChatListener(null, spamDetector, null, bridge);
            Component message = Component.text("bad");
            AsyncChatEvent event = new AsyncChatEvent(
                    true,
                    player,
                    Set.of(),
                    ChatRenderer.defaultRenderer(),
                    message,
                    message,
                    null
            );

            listener.onAsyncChat(event);

            assertFalse(event.isCancelled());
            assertEquals(message, event.message());
            assertTrue(spamDetector.detect(player.getUniqueId(), "bad", System.currentTimeMillis()).isPresent());
            SimpChatCensorPreCheckEvent preCheck = (SimpChatCensorPreCheckEvent) called.get();
            assertSame(player, preCheck.getPlayer());
            assertEquals("bad", preCheck.getContent());
            assertEquals(CensorSource.CHAT, preCheck.getSource());
        }
    }

    @Test
    void commandPreCheckCancellationReturnsBeforeScanningAndIntervalChecks() {
        Player player = TestPlayers.player(false);
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(event -> {
            called.set(event);
            ((SimpChatCensorPreCheckEvent) event).setCancelled(true);
        });
        CommandListener listener = new CommandListener(
                () -> TestConfigs.config(
                        DetectionAction.CANCEL,
                        true,
                        true,
                        List.of("scc"),
                        List.of("bad"),
                        tempDir,
                        TestConfigs.disabledSpam()
                ),
                null,
                null,
                null,
                bridge
        );
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(
                player,
                "/msg bad",
                Set.of(player)
        );

        listener.onCommand(event);

        assertFalse(event.isCancelled());
        assertEquals("/msg bad", event.getMessage());
        SimpChatCensorPreCheckEvent preCheck = (SimpChatCensorPreCheckEvent) called.get();
        assertEquals("/msg bad", preCheck.getContent());
        assertEquals(CensorSource.COMMAND, preCheck.getSource());
    }

    @Test
    void loginPreCheckCancellationSkipsAddressDetection() throws Exception {
        Player player = TestPlayers.player(false);
        AtomicReference<Event> called = new AtomicReference<>();
        ApiEventBridge bridge = new ApiEventBridge(event -> {
            called.set(event);
            ((SimpChatCensorPreCheckEvent) event).setCancelled(true);
        });
        ConnectionListener listener = new ConnectionListener(null, null, bridge);
        InetAddress address = InetAddress.getLoopbackAddress();
        PlayerLoginEvent event = new PlayerLoginEvent(player, "localhost", address);

        listener.onLogin(event);

        assertEquals(PlayerLoginEvent.Result.ALLOWED, event.getResult());
        SimpChatCensorPreCheckEvent preCheck = (SimpChatCensorPreCheckEvent) called.get();
        assertEquals(address.getHostAddress(), preCheck.getContent());
        assertEquals(CensorSource.LOGIN, preCheck.getSource());
    }

    @Test
    void bypassedChatDoesNotFirePreCheck() {
        Player player = TestPlayers.player(true);
        AtomicBoolean called = new AtomicBoolean();
        ApiEventBridge bridge = new ApiEventBridge(event -> called.set(true));
        try (var spamDetector = new com.simpchatcensor.detection.SpamDetector()) {
            ChatListener listener = new ChatListener(null, spamDetector, null, bridge);
            Component message = Component.text("bad");
            AsyncChatEvent event = new AsyncChatEvent(
                    true,
                    player,
                    Set.of(),
                    ChatRenderer.defaultRenderer(),
                    message,
                    message,
                    null
            );

            listener.onAsyncChat(event);
        }

        assertFalse(called.get());
    }

    @Test
    void whitelistedCommandDoesNotFirePreCheck() {
        Player player = TestPlayers.player(false);
        AtomicBoolean called = new AtomicBoolean();
        ApiEventBridge bridge = new ApiEventBridge(event -> called.set(true));
        CommandListener listener = new CommandListener(
                () -> TestConfigs.config(
                        DetectionAction.CANCEL,
                        true,
                        true,
                        List.of("scc"),
                        List.of("bad"),
                        tempDir,
                        TestConfigs.disabledSpam()
                ),
                null,
                null,
                null,
                bridge
        );
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(
                player,
                "/scc test bad",
                Set.of(player)
        );

        listener.onCommand(event);

        assertFalse(called.get());
    }
}
